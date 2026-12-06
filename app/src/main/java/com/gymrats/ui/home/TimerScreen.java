package com.gymrats.ui.home;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.TextViewCompat;

import static com.gymrats.ui.home.HomeWidgetStyle.*;

final class TimerScreen extends Dialog {
    final boolean rest;
    private final TextView clock;
    private final TextView status;
    private final Button toggle;
    private final Button[] presets;

    TimerScreen(Context c, boolean rest, Runnable toggleAction, Runnable resetAction, Button[] sourcePresets) {
        super(c, android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        this.rest = rest;
        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(WHITE);
        LinearLayout page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(c, 20);
        page.setPadding(pad, pad, pad, pad);
        scroll.addView(page);
        setContentView(scroll);

        Button back = new Button(c);
        back.setText("‹  홈으로");
        style(back, SURFACE, INK, 0);
        back.setOnClickListener(v -> dismiss());
        page.addView(back, new LinearLayout.LayoutParams(-2, dp(c, 48)));

        LinearLayout dial = new LinearLayout(c);
        dial.setOrientation(LinearLayout.VERTICAL);
        dial.setGravity(Gravity.CENTER);
        dial.setMinimumHeight(dp(c, 190));
        page.addView(dial, new LinearLayout.LayoutParams(-1, -2, 1));
        dial.addView(text(c, rest ? "휴식 타이머" : "운동 타이머", 20, INK, true));
        clock = text(c, "", 66, INK, false);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setFontFeatureSettings("tnum");
        clock.setSingleLine(true);
        clock.setGravity(Gravity.CENTER);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(clock, 20, 72, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        dial.addView(clock, new LinearLayout.LayoutParams(-1, dp(c, 102)));
        status = text(c, "", 14, BLUE, true);
        status.setBackground(shape(c, PALE, 0, 20));
        status.setPadding(pad, dp(c, 6), pad, dp(c, 6));
        dial.addView(status);

        presets = new Button[rest ? sourcePresets.length : 0];
        if (rest) {
            LinearLayout strip = new LinearLayout(c);
            page.addView(strip, row(c, 10));
            for (int i = 0; i < presets.length; i++) {
                Button source = sourcePresets[i];
                Button b = new Button(c);
                b.setText(source.getText());
                b.setOnClickListener(v -> source.performClick());
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 48), 1);
                if (i > 0) p.leftMargin = dp(c, 4);
                strip.addView(b, p);
                presets[i] = b;
            }
        }
        toggle = new Button(c);
        style(toggle, BLUE, WHITE, 0);
        toggle.setOnClickListener(v -> toggleAction.run());
        page.addView(toggle, row(c, 12));
        Button reset = new Button(c);
        reset.setText("초기화");
        style(reset, WHITE, MUTED, LINE);
        reset.setOnClickListener(v -> resetAction.run());
        page.addView(reset, row(c, 8));
    }

    private int lastSelected = -1;

    void render(CharSequence time, boolean running, boolean initial, int selectedSeconds) {
        clock.setText(time);
        String state = running ? (rest ? "휴식 중" : "운동 중")
                : initial ? "준비" : rest && "00:00".contentEquals(time) ? "휴식 완료" : "일시정지";
        status.setText(state);
        toggle.setText(running ? "일시정지" : initial || state.equals("휴식 완료") ? "시작" : "계속");
        if (rest && lastSelected != selectedSeconds) {
            lastSelected = selectedSeconds;
            for (int i = 0; i < presets.length; i++) {
                boolean selected = selectedSeconds == 30 * (i + 1);
                style(presets[i], selected ? PALE : SURFACE, selected ? BLUE : MUTED, 0);
            }
        }
    }

    @Override public void onStart() {
        super.onStart();
        Window w = getWindow();
        if (w == null) return;
        w.setLayout(-1, -1);
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowInsetsControllerCompat bars = new WindowInsetsControllerCompat(w, w.getDecorView());
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
    }
}
