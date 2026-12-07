package com.gymrats.ui.home;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class HomeWidgetStyle {
    static final int BLUE = 0xff4861ce, PALE = 0xffedf1fc, INK = 0xff202532,
            MUTED = 0xff626b78, LINE = 0xffe3e6ec, SURFACE = 0xfff6f7f9, WHITE = 0xffffffff;

    static int dp(Context c, int n) {
        return Math.round(c.getResources().getDisplayMetrics().density * n);
    }

    static GradientDrawable shape(Context c, int fill, int border, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(c, radius));
        if (border != 0) bg.setStroke(dp(c, 1), border);
        return bg;
    }

    static TextView text(Context c, String value, int size, int color, boolean bold) {
        TextView v = new TextView(c);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }

    static void style(Button b, int fill, int ink, int border) {
        Context c = b.getContext();
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setTextColor(ink);
        b.setStateListAnimator(null);
        b.setBackgroundTintList(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x224861ce),
                shape(c, fill, border, 12), null));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        b.setGravity(Gravity.CENTER);
    }

    static LinearLayout.LayoutParams row(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, top);
        return p;
    }

    private HomeWidgetStyle() {}
}
