package com.example.livecamera;

import android.os.Bundle;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

public class FeatureGuideActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_feature_guide);
        applyWindowInsets();
        bindViews();
        AppThemeStyler.applyToSecondaryScreen(this, findViewById(R.id.mainFeatureGuide));
    }

    private void applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.mainFeatureGuide), (view, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void bindViews() {
        MaterialButton btnFeatureGuideBack = findViewById(R.id.btnFeatureGuideBack);
        TextView tvFeatureGuideBody = findViewById(R.id.tvFeatureGuideBody);
        btnFeatureGuideBack.setOnClickListener(view -> finish());
        tvFeatureGuideBody.setText(buildGuideText());
    }

    private String buildGuideText() {
        return "• 拍照取景建议：尽量保留建筑轮廓、桥梁、站牌、海岸线或校门等完整特征；画面过局部时建议退后两步再拍。\n\n"
                + "• 作品纠正技巧：若 AI 初判作品不准，可在结果卡片底部输入正确作品名再点「重新匹配巡礼点」，AI 会结合当前实拍图二次推理具体机位。\n\n"
                + "• 定位与地图声明：设备定位使用 Android 原生系统定位；即使拒绝定位或室内信号弱，仍可正常识图、写日记与按名称打开地图。地点候选数据来源于 OpenStreetMap contributors，由 Photon / komoot 提供查询服务。";
    }
}
