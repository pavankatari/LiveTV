package com.livetv.app;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.Button;

import com.livetv.app.data.Prefs;
import com.livetv.app.util.CrashLogger;

public class ModeSelectActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashLogger.install(this);

        boolean force = getIntent() != null && getIntent().getBooleanExtra("force", false);
        if (!force && !Prefs.getDeviceMode(this).isEmpty()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_mode_select);

        Button btnPhone = findViewById(R.id.btnPhoneMode);
        Button btnTv = findViewById(R.id.btnTvMode);
        btnPhone.setOnClickListener(v -> chooseMode("phone"));
        btnTv.setOnClickListener(v -> chooseMode("tv"));

        UiModeManager uiMode = (UiModeManager) getSystemService(UI_MODE_SERVICE);
        boolean isTv = uiMode != null
                && uiMode.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
        Button toFocus = isTv ? btnTv : btnPhone;
        toFocus.post(() -> toFocus.requestFocus());
    }

    private void chooseMode(String mode) {
        Prefs.setDeviceMode(this, mode);
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}
