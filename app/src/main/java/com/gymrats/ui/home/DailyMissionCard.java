package com.gymrats.ui.home;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.gymrats.R;
import com.gymrats.ui.profile.DailyMissionRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Home card for the current KST day's missions. */
final class DailyMissionCard {
    private static final int BLUE = 0xFF4169E1;
    private static final int ORANGE = 0xFFF28C28;
    private static final int GRAY = 0xFF818A9A;
    private static final int MISSION_GRAY = 0xFF9CA5B3;
    private static final int CHECK_GREEN = 0xFF2E9E62;
    private static final int DARK = 0xFF202844;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private final Fragment host;
    private final LinearLayout slot;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> claimed = new HashSet<>();
    private final Set<String> pending = new HashSet<>();
    private ListenerRegistration progressListener;
    private ListenerRegistration rewardListener;
    private DocumentSnapshot progress;
    private long day = Long.MIN_VALUE;
    private TextView countdown;
    private boolean active;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!active) return;
            if (DailyMissionRepository.today() != day) bindDay();
            updateCountdown();
            handler.postDelayed(this, 1000);
        }
    };

    DailyMissionCard(Fragment host, LinearLayout slot) {
        this.host = host;
        this.slot = slot;
        bindDay();
    }

    void resume() {
        active = true;
        if (DailyMissionRepository.today() != day) bindDay();
        handler.removeCallbacks(ticker);
        ticker.run();
    }

    void pause() { active = false; handler.removeCallbacks(ticker); }

    void close() {
        pause();
        if (progressListener != null) progressListener.remove();
        if (rewardListener != null) rewardListener.remove();
        progressListener = null; rewardListener = null;
    }

    private void bindDay() {
        if (progressListener != null) progressListener.remove();
        if (rewardListener != null) rewardListener.remove();
        progress = null; claimed.clear(); pending.clear();
        day = DailyMissionRepository.today();
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) { render(); return; }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        progressListener = DailyMissionRepository.todayRef(db, uid, day)
                .addSnapshotListener((snapshot, error) -> {
                    if (error == null) { progress = snapshot; render(); }
                });
        rewardListener = db.collection("users").document(uid).collection("pointHistory")
                .whereIn(FieldPath.documentId(), Arrays.asList(
                        eventId("attendance"), eventId("likes"),
                        eventId("review"), eventId("all")))
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) return;
                    claimed.clear();
                    for (DocumentSnapshot entry : snapshot.getDocuments()) claimed.add(entry.getId());
                    render();
                });
        render();
    }

    private String eventId(String kind) {
        return "attendance".equals(kind) ? "login_" + day : "mission_" + kind + "_" + day;
    }

    private void claim(String kind) {
        if (!pending.add(kind)) return;
        render();
        DailyMissionRepository.claim(kind).addOnCompleteListener(task -> {
            pending.remove(kind);
            if (task.isSuccessful()) claimed.add(eventId(kind));
            else if (host.isAdded()) Toast.makeText(host.requireContext(),
                    "보상을 수령하지 못했습니다. 잠시 후 다시 시도해 주세요.", Toast.LENGTH_SHORT).show();
            render();
        });
    }

    private int dp(float n) { return Math.round(n * slot.getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView label(String value, int size, int color, boolean bold) {
        TextView v = new TextView(slot.getContext()); v.setText(value); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(null, Typeface.BOLD);
        return v;
    }
    private ProgressBar bar(int max, int value) {
        ProgressBar b = new ProgressBar(slot.getContext(), null, android.R.attr.progressBarStyleHorizontal);
        b.setMax(max); b.setProgress(value);
        b.setProgressTintList(ColorStateList.valueOf(BLUE));
        b.setProgressBackgroundTintList(ColorStateList.valueOf(0xFFE9EDF4));
        return b;
    }
    private void render() {
        if (!host.isAdded()) return;
        slot.removeAllViews();
        LinearLayout card = new LinearLayout(slot.getContext());
        card.setOrientation(LinearLayout.VERTICAL); card.setPadding(dp(16), dp(16), dp(16), dp(18));
        GradientDrawable background = shape(0xFFFFFFFF, 20); background.setStroke(dp(1), 0xFFE5E9F0);
        card.setBackground(background); card.setElevation(dp(2));
        slot.addView(card, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout heading = new LinearLayout(slot.getContext()); heading.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(-1, -2);
        headingParams.bottomMargin = dp(18);
        card.addView(heading, headingParams);
        heading.addView(label("일일 미션", 21, DARK, true), new LinearLayout.LayoutParams(0, -2, 1));
        countdown = label("◷ 00:00:00 남음", 12, GRAY, false);
        heading.addView(countdown); updateCountdown();

        int likes = Math.min(5, DailyMissionRepository.likedIds(progress).size());
        boolean review = progress != null && Boolean.TRUE.equals(progress.getBoolean("reviewDone"));
        int completed = 1 + (likes == 5 ? 1 : 0) + (review ? 1 : 0);

        row(card, R.drawable.ic_mission_calendar, "출석하기", "attendance", 1, 1, 10, false);
        divider(card);
        row(card, R.drawable.ic_mission_heart, "게시글 좋아요 누르기", "likes", likes, 5, 10, false);
        divider(card);
        row(card, R.drawable.ic_mission_comment, "운동 후기 작성하기", "review", review ? 1 : 0, 1, 10, false);

        View sectionLine = new View(slot.getContext());
        sectionLine.setBackgroundColor(0xFFDCE2EA);
        LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(-1, dp(1));
        sectionParams.topMargin = dp(18);
        sectionParams.bottomMargin = dp(8);
        card.addView(sectionLine, sectionParams);

        LinearLayout clear = new LinearLayout(slot.getContext()); clear.setGravity(Gravity.CENTER_VERTICAL);
        clear.setPadding(dp(10), dp(12), dp(10), dp(12)); clear.setBackground(shape(0xFFF4F5F7, 16));
        LinearLayout.LayoutParams clearParams = new LinearLayout.LayoutParams(-1, -2);
        clearParams.topMargin = dp(6); card.addView(clear, clearParams);
        row(clear, R.drawable.ic_mission_gift, "오늘의 미션 올클리어", "all", completed, 3, 20, true);
    }

    private void divider(LinearLayout parent) {
        View line = new View(slot.getContext()); line.setBackgroundColor(0xFFEEF0F4);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(1));
        params.topMargin = dp(10); params.bottomMargin = dp(10);
        parent.addView(line, params);
    }

    private void row(LinearLayout parent, int icon, String title, String kind,
                     int value, int target, int points, boolean clear) {
        LinearLayout horizontal = new LinearLayout(slot.getContext()); horizontal.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(horizontal, new LinearLayout.LayoutParams(-1, -2));
        ImageView badge = new ImageView(slot.getContext());
        badge.setImageResource(icon); badge.setPadding(dp(8), dp(8), dp(8), dp(8));
        badge.setImageTintList(ColorStateList.valueOf(clear ? ORANGE : BLUE));
        badge.setBackground(shape(clear ? 0xFFFFEDDA : 0xFFF1F2F4, 12));
        horizontal.addView(badge, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout middle = new LinearLayout(slot.getContext()); middle.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams middleParams = new LinearLayout.LayoutParams(0, -2, 1);
        middleParams.leftMargin = dp(10); middleParams.rightMargin = dp(8);
        horizontal.addView(middle, middleParams);
        middle.addView(label(title, clear ? 13 : 14, DARK, true));
        if (clear) {
            middle.addView(label("모든 일일 미션 완료하기 · " + value + "/3", 11, GRAY, false));
            middle.addView(label("추가 보상 +20P", 12, ORANGE, true));
        } else {
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(-1, dp(6));
            barParams.topMargin = dp(7); middle.addView(bar(target, value), barParams);
            middle.addView(label(value + "/" + target, 12, GRAY, true));
        }

        LinearLayout right = new LinearLayout(slot.getContext()); right.setGravity(Gravity.END);
        right.setOrientation(LinearLayout.VERTICAL);
        horizontal.addView(right, new LinearLayout.LayoutParams(dp(82), -2));
        if (!clear) right.addView(label("+" + points + "P", 13, GRAY, true));
        boolean received = claimed.contains(eventId(kind));
        boolean achieved = value >= target;
        TextView status = label(received ? "✓ 수령 완료" : achieved ? "보상 수령" : "진행 중",
                12, received ? (clear ? ORANGE : GRAY) : achieved ? 0xFFFFFFFF : GRAY,
                received || achieved);
        if (received) {
            SpannableString checked = new SpannableString("✓ 수령 완료");
            checked.setSpan(new ForegroundColorSpan(CHECK_GREEN), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            status.setText(checked);
        }
        status.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, dp(30));
        statusParams.topMargin = dp(3); right.addView(status, statusParams);
        if (achieved && !received) {
            status.setBackground(shape(clear ? ORANGE : BLUE, 16));
            status.setEnabled(!pending.contains(kind));
            status.setOnClickListener(v -> claim(kind));
        }
    }

    private void updateCountdown() {
        if (countdown == null) return;
        long next = LocalDate.now(KST).plusDays(1).atStartOfDay(KST).toInstant().toEpochMilli();
        long seconds = Math.max(0, (next - System.currentTimeMillis()) / 1000);
        countdown.setText(String.format(Locale.KOREA, "◷ %02d:%02d:%02d 남음",
                seconds / 3600, (seconds / 60) % 60, seconds % 60));
    }
}
