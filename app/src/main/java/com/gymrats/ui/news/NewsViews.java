package com.gymrats.ui.news;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.gymrats.R;
import java.text.SimpleDateFormat;
import java.util.Locale;

public final class NewsViews {
    public static int dp(View view, int value) { return Math.round(value * view.getResources().getDisplayMetrics().density); }
    public static TextView text(LinearLayout parent, String text, int size, boolean bold) {
        TextView label = new TextView(parent.getContext()); label.setText(text); label.setTextSize(size);
        label.setTextColor(bold ? 0xFF202844 : 0xFF657087);
        if (bold) label.setTypeface(null, Typeface.BOLD);
        label.setPadding(0, dp(parent, 4), 0, dp(parent, 4)); parent.addView(label); return label;
    }
    public static String date(DocumentSnapshot post) {
        Timestamp timestamp = post.getTimestamp("createdAt");
        return timestamp == null ? "등록 중" : new SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(timestamp.toDate());
    }
    public static void row(Fragment fragment, LinearLayout parent, DocumentSnapshot post, boolean compact) {
        LinearLayout row = new LinearLayout(parent.getContext()); row.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(parent, compact ? 12 : 16); row.setPadding(padding, padding, padding, padding);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0xFFFFFFFF); bg.setCornerRadius(dp(parent, 14));
        bg.setStroke(dp(parent, 1), 0xFFE7EAF3); row.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2); params.bottomMargin = dp(parent, 8);
        parent.addView(row, params);
        text(row, post.getString("category") + "  ·  " + date(post), 12, false);
        TextView title = text(row, post.getString("title") + "  ›", compact ? 16 : 18, true);
        title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END);
        if (!compact) {
            TextView preview = text(row, post.getString("body"), 14, false);
            preview.setMaxLines(2); preview.setEllipsize(TextUtils.TruncateAt.END);
        }
        row.setFocusable(true); row.setClickable(true);
        row.setOnClickListener(v -> {
            Bundle args = new Bundle(); args.putString("announcementId", post.getId());
            NavHostFragment.findNavController(fragment).navigate(R.id.announcementDetailFragment, args);
        });
    }
    private NewsViews() {}
}
