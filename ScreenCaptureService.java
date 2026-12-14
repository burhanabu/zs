package com.officehelp.staff;

import android.app.Activity;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.DisplayMetrics;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

public class ScreenCaptureService extends Service {
    public static final String EXTRA_RESULT_CODE = "result_code";
    public static final String EXTRA_DATA = "data";

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread workerThread;
    private Handler workerHandler;
    private MqttClientHelper mqtt;
    private String deviceId;

    @Override
    public void onCreate() {
        super.onCreate();
        deviceId = DeviceIdentity.getOrCreateId(this);

        mqtt = new MqttClientHelper();
        String cmdTopic = "officehelp/devices/" + deviceId + "/cmd";
        String presenceTopic = "officehelp/devices/" + deviceId + "/status";
        String payload = "ONLINE|" + deviceId + "|" + DeviceIdentity.getLabel(this);
        mqtt.startLoop("cap_" + deviceId, cmdTopic, presenceTopic, payload, null);

        workerThread = new HandlerThread("ScreenCapThread");
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.hasExtra(EXTRA_RESULT_CODE)) {
            int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            if (resultCode == Activity.RESULT_OK && data != null) {
                startProjection(resultCode, data);
            }
        }
        return START_STICKY;
    }

    private void startProjection(int resultCode, Intent data) {
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (mpm == null) return;
        projection = mpm.getMediaProjection(resultCode, data);
        if (projection == null) return;

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int width = Math.max(320, dm.widthPixels / 2);
        int height = Math.max(560, dm.heightPixels / 2);
        int density = dm.densityDpi;

        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        virtualDisplay = projection.createVirtualDisplay(
            "OfficeHelpCap", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader.getSurface(), null, workerHandler
        );

        workerHandler.postDelayed(captureRunnable, 800);
    }

    private final Runnable captureRunnable = new Runnable() {
        @Override
        public void run() {
            sendLatestFrame();
            if (workerHandler != null) {
                workerHandler.postDelayed(this, 800);
            }
        }
    };

    private void sendLatestFrame() {
        if (imageReader == null || mqtt == null) return;
        Image img = null;
        try {
            img = imageReader.acquireLatestImage();
            if (img == null) return;

            int width = img.getWidth();
            int height = img.getHeight();
            Image.Plane[] planes = img.getPlanes();
            ByteBuffer buffer = planes[0].getBuffer();
            int pixelStride = planes[0].getPixelStride();
            int rowStride = planes[0].getRowStride();
            int rowPadding = rowStride - pixelStride * width;

            Bitmap bmp = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888);
            bmp.copyPixelsFromBuffer(buffer);
            Bitmap cropped = Bitmap.createBitmap(bmp, 0, 0, width, height);
            bmp.recycle();

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            cropped.compress(Bitmap.CompressFormat.JPEG, 55, baos);
            cropped.recycle();

            byte[] jpeg = baos.toByteArray();
            mqtt.publish("officehelp/devices/" + deviceId + "/frame", jpeg, false);
        } catch (Exception ignored) {
        } finally {
            if (img != null) img.close();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (workerHandler != null) workerHandler.removeCallbacksAndMessages(null);
        if (virtualDisplay != null) virtualDisplay.release();
        if (imageReader != null) imageReader.close();
        if (projection != null) projection.stop();
        if (workerThread != null) workerThread.quitSafely();
        if (mqtt != null) mqtt.stop();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
