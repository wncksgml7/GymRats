package com.gymrats.ui.common;

import android.graphics.Paint;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.gymrats.R;

public final class EditFieldLabel {
    private EditFieldLabel() {}

    public static void add(LinearLayout parent, String title) {
        TextView label = new TextView(parent.getContext());
        label.setText(title);
        label.setTextSize(13);
        label.setTextColor(0xFF454C59);
        label.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(parent.getContext(), R.font.pretendard_semibold));
        label.setPaintFlags(label.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        float density = parent.getResources().getDisplayMetrics().density;
        label.setPadding(Math.round(4 * density), Math.round(14 * density), 0, Math.round(4 * density));
        parent.addView(label);
    }
}
