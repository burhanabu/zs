package com.officehelp.staff;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQ_MEDIA_PROJECTION = 5001;

    private TextView txtDeviceId;
    private TextView txtStatus;
    private String deviceId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        deviceId = DeviceIdentity.getOrCreateId(this);
        txtDeviceId = findViewById(R.id.txtDeviceId);
        txtStatus = findViewById(R.id.txtStatus);
        Button btnOpenAcc = findViewById(R.id.btnOpenAcc);
        Button btnStartCapture = findViewById(R.id.btnStartCapture);

        txtDeviceId.setText("Staff Device ID: " + deviceId);

        btnOpenAcc.setOnClickListener(v -> {
            Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            startActivity(intent);
        });

        btnStartCapture.setOnClickListener(v -> requestScreenCapture());
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean accOk = RemoteAccessibilityService.isRunning();
        txtStatus.setText("Accessibility: " + (accOk ? "Enabled" : "Not Enabled"));
    }

    private void requestScreenCapture() {
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (mpm != null) {
            startActivityForResult(mpm.createScreenCaptureIntent(), REQ_MEDIA_PROJECTION);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_MEDIA_PROJECTION && resultCode == RESULT_OK && data != null) {
            Intent svc = new Intent(this, ScreenCaptureService.class);
            svc.putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode);
            svc.putExtra(ScreenCaptureService.EXTRA_DATA, data);
            startService(svc);
            txtStatus.setText("Approved session capture active - ID: " + deviceId);
        }
    }
}
