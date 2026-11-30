package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;

/**
 * Manages per-account Android Keystore P-256 EC device keys and local pairing metadata for
 * Personal Agent Stage C mobile bridge.
 *
 * Sensitive short-lived deviceSession tokens are kept strictly in memory (never persisted to disk).
 */
public final class PaDeviceKeyStore {

    public static final String PREFS_NAME = "livecamera_pa_mobile_bridge";
    private static final String ANDROID_KEYSTORE = "AndroidKeyStore";
    private static final String KEY_RELAY_OVERRIDE = "pa_mobile_relay_override";

    public interface DeviceSigner {
        @NonNull
        String getPublicKeySpkiBase64Url() throws Exception;

        @NonNull
        String signProofBase64Url(@NonNull String deviceId, @NonNull String challenge) throws Exception;

        void rotateKey() throws Exception;
    }

    public static final class DeviceBinding {
        @NonNull public final String accountKey;
        @NonNull public final String deviceId;
        @NonNull public final String label;
        @NonNull public final String boundAt;

        public DeviceBinding(
                @NonNull String accountKey,
                @NonNull String deviceId,
                @NonNull String label,
                @NonNull String boundAt
        ) {
            this.accountKey = accountKey;
            this.deviceId = deviceId;
            this.label = label;
            this.boundAt = boundAt;
        }
    }

    private final SharedPreferences prefs;

    public PaDeviceKeyStore(@NonNull Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    public static String accountScopeKey(@Nullable String appUserId) {
        String clean = appUserId == null ? "" : appUserId.trim();
        if (clean.isEmpty() || TourAuthSession.LOCAL_APP_USER_ID.equals(clean)) {
            return "";
        }
        return sha256HexPrefix(clean, 16);
    }

    @Nullable
    public DeviceBinding getBinding(@Nullable String appUserId) {
        String scope = accountScopeKey(appUserId);
        if (scope.isEmpty()) return null;
        String deviceId = prefs.getString("bind_id_" + scope, "");
        if (deviceId == null || deviceId.trim().isEmpty()) return null;
        String label = prefs.getString("bind_label_" + scope, "");
        String boundAt = prefs.getString("bind_at_" + scope, "");
        return new DeviceBinding(
                scope,
                deviceId.trim(),
                label == null ? "" : label.trim(),
                boundAt == null ? "" : boundAt.trim()
        );
    }

    public void saveBinding(
            @NonNull String appUserId,
            @NonNull String deviceId,
            @NonNull String label,
            @NonNull String boundAt
    ) {
        String scope = accountScopeKey(appUserId);
        if (scope.isEmpty()) return;
        prefs.edit()
                .putString("bind_id_" + scope, deviceId.trim())
                .putString("bind_label_" + scope, label.trim())
                .putString("bind_at_" + scope, boundAt.trim())
                .apply();
    }

    public void clearBinding(@Nullable String appUserId) {
        String scope = accountScopeKey(appUserId);
        if (scope.isEmpty()) return;
        prefs.edit()
                .remove("bind_id_" + scope)
                .remove("bind_label_" + scope)
                .remove("bind_at_" + scope)
                .apply();
    }

    public int getKeyGeneration(@NonNull String appUserId) {
        String scope = accountScopeKey(appUserId);
        if (scope.isEmpty()) return 1;
        return Math.max(1, prefs.getInt("key_gen_" + scope, 1));
    }

    public int incrementKeyGeneration(@NonNull String appUserId) {
        String scope = accountScopeKey(appUserId);
        if (scope.isEmpty()) return 1;
        int next = getKeyGeneration(appUserId) + 1;
        prefs.edit().putInt("key_gen_" + scope, next).apply();
        return next;
    }

    @NonNull
    public DeviceSigner createAndroidSigner(@NonNull String appUserId) {
        return new AndroidKeyStoreSigner(this, appUserId);
    }

    @NonNull
    public static String defaultDeviceLabel() {
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        String combined;
        if (!model.isEmpty() && !manufacturer.isEmpty()
                && !model.toLowerCase().startsWith(manufacturer.toLowerCase())) {
            combined = manufacturer + " " + model;
        } else if (!model.isEmpty()) {
            combined = model;
        } else {
            combined = "Android 手机";
        }
        return PaMobileModels.truncateUtf8Label(combined, 80);
    }

    /**
     * Resolves the HTTPS relay base URL. Release builds strictly follow TourManagementBackendConfig.
     */
    @NonNull
    public String resolveRelayBaseUrl(@NonNull Context context) {
        if (BuildConfig.DEBUG) {
            String override = prefs.getString(KEY_RELAY_OVERRIDE, "");
            if (override != null && !override.trim().isEmpty()) {
                return TourManagementBackendConfig.normalizeBaseUrl(override);
            }
        }
        return TourManagementBackendConfig.resolveBaseUrl(context);
    }

    public void saveDebugRelayOverride(@Nullable String url) {
        if (!BuildConfig.DEBUG) return;
        String clean = TourManagementBackendConfig.normalizeBaseUrl(url);
        if (clean.isEmpty()) {
            prefs.edit().remove(KEY_RELAY_OVERRIDE).apply();
        } else {
            prefs.edit().putString(KEY_RELAY_OVERRIDE, clean).apply();
        }
    }

    @NonNull
    static String sha256HexPrefix(@NonNull String input, int hexLength) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xFF));
            }
            return sb.substring(0, Math.min(hexLength, sb.length()));
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    /**
     * Production Android Keystore P-256 (secp256r1) signer.
     */
    private static final class AndroidKeyStoreSigner implements DeviceSigner {
        private final PaDeviceKeyStore store;
        private final String appUserId;

        AndroidKeyStoreSigner(@NonNull PaDeviceKeyStore store, @NonNull String appUserId) {
            this.store = store;
            this.appUserId = appUserId;
        }

        @NonNull
        private String currentAlias() {
            String scope = accountScopeKey(appUserId);
            int gen = store.getKeyGeneration(appUserId);
            return "pa_stage_c_ec_" + scope + "_v" + gen;
        }

        private synchronized void ensureKeyExists() throws Exception {
            String alias = currentAlias();
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            if (ks.containsAlias(alias)) {
                return;
            }
            KeyPairGenerator kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE);
            KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(new ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build();
            kpg.initialize(spec);
            kpg.generateKeyPair();
        }

        @NonNull
        @Override
        public synchronized String getPublicKeySpkiBase64Url() throws Exception {
            ensureKeyExists();
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            java.security.cert.Certificate cert = ks.getCertificate(currentAlias());
            if (cert == null || cert.getPublicKey() == null) {
                throw new IllegalStateException("Android Keystore public key missing");
            }
            PublicKey publicKey = cert.getPublicKey();
            byte[] derSpki = publicKey.getEncoded();
            if (derSpki == null || derSpki.length == 0) {
                throw new IllegalStateException("Public key encoding unavailable");
            }
            return PaMobileModels.base64UrlEncode(derSpki);
        }

        @NonNull
        @Override
        public synchronized String signProofBase64Url(@NonNull String deviceId, @NonNull String challenge) throws Exception {
            ensureKeyExists();
            KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
            ks.load(null);
            PrivateKey privateKey = (PrivateKey) ks.getKey(currentAlias(), null);
            if (privateKey == null) {
                throw new IllegalStateException("Android Keystore private key missing");
            }
            Signature signature = Signature.getInstance("SHA256withECDSA");
            signature.initSign(privateKey);
            signature.update(PaMobileModels.buildProofBytes(deviceId, challenge));
            byte[] derSig = signature.sign();
            return PaMobileModels.base64UrlEncode(derSig);
        }

        @Override
        public synchronized void rotateKey() throws Exception {
            String oldAlias = currentAlias();
            try {
                KeyStore ks = KeyStore.getInstance(ANDROID_KEYSTORE);
                ks.load(null);
                if (ks.containsAlias(oldAlias)) {
                    ks.deleteEntry(oldAlias);
                }
            } catch (Exception ignored) {
            }
            store.incrementKeyGeneration(appUserId);
            ensureKeyExists();
        }
    }

    /**
     * Pure JCA P-256 (secp256r1) signer for local JVM unit tests (identical SPKI DER + DER ECDSA wire format).
     */
    static final class InMemoryP256Signer implements DeviceSigner {
        private KeyPair keyPair;

        InMemoryP256Signer() throws Exception {
            rotateKey();
        }

        @NonNull
        @Override
        public synchronized String getPublicKeySpkiBase64Url() {
            return PaMobileModels.base64UrlEncode(keyPair.getPublic().getEncoded());
        }

        @NonNull
        @Override
        public synchronized String signProofBase64Url(@NonNull String deviceId, @NonNull String challenge) throws Exception {
            Signature sig = Signature.getInstance("SHA256withECDSA");
            sig.initSign(keyPair.getPrivate());
            sig.update(PaMobileModels.buildProofBytes(deviceId, challenge));
            return PaMobileModels.base64UrlEncode(sig.sign());
        }

        @Override
        public synchronized void rotateKey() throws Exception {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("EC");
            kpg.initialize(new ECGenParameterSpec("secp256r1"));
            this.keyPair = kpg.generateKeyPair();
        }
    }
}
