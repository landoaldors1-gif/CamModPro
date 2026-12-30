package com.cammod.pro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

public class FloatingService extends Service {

    public static final String PREFS_NAME = "cammod_prefs";
    public static final String ACTION_START = "com.cammod.pro.ACTION_START";
    public static final String ACTION_STOP = "com.cammod.pro.ACTION_STOP";
    public static final String ACTION_CAM_UPDATE = "com.cammod.pro.CAM_UPDATE";

    private static final String CHANNEL_ID = "cammod_overlay_channel";
    private static final int NOTIFICATION_ID = 1001;

    public static volatile boolean isRunning = false;

    private WindowManager windowManager;
    private WindowManager.LayoutParams bubbleParams;
    private WindowManager.LayoutParams panelParams;

    private TextView bubbleView;
    private LinearLayout panelView;
    private boolean panelVisible = false;

    private SharedPreferences prefs;

    private boolean camEnabled = true;
    private int fov = 60;       // 10 .. 120
    private int pitch = 0;      // -90 .. +90
    private int yaw = 0;        // 0 .. 360
    private int roll = 0;       // 0 .. 360
    private int distance = 10;  // 2 .. 50

    private Switch swEnabled;
    private SeekBar sbFov, sbPitch, sbYaw, sbRoll, sbDistance;
    private TextView tvFovVal, tvPitchVal, tvYawVal, tvRollVal, tvDistanceVal;

    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        loadState();

        createNotificationChannel();
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        initFloatingBubble();
        initFloatingPanel();
        saveAndBroadcast();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        isRunning = false;
        removeViewSafe(bubbleView);
        removeViewSafe(panelView);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private int overlayType() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        @SuppressWarnings("deprecation")
        int legacy = WindowManager.LayoutParams.TYPE_PHONE;
        return legacy;
    }

    private void initFloatingBubble() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = dp(56);

        bubbleView = new TextView(this);
        bubbleView.setText("🎥");
        bubbleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        bubbleView.setGravity(Gravity.CENTER);
        bubbleView.setElevation(dp(8));

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#E6111827"));
        circle.setStroke(dp(2), Color.parseColor("#22D3EE"));
        bubbleView.setBackground(circle);

        bubbleParams = new WindowManager.LayoutParams(
                size,
                size,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        bubbleParams.gravity = Gravity.TOP | Gravity.START;
        bubbleParams.x = dp(16);
        bubbleParams.y = dm.heightPixels / 3;

        bubbleView.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;
            private long downTime;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                DisplayMetrics metrics = getResources().getDisplayMetrics();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = bubbleParams.x;
                        initY = bubbleParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        downTime = System.currentTimeMillis();
                        return true;

                    case MotionEvent.ACTION_MOVE:
                        int nx = initX + (int) (event.getRawX() - touchX);
                        int ny = initY + (int) (event.getRawY() - touchY);
                        bubbleParams.x = clamp(nx, 0, Math.max(0, metrics.widthPixels - size));
                        bubbleParams.y = clamp(ny, 0, Math.max(0, metrics.heightPixels - size));
                        try {
                            windowManager.updateViewLayout(bubbleView, bubbleParams);
                        } catch (Exception ignored) {}
                        return true;

                    case MotionEvent.ACTION_UP:
                        float dx = Math.abs(event.getRawX() - touchX);
                        float dy = Math.abs(event.getRawY() - touchY);
                        long dt = System.currentTimeMillis() - downTime;
                        if (dx < dp(8) && dy < dp(8) && dt < 350) {
                            togglePanel();
                        }
                        return true;
                }
                return false;
            }
        });

        windowManager.addView(bubbleView, bubbleParams);
    }

    private void initFloatingPanel() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int panelWidth = dp(296);

        panelView = new LinearLayout(this);
        panelView.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        panelView.setPadding(pad, pad, pad, pad);
        panelView.setVisibility(View.GONE);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#EB0F172A"));
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), Color.parseColor("#334155"));
        panelView.setBackground(bg);

        // Barra superior arrastavel
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(8));

        TextView title = new TextView(this);
        title.setText("🎥 CamMod Pro");
        title.setTextColor(Color.parseColor("#22D3EE"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        swEnabled = new Switch(this);
        swEnabled.setChecked(camEnabled);
        swEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
            camEnabled = isChecked;
            saveAndBroadcast();
        });
        header.addView(swEnabled);

        TextView btnClose = new TextView(this);
        btnClose.setText("  ✕ ");
        btnClose.setTextColor(Color.parseColor("#94A3B8"));
        btnClose.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btnClose.setTypeface(Typeface.DEFAULT_BOLD);
        btnClose.setOnClickListener(v -> togglePanel());
        header.addView(btnClose);

        header.setOnTouchListener(new View.OnTouchListener() {
            private int initX, initY;
            private float touchX, touchY;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                DisplayMetrics metrics = getResources().getDisplayMetrics();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initX = panelParams.x;
                        initY = panelParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int nx = initX + (int) (event.getRawX() - touchX);
                        int ny = initY + (int) (event.getRawY() - touchY);
                        panelParams.x = clamp(nx, 0, Math.max(0, metrics.widthPixels - panelWidth));
                        panelParams.y = clamp(ny, 0, Math.max(0, metrics.heightPixels - dp(120)));
                        try {
                            windowManager.updateViewLayout(panelView, panelParams);
                        } catch (Exception ignored) {}
                        return true;
                }
                return false;
            }
        });

        panelView.addView(header);

        // 5 Sliders obrigatorios
        tvFovVal = createValLabel();
        sbFov = addSliderRow("ZOOM / FOV", tvFovVal, 110, fov - 10, progress -> {
            fov = progress + 10;
            tvFovVal.setText(fov + "°");
            saveAndBroadcast();
        });

        tvPitchVal = createValLabel();
        sbPitch = addSliderRow("INCLINAÇÃO / Pitch", tvPitchVal, 180, pitch + 90, progress -> {
            pitch = progress - 90;
            tvPitchVal.setText((pitch > 0 ? "+" + pitch : String.valueOf(pitch)) + "°");
            saveAndBroadcast();
        });

        tvYawVal = createValLabel();
        sbYaw = addSliderRow("GIRO / Yaw", tvYawVal, 360, yaw, progress -> {
            yaw = progress;
            tvYawVal.setText(yaw + "°");
            saveAndBroadcast();
        });

        tvRollVal = createValLabel();
        sbRoll = addSliderRow("ROTAÇÃO / Roll", tvRollVal, 360, roll, progress -> {
            roll = progress;
            tvRollVal.setText(roll + "°");
            saveAndBroadcast();
        });

        tvDistanceVal = createValLabel();
        sbDistance = addSliderRow("DISTÂNCIA", tvDistanceVal, 48, distance - 2, progress -> {
            distance = progress + 2;
            tvDistanceVal.setText(distance + " m");
            saveAndBroadcast();
        });

        updateAllValueLabels();

        // Presets + Reset
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(8), 0, 0);

        actions.addView(presetBtn("Reset", v -> applyPreset(60, 0, 0, 0, 10)), weightParam(true));
        actions.addView(presetBtn("Drone", v -> applyPreset(95, -65, 0, 0, 32)), weightParam(true));
        actions.addView(presetBtn("Wide", v -> applyPreset(110, -10, 0, 0, 16)), weightParam(true));
        actions.addView(presetBtn("Fechar", v -> stopSelf()), weightParam(false));
        panelView.addView(actions);

        panelParams = new WindowManager.LayoutParams(
                panelWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.x = Math.max(0, (dm.widthPixels - panelWidth) / 2);
        panelParams.y = dp(72);

        windowManager.addView(panelView, panelParams);
    }

    private interface SliderListener {
        void onChanged(int progress);
    }

    private SeekBar addSliderRow(String label, TextView valTv, int max, int currentProgress, SliderListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextColor(Color.parseColor("#CBD5E1"));
        tvLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tvLabel.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(tvLabel, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(valTv);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(clamp(currentProgress, 0, max));
        sb.getProgressDrawable().setTint(Color.parseColor("#22D3EE"));
        sb.getThumb().setTint(Color.parseColor("#38BDF8"));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                listener.onChanged(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        row.addView(top);
        row.addView(sb);
        panelView.addView(row);
        return sb;
    }

    private TextView createValLabel() {
        TextView tv = new TextView(this);
        tv.setTextColor(Color.parseColor("#22D3EE"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.MONOSPACE);
        return tv;
    }

    private Button presetBtn(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        b.setTextColor(Color.WHITE);
        b.setPadding(dp(4), 0, dp(4), 0);
        b.setMinimumHeight(dp(34));
        b.setMinimumWidth(0);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor("#1E293B"));
        gd.setCornerRadius(dp(8));
        gd.setStroke(dp(1), Color.parseColor("#475569"));
        b.setBackground(gd);
        b.setOnClickListener(click);
        return b;
    }

    private LinearLayout.LayoutParams weightParam(boolean marginRight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        if (marginRight) lp.rightMargin = dp(6);
        return lp;
    }

    private void applyPreset(int newFov, int newPitch, int newYaw, int newRoll, int newDist) {
        fov = newFov;
        pitch = newPitch;
        yaw = newYaw;
        roll = newRoll;
        distance = newDist;
        sbFov.setProgress(fov - 10);
        sbPitch.setProgress(pitch + 90);
        sbYaw.setProgress(yaw);
        sbRoll.setProgress(roll);
        sbDistance.setProgress(distance - 2);
        updateAllValueLabels();
        saveAndBroadcast();
    }

    private void updateAllValueLabels() {
        tvFovVal.setText(fov + "°");
        tvPitchVal.setText((pitch > 0 ? "+" + pitch : String.valueOf(pitch)) + "°");
        tvYawVal.setText(yaw + "°");
        tvRollVal.setText(roll + "°");
        tvDistanceVal.setText(distance + " m");
    }

    private void togglePanel() {
        panelVisible = !panelVisible;
        panelView.setVisibility(panelVisible ? View.VISIBLE : View.GONE);
    }

    private void loadState() {
        camEnabled = prefs.getBoolean("enabled", true);
        fov = clamp(prefs.getInt("fov", 60), 10, 120);
        pitch = clamp(prefs.getInt("pitch", 0), -90, 90);
        yaw = clamp(prefs.getInt("yaw", 0), 0, 360);
        roll = clamp(prefs.getInt("roll", 0), 0, 360);
        distance = clamp(prefs.getInt("distance", 10), 2, 50);
    }

    private void saveAndBroadcast() {
        prefs.edit()
                .putBoolean("enabled", camEnabled)
                .putInt("fov", fov)
                .putInt("pitch", pitch)
                .putInt("yaw", yaw)
                .putInt("roll", roll)
                .putInt("distance", distance)
                .apply();

        // Grava JSON manual (sem Gson) para leitura pelo hook Frida
        String json = "{\"enabled\":" + camEnabled +
                ",\"fov\":" + fov +
                ",\"pitch\":" + pitch +
                ",\"yaw\":" + yaw +
                ",\"roll\":" + roll +
                ",\"distance\":" + distance + "}";
        try {
            File extDir = getExternalFilesDir(null);
            if (extDir != null) {
                File out = new File(extDir, "cam_config.json");
                try (FileOutputStream fos = new FileOutputStream(out, false)) {
                    fos.write(json.getBytes(StandardCharsets.UTF_8));
                }
            }
        } catch (Exception ignored) {}

        Intent update = new Intent(ACTION_CAM_UPDATE);
        update.putExtra("enabled", camEnabled);
        update.putExtra("fov", fov);
        update.putExtra("pitch", pitch);
        update.putExtra("yaw", yaw);
        update.putExtra("roll", roll);
        update.putExtra("distance", distance);
        sendBroadcast(update);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "CamMod Pro Overlay",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("Mantém o botão flutuante de câmera ativo");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent piOpen = PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent stopIntent = new Intent(this, FloatingService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent piStop = PendingIntent.getService(
                this, 1, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("CamMod Pro ativo")
                .setContentText("Botão flutuante 🎥 disponível na tela")
                .setContentIntent(piOpen)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        "Encerrar",
                        piStop
                ).build())
                .build();
    }

    private void removeViewSafe(View v) {
        if (v != null && windowManager != null) {
            try {
                windowManager.removeView(v);
            } catch (Exception ignored) {}
        }
    }

    private int clamp(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    private int dp(int val) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics()
        );
    }
}
