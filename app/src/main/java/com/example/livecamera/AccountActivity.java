package com.example.livecamera;

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.imageview.ShapeableImageView;

import java.util.Locale;

public class AccountActivity extends AppCompatActivity {

    private static final long AVATAR_PREVIEW_DEBOUNCE_MS = 350L;

    private TourAuthSession authSession;
    private TourInfoApiClient tourInfoApiClient;
    private View layoutAccountHeader;
    private View layoutPassportHeroBg;
    private ShapeableImageView ivAccountAvatar;
    private TextView tvAccountAvatarInitial;
    private ImageView ivAvatarVerifiedBadge;
    private TextView tvPassportTierPill;
    private TextView tvAccountStatus;
    private TextView tvAccountFeedback;
    private TextView tvAccountUser;
    private TextView tvAccountLoading;
    private View layoutAccountLoading;
    private ShapeableImageView ivProfileAvatarPreview;
    private TextView tvProfileAvatarInitial;
    private boolean accountRequestInFlight;
    private boolean suppressProfileWatchers;
    private String currentAvatarUrl = "";
    private EditText etAccountUsername;
    private EditText etAccountCredential;
    private EditText etProfileNickname;
    private EditText etProfilePhone;
    private EditText etProfileEmail;
    private EditText etProfileAvatarUrl;
    private EditText etOldCredential;
    private EditText etNewCredential;
    private EditText etConfirmCredential;
    private LinearLayout layoutProfileEditor;
    private LinearLayout layoutCredentialEditor;
    private MaterialButton btnAccountLogin;
    private MaterialButton btnAccountRegister;
    private MaterialButton btnAccountLogout;
    private MaterialButton btnProfileSave;
    private MaterialButton btnChangeCredential;

    private final Handler avatarPreviewHandler = new Handler(Looper.getMainLooper());
    private final Runnable avatarPreviewRunnable = this::updateProfileAvatarPreview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_account);
        authSession = new TourAuthSession(this);
        tourInfoApiClient = TourManagementBackendConfig.newClient(this);
        bindViews();
        applyWindowInsets();
        initListeners();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainAccount));
        applyPassportHeroTheme();
        refreshAccountState();
        verifyExistingSession();
    }

    @Override
    protected void onDestroy() {
        avatarPreviewHandler.removeCallbacksAndMessages(null);
        if (tourInfoApiClient != null) {
            tourInfoApiClient.cancelAll();
        }
        super.onDestroy();
    }

    private void applyWindowInsets() {
        View rootView = findViewById(R.id.mainAccount);
        final int headerPaddingLeft = layoutAccountHeader.getPaddingLeft();
        final int headerPaddingTop = layoutAccountHeader.getPaddingTop();
        final int headerPaddingRight = layoutAccountHeader.getPaddingRight();
        final int headerPaddingBottom = layoutAccountHeader.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            layoutAccountHeader.setPadding(
                    headerPaddingLeft,
                    headerPaddingTop + systemBars.top,
                    headerPaddingRight,
                    headerPaddingBottom
            );
            view.setPadding(
                    systemBars.left,
                    0,
                    systemBars.right,
                    Math.max(systemBars.bottom, keyboard.bottom)
            );
            return insets;
        });
    }

    private void bindViews() {
        layoutAccountHeader = findViewById(R.id.layoutAccountHeader);
        layoutPassportHeroBg = findViewById(R.id.layoutPassportHeroBg);
        ivAccountAvatar = findViewById(R.id.ivAccountAvatar);
        tvAccountAvatarInitial = findViewById(R.id.tvAccountAvatarInitial);
        ivAvatarVerifiedBadge = findViewById(R.id.ivAvatarVerifiedBadge);
        tvPassportTierPill = findViewById(R.id.tvPassportTierPill);
        tvAccountStatus = findViewById(R.id.tvAccountStatus);
        tvAccountFeedback = findViewById(R.id.tvAccountFeedback);
        tvAccountUser = findViewById(R.id.tvAccountUser);
        tvAccountLoading = findViewById(R.id.tvAccountLoading);
        layoutAccountLoading = findViewById(R.id.layoutAccountLoading);
        ivProfileAvatarPreview = findViewById(R.id.ivProfileAvatarPreview);
        tvProfileAvatarInitial = findViewById(R.id.tvProfileAvatarInitial);
        etAccountUsername = findViewById(R.id.etAccountUsername);
        etAccountCredential = findViewById(R.id.etAccountCredential);
        etProfileNickname = findViewById(R.id.etProfileNickname);
        etProfilePhone = findViewById(R.id.etProfilePhone);
        etProfileEmail = findViewById(R.id.etProfileEmail);
        etProfileAvatarUrl = findViewById(R.id.etProfileAvatarUrl);
        etOldCredential = findViewById(R.id.etOldCredential);
        etNewCredential = findViewById(R.id.etNewCredential);
        etConfirmCredential = findViewById(R.id.etConfirmCredential);
        layoutProfileEditor = findViewById(R.id.layoutProfileEditor);
        layoutCredentialEditor = findViewById(R.id.layoutCredentialEditor);
        btnAccountLogin = findViewById(R.id.btnAccountLogin);
        btnAccountRegister = findViewById(R.id.btnAccountRegister);
        btnAccountLogout = findViewById(R.id.btnAccountLogout);
        btnProfileSave = findViewById(R.id.btnProfileSave);
        btnChangeCredential = findViewById(R.id.btnChangeCredential);
    }

    private void applyPassportHeroTheme() {
        boolean isDark = AppThemeStyler.isDarkTheme(this);
        layoutPassportHeroBg.setBackgroundResource(isDark
                ? R.drawable.bg_account_passport_hero_dark
                : R.drawable.bg_account_passport_hero);
    }

    private void initListeners() {
        UiMotionHelper.attachSpringPress(btnAccountLogin);
        UiMotionHelper.attachSpringPress(btnAccountRegister);
        UiMotionHelper.attachSpringPress(btnProfileSave);
        UiMotionHelper.attachSpringPress(btnChangeCredential);
        UiMotionHelper.attachSpringPress(btnAccountLogout);

        btnAccountLogin.setOnClickListener(view -> submitLogin());
        btnAccountRegister.setOnClickListener(view -> submitRegister());
        etAccountUsername.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
        etAccountCredential.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                if (!accountRequestInFlight) submitLogin();
                return true;
            }
            return false;
        });
        btnProfileSave.setOnClickListener(view -> submitProfileUpdate());
        btnChangeCredential.setOnClickListener(view -> submitCredentialChange());
        btnAccountLogout.setOnClickListener(view -> {
            String signedOutCredential = authSession.getToken();
            if (!signedOutCredential.isEmpty()) {
                TourManagementBackendConfig.newClient(this).revokeSession(signedOutCredential, () ->
                        runOnUiThread(() -> {
                            if (!isDestroyed() && !isFinishing()) showToast("本机已退出，服务端会话撤销尚未确认");
                        }));
            }
            authSession.clear();
            currentAvatarUrl = "";
            clearProfileFields();
            refreshAccountState();
            showToast("已退出账号，APP 将继续使用本地模式");
        });

        etProfileNickname.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressProfileWatchers) {
                    return;
                }
                String fallbackName = resolveProfilePreviewFallbackName();
                tvProfileAvatarInitial.setText(extractAvatarInitial(fallbackName));
            }
        });

        etProfileAvatarUrl.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressProfileWatchers) {
                    return;
                }
                avatarPreviewHandler.removeCallbacks(avatarPreviewRunnable);
                avatarPreviewHandler.postDelayed(avatarPreviewRunnable, AVATAR_PREVIEW_DEBOUNCE_MS);
            }
        });
    }

    private void verifyExistingSession() {
        if (authSession == null || tourInfoApiClient == null || !authSession.isLoggedIn()) {
            return;
        }
        tourInfoApiClient.getProfile(authSession.getToken(), new TourInfoApiClient.ApiCallback<TourAuthResult>() {
            @Override
            public void onSuccess(TourAuthResult data) {
                TourAuthUser user = data != null ? data.getUser() : null;
                if (user != null) {
                    authSession.updateUser(user);
                }
                runOnUiThread(() -> {
                    populateProfileFields(user);
                    refreshAccountState();
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (clearSessionIfAuthFailed(exception)) {
                    return;
                }
                runOnUiThread(() -> showToast("账号状态暂时无法校验，不影响识别功能"));
            }
        });
    }

    private void submitLogin() {
        if (accountRequestInFlight) return;
        String username = getUsernameInput();
        String credential = getCredentialInput();
        if (isBlank(username) || isBlank(credential)) {
            showToast("请输入用户名和密码");
            return;
        }
        setLoading(true, "正在登录…");
        tourInfoApiClient.login(username, credential, new TourInfoApiClient.ApiCallback<TourAuthResult>() {
            @Override
            public void onSuccess(TourAuthResult data) {
                authSession.save(data);
                TourAuthUser user = data != null ? data.getUser() : null;
                runOnUiThread(() -> {
                    setLoading(false);
                    populateProfileFields(user);
                    refreshAccountState();
                    showToast("登录成功，后台增强将绑定当前账号");
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showAccountFeedback("登录失败：" + formatBackendError(exception));
                });
            }
        });
    }

    private void submitRegister() {
        if (accountRequestInFlight) return;
        String username = getUsernameInput();
        String credential = getCredentialInput();
        if (isBlank(username) || isBlank(credential)) {
            showToast("请输入用户名和密码");
            return;
        }
        setLoading(true, "正在注册…");
        tourInfoApiClient.register(username, credential, credential, new TourInfoApiClient.ApiCallback<TourAuthResult>() {
            @Override
            public void onSuccess(TourAuthResult data) {
                authSession.save(data);
                TourAuthUser user = data != null ? data.getUser() : null;
                runOnUiThread(() -> {
                    setLoading(false);
                    populateProfileFields(user);
                    refreshAccountState();
                    showToast("注册成功，已自动登录");
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                runOnUiThread(() -> {
                    setLoading(false);
                    showAccountFeedback("注册失败：" + formatBackendError(exception));
                });
            }
        });
    }

    private void submitProfileUpdate() {
        if (accountRequestInFlight) return;
        if (!hasLoggedInSession()) {
            showToast("请先登录");
            return;
        }
        setLoading(true, "正在保存资料…");
        TourInfoApiClient.ProfilePayload payload = new TourInfoApiClient.ProfilePayload()
                .put("nickname", getText(etProfileNickname))
                .put("phone", getText(etProfilePhone))
                .put("email", getText(etProfileEmail))
                .put("avatar_url", getText(etProfileAvatarUrl));
        tourInfoApiClient.updateProfile(payload, authSession.getToken(), new TourInfoApiClient.ApiCallback<TourAuthResult>() {
            @Override
            public void onSuccess(TourAuthResult data) {
                TourAuthUser user = data != null ? data.getUser() : null;
                if (user != null) {
                    authSession.updateUser(user);
                }
                runOnUiThread(() -> {
                    setLoading(false);
                    populateProfileFields(user);
                    refreshAccountState();
                    showToast("资料已更新");
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (clearSessionIfAuthFailed(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    setLoading(false);
                    showToast("资料保存失败，不影响 APP 原流程");
                });
            }
        });
    }

    private void submitCredentialChange() {
        if (accountRequestInFlight) return;
        if (!hasLoggedInSession()) {
            showToast("请先登录");
            return;
        }
        String oldCredential = getText(etOldCredential);
        String newCredential = getText(etNewCredential);
        String confirmCredential = getText(etConfirmCredential);
        if (isBlank(oldCredential) || isBlank(newCredential)) {
            showToast("请输入原密码和新密码");
            return;
        }
        if (!isBlank(confirmCredential) && !newCredential.equals(confirmCredential)) {
            showToast("两次输入的新密码不一致");
            return;
        }
        setLoading(true, "正在修改密码…");
        tourInfoApiClient.changePassword(oldCredential, newCredential, confirmCredential, authSession.getToken(), new TourInfoApiClient.ApiCallback<Void>() {
            @Override
            public void onSuccess(Void data) {
                runOnUiThread(() -> {
                    setLoading(false);
                    etOldCredential.setText("");
                    etNewCredential.setText("");
                    etConfirmCredential.setText("");
                    showToast("密码已修改");
                });
            }

            @Override
            public void onFailure(@NonNull Exception exception) {
                if (clearSessionIfAuthFailed(exception)) {
                    return;
                }
                runOnUiThread(() -> {
                    setLoading(false);
                    showToast("密码修改失败，请稍后重试");
                });
            }
        });
    }

    private void refreshAccountState() {
        boolean loggedIn = authSession != null && authSession.isLoggedIn();
        String statusBadge = loggedIn ? "已同步" : "本地模式";
        AppThemeStyler.bindSecondaryHeader(
                this,
                layoutAccountHeader,
                "巡礼通行证",
                "同步手帐与旅行档案",
                statusBadge
        );

        String displayName = loggedIn ? authSession.getDisplayName() : "";
        String roleLabel = "admin".equals(authSession != null ? authSession.getRole() : null)
                ? "管理员"
                : "巡礼成员";

        tvAccountStatus.setText(loggedIn ? valueOrDefault(displayName, "已登录") : "登录巡礼账号");
        tvAccountUser.setText(loggedIn
                ? roleLabel + " · @" + authSession.getCurrentAppUserId() + " · 档案已连接"
                : "本地模式 · 登录后同步巡礼手帐与旅行档案");
        tvAccountUser.setVisibility(View.VISIBLE);
        tvPassportTierPill.setText(loggedIn ? "✦ 已认证巡礼通行证" : "✦ 游客本地通行证");
        ivAvatarVerifiedBadge.setVisibility(loggedIn ? View.VISIBLE : View.GONE);

        if (loggedIn) {
            loadAvatarInto(ivAccountAvatar, tvAccountAvatarInitial, currentAvatarUrl, displayName);
            updateProfileAvatarPreview();
        } else {
            clearAvatarTarget(ivAccountAvatar, tvAccountAvatarInitial, "");
            clearAvatarTarget(ivProfileAvatarPreview, tvProfileAvatarInitial, "");
        }

        View cardAccountAuth = findViewById(R.id.cardAccountAuth);
        if (cardAccountAuth != null) {
            cardAccountAuth.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        }
        View layoutUsername = findViewById(R.id.layoutAccountUsername);
        if (layoutUsername != null) {
            layoutUsername.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        }
        findViewById(R.id.layoutAccountCredential).setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        etAccountUsername.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        etAccountCredential.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        btnAccountLogin.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        btnAccountRegister.setVisibility(loggedIn ? View.GONE : View.VISIBLE);
        layoutProfileEditor.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        layoutCredentialEditor.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        btnAccountLogout.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
    }

    private void updateProfileAvatarPreview() {
        if (!hasLoggedInSession()) {
            clearAvatarTarget(ivProfileAvatarPreview, tvProfileAvatarInitial, "");
            return;
        }
        String previewUrl = getText(etProfileAvatarUrl);
        if (isBlank(previewUrl)) {
            previewUrl = currentAvatarUrl;
        }
        loadAvatarInto(
                ivProfileAvatarPreview,
                tvProfileAvatarInitial,
                previewUrl,
                resolveProfilePreviewFallbackName()
        );
    }

    private String resolveProfilePreviewFallbackName() {
        String nickname = getText(etProfileNickname);
        if (!isBlank(nickname)) {
            return nickname;
        }
        return authSession != null ? authSession.getDisplayName() : "";
    }

    private void loadAvatarInto(
            @NonNull ShapeableImageView imageView,
            @NonNull TextView initialView,
            @Nullable String rawUrl,
            @Nullable String fallbackName
    ) {
        initialView.setText(extractAvatarInitial(fallbackName));
        if (isFinishing() || isDestroyed()) {
            return;
        }
        String normalizedUrl = rawUrl == null ? "" : rawUrl.trim();
        if (!isHttpAvatarUrl(normalizedUrl)) {
            clearAvatarTarget(imageView, initialView, fallbackName);
            return;
        }

        imageView.setTag(normalizedUrl);
        initialView.setVisibility(View.VISIBLE);
        imageView.setVisibility(View.VISIBLE);
        Glide.with(this)
                .load(normalizedUrl)
                .circleCrop()
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(
                            @Nullable GlideException e,
                            Object model,
                            @NonNull Target<Drawable> target,
                            boolean isFirstResource
                    ) {
                        if (!normalizedUrl.equals(imageView.getTag())) {
                            return false;
                        }
                        imageView.setVisibility(View.GONE);
                        initialView.setVisibility(View.VISIBLE);
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(
                            @NonNull Drawable resource,
                            @NonNull Object model,
                            Target<Drawable> target,
                            @NonNull DataSource dataSource,
                            boolean isFirstResource
                    ) {
                        if (!normalizedUrl.equals(imageView.getTag())) {
                            return false;
                        }
                        initialView.setVisibility(View.GONE);
                        imageView.setVisibility(View.VISIBLE);
                        return false;
                    }
                })
                .into(imageView);
    }

    private void clearAvatarTarget(
            @NonNull ShapeableImageView imageView,
            @NonNull TextView initialView,
            @Nullable String fallbackName
    ) {
        imageView.setTag(null);
        initialView.setText(extractAvatarInitial(fallbackName));
        if (!isFinishing() && !isDestroyed()) {
            Glide.with(this).clear(imageView);
        }
        imageView.setImageDrawable(null);
        imageView.setVisibility(View.GONE);
        initialView.setVisibility(View.VISIBLE);
    }

    private boolean isHttpAvatarUrl(@Nullable String url) {
        if (isBlank(url)) {
            return false;
        }
        String lower = url.trim().toLowerCase(Locale.ROOT);
        return (lower.startsWith("http://") && lower.length() > "http://".length())
                || (lower.startsWith("https://") && lower.length() > "https://".length());
    }

    @NonNull
    private String extractAvatarInitial(@Nullable String name) {
        if (name == null) {
            return "旅";
        }
        String trimmed = name.trim();
        for (int i = 0; i < trimmed.length(); ) {
            int codePoint = trimmed.codePointAt(i);
            if (!Character.isWhitespace(codePoint)) {
                String first = new String(Character.toChars(codePoint));
                return first.toUpperCase(Locale.ROOT);
            }
            i += Character.charCount(codePoint);
        }
        return "旅";
    }

    private void setLoading(boolean loading) {
        setLoading(loading, "正在处理…");
    }

    private void setLoading(boolean loading, String status) {
        accountRequestInFlight = loading;
        layoutAccountLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvAccountLoading.setText(status);
        for (EditText field : new EditText[] {etAccountUsername, etAccountCredential,
                etProfileNickname, etProfilePhone, etProfileEmail, etProfileAvatarUrl,
                etOldCredential, etNewCredential, etConfirmCredential}) {
            field.setEnabled(!loading);
        }
        if (loading && tvAccountFeedback != null) {
            tvAccountFeedback.setVisibility(View.GONE);
        }
        btnAccountLogin.setEnabled(!loading);
        btnAccountRegister.setEnabled(!loading);
        btnAccountLogout.setEnabled(!loading);
        btnProfileSave.setEnabled(!loading);
        btnChangeCredential.setEnabled(!loading);
    }

    private String getUsernameInput() {
        return etAccountUsername.getText() == null ? "" : etAccountUsername.getText().toString().trim();
    }

    private String getCredentialInput() {
        return etAccountCredential.getText() == null ? "" : etAccountCredential.getText().toString();
    }

    private boolean hasLoggedInSession() {
        return authSession != null && authSession.isLoggedIn();
    }

    private boolean clearSessionIfAuthFailed(@NonNull Exception exception) {
        if (!(exception instanceof TourInfoApiClient.Unauthenticated)) {
            return false;
        }
        authSession.clear();
        currentAvatarUrl = "";
        runOnUiThread(() -> {
            setLoading(false);
            clearProfileFields();
            refreshAccountState();
            showToast("登录状态已过期，请重新登录");
        });
        return true;
    }

    private void populateProfileFields(TourAuthUser user) {
        if (user == null) {
            return;
        }
        currentAvatarUrl = valueOrDefault(user.getAvatarUrl(), "");
        suppressProfileWatchers = true;
        try {
            etProfileNickname.setText(valueOrDefault(user.getNickname(), user.getDisplayName()));
            etProfilePhone.setText(valueOrDefault(user.getPhone(), ""));
            etProfileEmail.setText(valueOrDefault(user.getEmail(), ""));
            etProfileAvatarUrl.setText(currentAvatarUrl);
        } finally {
            suppressProfileWatchers = false;
        }
        avatarPreviewHandler.removeCallbacks(avatarPreviewRunnable);
    }

    private void clearProfileFields() {
        avatarPreviewHandler.removeCallbacks(avatarPreviewRunnable);
        suppressProfileWatchers = true;
        try {
            etProfileNickname.setText("");
            etProfilePhone.setText("");
            etProfileEmail.setText("");
            etProfileAvatarUrl.setText("");
            etOldCredential.setText("");
            etNewCredential.setText("");
            etConfirmCredential.setText("");
        } finally {
            suppressProfileWatchers = false;
        }
    }

    private String getText(EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private String valueOrDefault(String value, String fallback) {
        return isBlank(value) ? fallback : value.trim();
    }

    private String currentBackendLabel() {
        return TourManagementBackendConfig.shortLabel(TourManagementBackendConfig.resolveBaseUrl(this));
    }

    private void showAccountFeedback(String message) {
        tvAccountFeedback.setText(message);
        tvAccountFeedback.setVisibility(View.VISIBLE);
    }

    private String formatBackendError(@NonNull Exception exception) {
        if (SitesNetworkFailure.isProxyConnectionFailure(exception)) {
            return "代理连接失败，请检查手机的 VPN 或代理连接后重试";
        }
        if (exception instanceof java.net.UnknownHostException) {
            return "无法解析服务地址，请检查网络连接后重试";
        }
        if (exception instanceof java.io.InterruptedIOException) {
            return "连接超时，请检查网络后重试";
        }
        String message = exception.getMessage();
        if (message != null && message.contains("安全网关")) {
            return "服务被安全网关拦截；已开启 VPN 仍失败时需检查服务入口";
        }
        if (isBlank(message)) {
            return "无法连接服务，请检查网络后重试";
        }
        return message;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
