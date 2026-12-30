package com.cammod.pro;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private static final int REQ_NOTIF = 101;
    private TextView tvStatusOverlay;
    private TextView tvStatusNotif;
    private TextView tvStatusService;
    private TextView tvCurrentValues;
    private String fridaScript = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        fridaScript = loadAsset("cammod_hook.js");
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0B1120"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, dp(24), p, dp(32));

        // Cabecalho
        LinearLayout header = cardLayout("#111827", "#22D3EE", 16);
        TextView title = new TextView(this);
        title.setText("🎥 CamMod Pro");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Painel Flutuante de Câmera & Hook Frida • Java Puro");
        sub.setTextColor(Color.parseColor("#94A3B8"));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(4), 0, 0);
        header.addView(sub);
        root.addView(header, marginParams(0, 0, 0, dp(14)));

        // Card de permissoes e status
        LinearLayout statusCard = cardLayout("#111827", "#334155", 14);
        statusCard.addView(sectionTitle("STATUS DO SISTEMA"));

        tvStatusOverlay = statusLine();
        tvStatusNotif = statusLine();
        tvStatusService = statusLine();
        statusCard.addView(tvStatusOverlay);
        statusCard.addView(tvStatusNotif);
        statusCard.addView(tvStatusService);

        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        permRow.setPadding(0, dp(10), 0, 0);

        Button btnOverlayPerm = styledButton("Permissão Overlay", "#1E293B", "#22D3EE");
        btnOverlayPerm.setOnClickListener(v -> requestOverlayPermission());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp1.rightMargin = dp(8);
        permRow.addView(btnOverlayPerm, lp1);

        Button btnNotifPerm = styledButton("Notificações", "#1E293B", "#38BDF8");
        btnNotifPerm.setOnClickListener(v -> requestNotifPermission());
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        permRow.addView(btnNotifPerm, lp2);

        statusCard.addView(permRow);
        root.addView(statusCard, marginParams(0, 0, 0, dp(14)));

        // Controles principais
        LinearLayout ctrlCard = cardLayout("#111827", "#334155", 14);
        ctrlCard.addView(sectionTitle("CONTROLE DO OVERLAY"));

        Button btnStart = styledButton("▶ INICIAR OVERLAY FLUTUANTE", "#10B981", "#042F2E");
        btnStart.setTypeface(Typeface.DEFAULT_BOLD);
        btnStart.setOnClickListener(v -> startFloatingOverlay());
        ctrlCard.addView(btnStart, marginParams(0, 0, 0, dp(10)));

        Button btnStop = styledButton("⏹ PARAR SERVIÇO", "#DC2626", "#FFFFFF");
        btnStop.setOnClickListener(v -> stopFloatingOverlay());
        ctrlCard.addView(btnStop, marginParams(0, 0, 0, 0));
        root.addView(ctrlCard, marginParams(0, 0, 0, dp(14)));

        // Parametros salvos
        LinearLayout paramCard = cardLayout("#111827", "#334155", 14);
        paramCard.addView(sectionTitle("PARÂMETROS ATUAIS"));
        tvCurrentValues = new TextView(this);
        tvCurrentValues.setTextColor(Color.parseColor("#E2E8F0"));
        tvCurrentValues.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvCurrentValues.setTypeface(Typeface.MONOSPACE);
        paramCard.addView(tvCurrentValues);
        root.addView(paramCard, marginParams(0, 0, 0, dp(14)));

        // Hook Frida
        LinearLayout fridaCard = cardLayout("#111827", "#334155", 14);
        fridaCard.addView(sectionTitle("FRIDA HOOK (assets/cammod_hook.js)"));

        Button btnCopyFrida = styledButton("📋 COPIAR SCRIPT FRIDA", "#0E7490", "#FFFFFF");
        btnCopyFrida.setOnClickListener(v -> copyFridaScript());
        fridaCard.addView(btnCopyFrida, marginParams(0, 0, 0, dp(10)));

        TextView tvFrida = new TextView(this);
        tvFrida.setText(fridaScript);
        tvFrida.setTextColor(Color.parseColor("#94A3B8"));
        tvFrida.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvFrida.setTypeface(Typeface.MONOSPACE);
        tvFrida.setBackgroundColor(Color.parseColor("#090E1A"));
        tvFrida.setPadding(dp(10), dp(10), dp(10), dp(10));
        fridaCard.addView(tvFrida);

        root.addView(fridaCard);

        scroll.addView(root);
        return scroll;
    }

    private void refreshStatus() {
        boolean hasOverlay = Settings.canDrawOverlays(this);
        tvStatusOverlay.setText("• Sobreposição: " + (hasOverlay ? "✅ Concedida" : "⚠️ Pendente"));
        tvStatusOverlay.setTextColor(hasOverlay ? Color.parseColor("#34D399") : Color.parseColor("#FBBF24"));

        boolean hasNotif = true;
        if (Build.VERSION.SDK_INT >= 33) {
            hasNotif = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        tvStatusNotif.setText("• Notificações: " + (hasNotif ? "✅ Permitida" : "⚠️ Recomendada"));
        tvStatusNotif.setTextColor(hasNotif ? Color.parseColor("#34D399") : Color.parseColor("#FBBF24"));

        boolean running = FloatingService.isRunning;
        tvStatusService.setText("• Serviço Flutuante: " + (running ? "● Ativo" : "○ Parado"));
        tvStatusService.setTextColor(running ? Color.parseColor("#22D3EE") : Color.parseColor("#94A3B8"));

        SharedPreferences prefs = getSharedPreferences(FloatingService.PREFS_NAME, MODE_PRIVATE);
        boolean enabled = prefs.getBoolean("enabled", true);
        int fov = prefs.getInt("fov", 60);
        int pitch = prefs.getInt("pitch", 0);
        int yaw = prefs.getInt("yaw", 0);
        int roll = prefs.getInt("roll", 0);
        int dist = prefs.getInt("distance", 10);

        tvCurrentValues.setText(
                "Estado    : " + (enabled ? "ATIVO" : "DESATIVADO") + "\n" +
                "ZOOM/FOV  : " + fov + "° (10–120)\n" +
                "INCLINAÇÃO: " + (pitch > 0 ? "+" + pitch : pitch) + "° (-90–+90)\n" +
                "GIRO/YAW  : " + yaw + "° (0–360)\n" +
                "ROTAÇÃO   : " + roll + "° (0–360)\n" +
                "DISTÂNCIA : " + dist + " (2–50)"
        );
    }

    private void requestOverlayPermission() {
        Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
        );
        startActivity(intent);
    }

    private void requestNotifPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        } else {
            Toast.makeText(this, "Notificações já liberadas nesta versão do Android.", Toast.LENGTH_SHORT).show();
        }
    }

    private void startFloatingOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Conceda a permissão de sobreposição primeiro.", Toast.LENGTH_LONG).show();
            requestOverlayPermission();
            return;
        }
        Intent svc = new Intent(this, FloatingService.class);
        svc.setAction(FloatingService.ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svc);
        } else {
            startService(svc);
        }
        Toast.makeText(this, "Overlay 🎥 iniciado! Toque na bolha para abrir o painel.", Toast.LENGTH_SHORT).show();
        getWindow().getDecorView().postDelayed(this::refreshStatus, 250);
    }

    private void stopFloatingOverlay() {
        stopService(new Intent(this, FloatingService.class));
        Toast.makeText(this, "Overlay encerrado.", Toast.LENGTH_SHORT).show();
        getWindow().getDecorView().postDelayed(this::refreshStatus, 250);
    }

    private void copyFridaScript() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("cammod_hook.js", fridaScript));
            Toast.makeText(this, "cammod_hook.js copiado!", Toast.LENGTH_SHORT).show();
        }
    }

    private String loadAsset(String name) {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = getAssets().open(name);
             BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
        } catch (Exception e) {
            sb.append("// Erro ao ler asset: ").append(e.getMessage());
        }
        return sb.toString();
    }

    private LinearLayout cardLayout(String bgHex, String strokeHex, int radiusDp) {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        int p = dp(14);
        ll.setPadding(p, p, p, p);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(radiusDp));
        gd.setStroke(dp(1), Color.parseColor(strokeHex));
        ll.setBackground(gd);
        return ll;
    }

    private TextView sectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#22D3EE"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private TextView statusLine() {
        TextView tv = new TextView(this);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setPadding(0, dp(2), 0, dp(2));
        return tv;
    }

    private Button styledButton(String text, String bgHex, String textHex) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setTextColor(Color.parseColor(textHex));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        btn.setGravity(Gravity.CENTER);
        btn.setMinimumHeight(dp(46));
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(bgHex));
        gd.setCornerRadius(dp(10));
        btn.setBackground(gd);
        return btn;
    }

    private LinearLayout.LayoutParams marginParams(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private int dp(int val) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics()
        );
    }
}
