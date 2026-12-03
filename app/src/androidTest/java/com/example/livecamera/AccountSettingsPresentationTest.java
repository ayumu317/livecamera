package com.example.livecamera;

import android.graphics.Bitmap;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.core.app.ApplicationProvider;

@RunWith(AndroidJUnit4.class)
public class AccountSettingsPresentationTest {
    private void capture(String name) throws Exception {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        android.os.SystemClock.sleep(600);
        Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File file = new File(InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir(null), name + ".png");
        try (FileOutputStream stream = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
        bitmap.recycle();
    }
    @Test public void busyStateAndPasswordVisibilityPreserveInput() throws Exception {
        try (ActivityScenario<AccountActivity> scenario = ActivityScenario.launch(AccountActivity.class)) {
            scenario.onActivity(a -> {
                try {
                    android.widget.EditText input = a.findViewById(R.id.etAccountCredential);
                    input.setText(" fixture with spaces ");
                    com.google.android.material.textfield.TextInputLayout wrapper = a.findViewById(R.id.layoutAccountCredential);
                    wrapper.findViewById(com.google.android.material.R.id.text_input_end_icon).performClick();
                    assertFalse(input.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
                    Method credential = AccountActivity.class.getDeclaredMethod("getCredentialInput");
                    credential.setAccessible(true);
                    assertEquals(" fixture with spaces ", credential.invoke(a));
                    wrapper.findViewById(com.google.android.material.R.id.text_input_end_icon).performClick();
                    assertTrue(input.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
                    Method loading = AccountActivity.class.getDeclaredMethod("setLoading", boolean.class, String.class);
                    loading.setAccessible(true); loading.invoke(a, true, "正在登录…");
                    assertEquals(View.VISIBLE, a.findViewById(R.id.layoutAccountLoading).getVisibility());
                    assertFalse(input.isEnabled());
                    assertFalse(a.findViewById(R.id.btnAccountLogin).isEnabled());
                    loading.invoke(a, false, "");
                    assertEquals(View.GONE, a.findViewById(R.id.layoutAccountLoading).getVisibility());
                    assertTrue(input.isEnabled());
                    assertTrue(a.findViewById(R.id.btnAccountLogin).isEnabled());
                    input.setText("");
                } catch (Exception e) { throw new AssertionError(e); }
            });
        }
    }

    @Test public void accountFeedbackAndSettingsFit() throws Exception {
        try (ActivityScenario<AccountActivity> scenario = ActivityScenario.launch(AccountActivity.class)) {
            scenario.onActivity(a -> {
                boolean signedOut = a.findViewById(R.id.btnAccountLogin).getVisibility() == View.VISIBLE;
                assertEquals(signedOut ? View.GONE : View.VISIBLE,
                        a.findViewById(R.id.layoutCredentialEditor).getVisibility());
                try {
                    Method format = AccountActivity.class.getDeclaredMethod("formatBackendError", Exception.class);
                    format.setAccessible(true);
                    String gateway = (String)format.invoke(a, new IOException("服务连接被安全网关拦截，请稍后重试"));
                    assertTrue(gateway.contains("VPN"));
                    assertFalse(((String)format.invoke(a, new java.net.SocketTimeoutException())).contains("密码"));
                    Method feedback = AccountActivity.class.getDeclaredMethod("showAccountFeedback", String.class);
                    feedback.setAccessible(true);
                    if (signedOut) {
                        feedback.invoke(a, "登录失败：" + gateway);
                        assertEquals(View.VISIBLE, a.findViewById(R.id.tvAccountFeedback).getVisibility());
                    }
                } catch (Exception e) { throw new AssertionError(e); }
            });
            capture("account-feedback");
        }
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(a -> {
                View row = a.findViewById(R.id.rowManagementBackend);
                TextView value = row.findViewById(R.id.tvSettingValue);
                value.setText("livecamera-lbs-services.aym317.chatgpt.site · 默认");
            });
            capture("settings-overview");
            scenario.onActivity(a -> {
                View row = a.findViewById(R.id.rowManagementBackend);
                TextView value = row.findViewById(R.id.tvSettingValue);
                assertTrue(value.getWidth() <= row.getWidth());
                assertNotNull(value.getLayout());
                assertTrue(value.getLayout().getHeight() + value.getCompoundPaddingTop()
                        + value.getCompoundPaddingBottom() <= value.getHeight());
                a.findViewById(R.id.scrollSettingsContent).post(() ->
                    ((androidx.core.widget.NestedScrollView)a.findViewById(R.id.scrollSettingsContent))
                            .scrollTo(0, row.getTop()));
            });
            capture("settings-backend");
        }
    }

    @Test
    public void managementBackendDialog_showsAllActionsAndRestoresDefault() throws Exception {
        Context appContext = ApplicationProvider.getApplicationContext();
        SharedPreferences prefs = appContext.getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE);
        boolean hadOverride = prefs.contains(TourManagementBackendConfig.PREF_MANAGEMENT_BASE_URL_OVERRIDE);
        String savedOverride = prefs.getString(TourManagementBackendConfig.PREF_MANAGEMENT_BASE_URL_OVERRIDE, "");

        try {
            TourManagementBackendConfig.saveOverride(appContext, "http://127.0.0.1:5176");
            assertTrue(TourManagementBackendConfig.hasOverride(appContext));
            assertEquals("http://127.0.0.1:5176", TourManagementBackendConfig.resolveBaseUrl(appContext));

            try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
                scenario.onActivity(a -> a.findViewById(R.id.rowManagementBackend).performClick());
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                android.os.SystemClock.sleep(350);

                onView(withText(containsString("http://127.0.0.1:5176")))
                        .inRoot(isDialog())
                        .check(matches(isDisplayed()));
                onView(withText("编辑后台地址"))
                        .inRoot(isDialog())
                        .check(matches(isDisplayed()));
                onView(withText("恢复默认服务地址"))
                        .inRoot(isDialog())
                        .check(matches(isDisplayed()));
                onView(withText("测试当前连接"))
                        .inRoot(isDialog())
                        .check(matches(isDisplayed()));

                onView(withText("恢复默认服务地址"))
                        .inRoot(isDialog())
                        .perform(new androidx.test.espresso.ViewAction() {
                            @Override
                            public org.hamcrest.Matcher<View> getConstraints() {
                                return isDisplayed();
                            }

                            @Override
                            public String getDescription() {
                                return "perform direct click on dialog button";
                            }

                            @Override
                            public void perform(androidx.test.espresso.UiController uiController, View view) {
                                view.performClick();
                            }
                        });
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();

                String expectedDefault = TourManagementBackendConfig.resolveBaseUrl("", BuildConfig.MANAGEMENT_BASE_URL);
                assertFalse(TourManagementBackendConfig.hasOverride(appContext));
                assertEquals(expectedDefault, TourManagementBackendConfig.resolveBaseUrl(appContext));
                scenario.onActivity(a -> {
                    View row = a.findViewById(R.id.rowManagementBackend);
                    TextView value = row.findViewById(R.id.tvSettingValue);
                    assertTrue(
                            "Expected default label after restore, got: " + value.getText(),
                            value.getText().toString().contains("默认")
                    );
                });
            }

            // Re-open SettingsActivity after closing (simulating cold restart recovery from a dead local gateway)
            try (ActivityScenario<SettingsActivity> restarted = ActivityScenario.launch(SettingsActivity.class)) {
                String expectedDefault = TourManagementBackendConfig.resolveBaseUrl("", BuildConfig.MANAGEMENT_BASE_URL);
                assertFalse(TourManagementBackendConfig.hasOverride(appContext));
                assertEquals(expectedDefault, TourManagementBackendConfig.resolveBaseUrl(appContext));
                restarted.onActivity(a -> {
                    View row = a.findViewById(R.id.rowManagementBackend);
                    TextView value = row.findViewById(R.id.tvSettingValue);
                    assertTrue(
                            "Expected default label to persist across restart, got: " + value.getText(),
                            value.getText().toString().contains("默认")
                    );
                });
            }
        } finally {
            if (hadOverride) {
                TourManagementBackendConfig.saveOverride(appContext, savedOverride);
            } else {
                TourManagementBackendConfig.clearOverride(appContext);
            }
        }
    }
}
