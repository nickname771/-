package com.localmouse.receiver;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private PowerButtonView powerBtn;
    private TextView tvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(32, 48, 32, 32);

        // Сверху заголовок "Локальный тачпад"
        TextView title = new TextView(this);
        title.setText("Локальный тачпад");
        title.setTextSize(28);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(Color.parseColor("#111827"));
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        // Центральный контейнер для большой серой кнопки Power
        LinearLayout centerBox = new LinearLayout(this);
        centerBox.setOrientation(LinearLayout.VERTICAL);
        centerBox.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams centerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);

        powerBtn = new PowerButtonView(this);
        int btnSize = Math.round(180 * getResources().getDisplayMetrics().density);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(btnSize, btnSize);
        centerBox.addView(powerBtn, btnParams);

        tvStatus = new TextView(this);
        tvStatus.setTextSize(16);
        tvStatus.setTextColor(Color.parseColor("#4B5563"));
        tvStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stParams.topMargin = Math.round(24 * getResources().getDisplayMetrics().density);
        centerBox.addView(tvStatus, stParams);

        root.addView(centerBox, centerParams);
        setContentView(root);

        powerBtn.setOnClickListener(v -> {
            if (!MouseAccessibilityService.isServiceRunning) {
                Toast.makeText(this, "Включите 'Локальный тачпад' в Спец. возможностях", Toast.LENGTH_LONG).show();
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else {
                MouseAccessibilityService.toggleListening(this);
                updateUi();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateUi();
    }

    private void updateUi() {
        boolean active = MouseAccessibilityService.isServiceRunning && MouseAccessibilityService.isListening;
        powerBtn.setActive(active);
        if (!MouseAccessibilityService.isServiceRunning) {
            tvStatus.setText("Нажмите кнопку, чтобы разрешить спец. возможности");
        } else if (active) {
            tvStatus.setText("ВКЛ — ожидание подключения телефона по Wi-Fi");
        } else {
            tvStatus.setText("ВЫКЛ — нажмите кнопку Power для запуска");
        }
    }

    // Большая серая круглая кнопка со значком Power
    private static class PowerButtonView extends View {
        private boolean active = false;
        private Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private GradientDrawable bg = new GradientDrawable();

        public PowerButtonView(Activity ctx) {
            super(ctx);
            bg.setShape(GradientDrawable.OVAL);
            setActive(false);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
        }

        public void setActive(boolean act) {
            this.active = act;
            bg.setColor(Color.parseColor(act ? "#6B7280" : "#9CA3AF"));
            bg.setStroke(Math.round(5 * getResources().getDisplayMetrics().density),
                    Color.parseColor(act ? "#111827" : "#4B5563"));
            setBackground(bg);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float cy = h / 2f;
            float r = w * 0.24f;

            strokePaint.setStrokeWidth(w * 0.055f);
            strokePaint.setColor(active ? Color.WHITE : Color.parseColor("#1F2937"));

            RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
            canvas.drawArc(oval, -60f, 300f, false, strokePaint);
            canvas.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.15f, strokePaint);
        }
    }
}
