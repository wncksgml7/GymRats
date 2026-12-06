package com.gymrats.ui.community;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.core.content.res.ResourcesCompat;
import com.bumptech.glide.Glide;
import com.google.firebase.storage.FirebaseStorage;
import com.gymrats.R;

final class PostDetailUi {
    private PostDetailUi() { }
    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
    static void font(TextView text, int resource) {
        Typeface font = ResourcesCompat.getFont(text.getContext(), resource);
        text.setTypeface(font);
    }
    static void avatar(ImageView image, String path) {
        image.setTag(path);
        image.setBackgroundResource(R.drawable.detail_avatar);
        image.setClipToOutline(true);
        image.setPadding(dp(image.getContext(), 8), dp(image.getContext(), 8), dp(image.getContext(), 8), dp(image.getContext(), 8));
        image.setImageResource(R.drawable.detail_ic_person);
        image.setImageTintList(android.content.res.ColorStateList.valueOf(image.getContext().getColor(R.color.detail_primary)));
        if (path == null || path.isEmpty()) return;
        FirebaseStorage.getInstance().getReference().child(path).getDownloadUrl().addOnSuccessListener(uri -> {
            if (!path.equals(image.getTag()) || !image.isAttachedToWindow()) return;
            image.setPadding(0, 0, 0, 0);
            image.setImageTintList(null);
            Glide.with(image).load(uri).circleCrop().error(R.drawable.detail_ic_person).into(image);
        });
    }
    static void copyMenu(View anchor, String text) {
        showMenu(anchor, text, null);
    }
    static void postMenu(View anchor, String text, Runnable report) {
        showMenu(anchor, text, report);
    }
    static void postMenu(View anchor, String text, Runnable report, Runnable manage) {
        PopupMenu popup = new PopupMenu(new ContextThemeWrapper(anchor.getContext(), R.style.GymRatsPostPopupTheme), anchor);
        popup.getMenu().add("내용 복사").setOnMenuItemClickListener(item -> {
            ClipboardManager clipboard = (ClipboardManager) anchor.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("GymRats", text)); return true;
        });
        popup.getMenu().add("신고하기").setOnMenuItemClickListener(item -> { report.run(); return true; });
        if (Boolean.TRUE.equals(anchor.getTag(com.gymrats.R.id.btnPostMore)))
            popup.getMenu().add("신고 관리하기").setOnMenuItemClickListener(item -> { manage.run(); return true; });
        popup.show();
    }
    private static void showMenu(View anchor, String text, Runnable report) {
        PopupMenu popup = new PopupMenu(new ContextThemeWrapper(anchor.getContext(), R.style.GymRatsPostPopupTheme), anchor);
        popup.getMenu().add("내용 복사").setOnMenuItemClickListener(item -> {
            ClipboardManager clipboard = (ClipboardManager) anchor.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("GymRats", text));
            return true;
        });
        if (report != null) popup.getMenu().add("신고하기").setOnMenuItemClickListener(item -> {
            report.run();
            return true;
        });
        popup.show();
    }
}
