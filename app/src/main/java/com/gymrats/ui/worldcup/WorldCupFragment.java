package com.gymrats.ui.worldcup;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import com.google.firebase.firestore.FirebaseFirestore;
import com.gymrats.R;

/** Weekly hub and archive share a layout, with distinct navigation destinations. */
public class WorldCupFragment extends Fragment {
    public WorldCupFragment() { super(R.layout.fragment_worldcup); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private com.google.firebase.firestore.ListenerRegistration cupsListener;
    private boolean operator;
    private final java.util.Set<String> rewardRetries = new java.util.HashSet<>();
    private java.util.List<com.google.firebase.firestore.DocumentSnapshot> cups = new java.util.ArrayList<>();
    private String loadError;
    private boolean loaded;
    private final android.os.Handler clock = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refreshClock = new Runnable() {
        @Override public void run() {
            if (getView() != null) render(getView());
            scheduleRefresh();
        }
    };

    private void scheduleRefresh() {
        clock.removeCallbacks(refreshClock);
        if (!isResumed()) return;
        long now = System.currentTimeMillis();
        long delay = 30000L;
        for (com.google.firebase.firestore.DocumentSnapshot cup : cups) {
            long untilStart = time(cup, "startAt") - now;
            if (untilStart > 0) delay = Math.min(delay, untilStart);
        }
        clock.postDelayed(refreshClock, delay);
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        boolean archive = getArguments() != null && getArguments().getBoolean("archive");
        view.findViewById(R.id.cupArchiveHeader).setVisibility(archive ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.btnCupArchiveBack).setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());
        operator = false; loaded = false; loadError = null;
        rewardRetries.clear();
        render(view);
        WorldCupRepository.isOperator().addOnSuccessListener(allowed -> {
            if (getView() != view) return;
            operator = allowed; render(view);
        });
        cupsListener = FirebaseFirestore.getInstance().collection(WorldCupRepository.COLLECTION)
                .addSnapshotListener((snapshot, error) -> {
                    if (getView() != view) return;
                    loaded = true;
                    loadError = error == null ? null : "목록을 불러오지 못했습니다. 연결 또는 접근 권한을 확인해주세요.";
                    cups = snapshot == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(snapshot.getDocuments());
                    cups.sort((a, b) -> Long.compare(time(b, "startAt"), time(a, "startAt")));
                    render(view);
                    scheduleRefresh();
                });
    }
    private long time(com.google.firebase.firestore.DocumentSnapshot cup, String key) {
        com.google.firebase.Timestamp value = cup.getTimestamp(key);
        return value == null ? 0 : value.toDate().getTime();
    }
    private void render(View view) {
        LinearLayout content = view.findViewById(R.id.cupContent); content.removeAllViews();
        boolean archive = getArguments() != null && getArguments().getBoolean("archive");
        long now = System.currentTimeMillis();
        if (archive) {
            boolean hasEnded = false;
            for (com.google.firebase.firestore.DocumentSnapshot cup : cups)
                if (WorldCupRepository.ended(cup, now)) {
                    serverCard(content, cup, false);
                    hasEnded = true;
                }
            if (loaded && loadError == null && !hasEnded)
                text(content, "종료된 월드컵이 없습니다.", 16, false);
            if (loadError != null) text(content, loadError, 14, false);
            return;
        }
        LinearLayout heading = new LinearLayout(requireContext());
        heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        content.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        TextView title = new TextView(requireContext());
        title.setText("운동 이상형 월드컵");
        title.setTextSize(22);
        title.setTextColor(0xFF20242C);
        title.setTypeface(null, Typeface.BOLD);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (operator) {
            TextView add = new TextView(requireContext());
            add.setText("+");
            add.setTextSize(32);
            add.setTextColor(0xFF4169E1);
            add.setGravity(android.view.Gravity.CENTER);
            add.setContentDescription("월드컵 만들기");
            add.setOnClickListener(v -> NavHostFragment.findNavController(this)
                    .navigate(R.id.worldCupCreateFragment));
            heading.addView(add, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        if (!loaded) text(content, "월드컵 불러오는 중…", 14, false);
        if (loadError != null) {
            text(content, loadError, 14, false);
            button(content, "다시 불러오기", () -> {
                FirebaseFirestore.getInstance().collection(WorldCupRepository.COLLECTION)
                        .get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(task -> {
                            if (getView() != view) return;
                            if (task.isSuccessful()) { cups = task.getResult().getDocuments(); loadError = null; }
                            render(view);
                        });
            });
        }
        boolean active = false;
        for (com.google.firebase.firestore.DocumentSnapshot cup : cups) {
            if (WorldCupRepository.canPlay(cup, now) && !WorldCupRepository.ended(cup, now)) {
                if (!active) text(content, "이번 주 바로 플레이", 21, true);
                else if (countActiveBefore(cup, now) == 1) text(content, "진행 중인 월드컵", 21, true);
                serverCard(content, cup, false); active = true;
            }
        }
        if (loaded && loadError == null && !active) text(content, "현재 진행 중인 월드컵이 없습니다.", 16, false);
        text(content, "모집 중 · 플레이 예정", 21, true);
        boolean upcoming = false;
        for (com.google.firebase.firestore.DocumentSnapshot cup : cups) {
            if ("recruiting".equals(cup.getString("status"))
                    || ("published".equals(cup.getString("status")) && time(cup, "startAt") > now)) {
                serverCard(content, cup, true); upcoming = true;
            }
        }
        if (loaded && loadError == null && !upcoming) text(content, "모집 중이거나 예정된 월드컵이 없습니다.", 14, false);
        View archiveDivider = new View(requireContext());
        archiveDivider.setBackgroundColor(0xFFDDE3EC);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(-1, dp(1));
        dividerParams.topMargin = dp(20);
        dividerParams.bottomMargin = dp(12);
        content.addView(archiveDivider, dividerParams);
        button(content, "지난 월드컵  ›", () -> NavHostFragment.findNavController(this).navigate(R.id.worldCupArchiveFragment));
    }
    private int countActiveBefore(com.google.firebase.firestore.DocumentSnapshot target, long now) {
        int count = 0;
        for (com.google.firebase.firestore.DocumentSnapshot cup : cups) {
            if (cup.getId().equals(target.getId())) break;
            if (WorldCupRepository.canPlay(cup, now) && !WorldCupRepository.ended(cup, now)) count++;
        }
        return count;
    }
    private void serverCard(LinearLayout parent, com.google.firebase.firestore.DocumentSnapshot cup, boolean upcoming) {
        long now = System.currentTimeMillis();
        LinearLayout card = card(parent, false);
        java.util.List<WorldCupCandidate> candidates = WorldCupRepository.candidates(cup);
        CupThumbnailView image = thumbnail(card);
        if (!candidates.isEmpty()) image.load(candidates.get(0).thumbnailPath);
        text(card, cup.getString("title"), 22, true);
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("MM.dd HH:mm", java.util.Locale.KOREA);
        text(card, format.format(new java.util.Date(time(cup, "startAt"))) + " ~ "
                + format.format(new java.util.Date(time(cup, "endAt"))), 13, false);
        if (!upcoming) {
            boolean ended = "ENDED".equals(cup.getString("competitionStatus"));
            if (ended && operator && rewardRetries.add(cup.getId()))
                WorldCupStore.finalizeCup(cup.getId());
            if (ended) {
                text(card, "종료 후 플레이는 공식 랭킹에 반영되지 않습니다.", 13, false);
            } else text(card, candidates.size() + "강 · 진행 중", 14, false);
            playButton(card, cup.getId());
            button(card, ended ? "최종 랭킹 보기" : "전체 랭킹 보기", () -> {
                Bundle args = new Bundle(); args.putString("cupId", cup.getId());
                NavHostFragment.findNavController(this).navigate(R.id.worldCupRankingFragment, args);
            });
            if (operator && !ended) button(card, "월드컵 종료", () -> confirmEnd(cup.getId()));
        } else if ("recruiting".equals(cup.getString("status"))) {
            text(card, WorldCupRepository.recruiting(cup, now) ? "후보 모집 중 · 운영자 선정 후 대진 공개" : "모집 마감 · 대진 확정 대기", 14, false);
            if (WorldCupRepository.recruiting(cup, now)) button(card, "운동법 등록하고 참가 신청", () -> {
                Bundle args = new Bundle(); args.putString("worldCupId", cup.getId()); args.putBoolean("joinWorldCup", true);
                NavHostFragment.findNavController(this).navigate(R.id.postCreateFragment, args);
            });
            if (operator) button(card, "후보 선택 · 대진 확정", () -> {
                Bundle args = new Bundle(); args.putString("cupId", cup.getId());
                NavHostFragment.findNavController(this).navigate(R.id.worldCupCreateFragment, args);
            });
            if (operator) button(card, "모집 취소하기", () -> confirmCancelRecruitment(cup.getId()));
        } else {
            text(card, "대진 확정 · 시작 시각부터 플레이 가능", 14, false);
            button(card, "전체 랭킹 보기", () -> {
                Bundle args = new Bundle(); args.putString("cupId", cup.getId());
                NavHostFragment.findNavController(this).navigate(R.id.worldCupRankingFragment, args);
            });
        }
    }
    @Override public void onDestroyView() {
        if (cupsListener != null) { cupsListener.remove(); cupsListener = null; }
        super.onDestroyView();
    }
    @Override public void onResume() {
        super.onResume(); clock.removeCallbacks(refreshClock); clock.post(refreshClock);
    }
    @Override public void onPause() {
        clock.removeCallbacks(refreshClock); super.onPause();
    }
    private void playButton(LinearLayout parent, String id) {
        button(parent, "바로 플레이  →", () -> play(id));
    }
    private void play(String id) {
        Bundle args = new Bundle(); args.putString("cupId", id);
        NavHostFragment.findNavController(this).navigate(R.id.worldCupMatchFragment, args);
    }
    private void confirmCancelRecruitment(String cupId) {
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("모집을 취소할까요?")
                .setMessage("모집 중인 월드컵을 삭제합니다. 종료된 월드컵에는 남지 않으며, 신청자가 등록한 운동법 게시글과 영상은 피드에 유지됩니다.")
                .setNegativeButton("돌아가기", null).setPositiveButton("모집 취소", null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialog.setCancelable(false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            WorldCupRepository.cancelRecruitment(cupId).addOnCompleteListener(task -> {
                dialog.dismiss();
                if (!isAdded()) return;
                if (!task.isSuccessful()) new AlertDialog.Builder(requireContext())
                        .setTitle("모집 취소 실패")
                        .setMessage("모집 상태 또는 삭제 권한을 확인한 뒤 다시 시도해주세요.")
                        .setPositiveButton("확인", null).show();
            });
        }));
        dialog.show();
    }
    private void confirmEnd(String cupId) {
        String message = "월드컵을 종료하면 현재 랭킹이 최종 순위로 확정되며, 1~3위 후보의 소유자에게 순위에 따른 포인트가 지급됩니다.\n\n"
                + "종료 이후에도 사용자는 월드컵을 플레이하거나 댓글을 작성할 수 있지만, 새로운 플레이 결과는 랭킹에 반영되지 않습니다.\n\n"
                + "종료된 월드컵은 다시 진행 중 상태로 변경할 수 없습니다.";
        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle("월드컵을 종료하시겠습니까?").setMessage(message)
                .setNegativeButton("취소", null).setPositiveButton("종료하기", null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("처리 중…");
            WorldCupStore.finalizeCup(cupId).addOnCompleteListener(task -> {
                if (!isAdded()) return;
                if (task.isSuccessful()) dialog.dismiss();
                else {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("종료하기");
                    new AlertDialog.Builder(requireContext()).setMessage("종료하지 못했습니다. 다시 시도해주세요.")
                            .setPositiveButton("확인", null).show();
                }
            });
        }));
        dialog.show();
    }
    private LinearLayout card(LinearLayout parent, boolean half) {
        LinearLayout card = new LinearLayout(requireContext()); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(16), dp(12), dp(16));
        GradientDrawable bg = new GradientDrawable(); bg.setColor(0xFFFFFFFF); bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), 0xFFE1E5F0); card.setBackground(bg);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(half ? 0 : -1, -2, half ? 1 : 0);
        params.setMargins(half ? dp(4) : 0, dp(16), half ? dp(4) : 0, dp(8));
        parent.addView(card, params); return card;
    }
    private CupThumbnailView thumbnail(LinearLayout parent) {
        CupThumbnailView image = new CupThumbnailView(requireContext());
        image.setContentDescription("월드컵 운동 썸네일");
        parent.addView(image, new LinearLayout.LayoutParams(-1, dp(144))); image.load(null); return image;
    }
    private TextView text(LinearLayout parent, String value, int size, boolean bold) {
        TextView text = new TextView(requireContext()); text.setText(value); text.setTextSize(size);
        text.setTextColor(bold ? 0xFF202844 : 0xFF606A80);
        if (bold) text.setTypeface(null, Typeface.BOLD);
        text.setPadding(0, dp(12), 0, dp(6)); parent.addView(text);
        return text;
    }
    private void button(LinearLayout parent, String label, Runnable action) {
        androidx.appcompat.widget.AppCompatButton button =
                new androidx.appcompat.widget.AppCompatButton(requireContext(), null, 0);
        button.setText(label); button.setAllCaps(false);
        boolean destructive = "월드컵 종료".equals(label) || "모집 취소하기".equals(label);
        boolean ranking = "최종 랭킹 보기".equals(label) || "전체 랭킹 보기".equals(label)
                || "지난 월드컵  ›".equals(label);
        int accent = destructive ? 0xFFB84C59 : ranking ? 0xFF20242C : 0xFF4169E1;
        button.setTextColor(accent);
        button.setTextSize(14);
        button.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(requireContext(), R.font.pretendard_semibold));
        button.setSupportBackgroundTintList(null);
        button.setElevation(0); button.setStateListAnimator(null);
        button.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable surface = new GradientDrawable();
        surface.setCornerRadius(dp(14));
        surface.setColor(destructive ? 0x08B84C59 : ranking ? 0x0820242C : 0x0C4169E1);
        surface.setStroke(dp(1), destructive ? 0x30B84C59 : ranking ? 0x3020242C : 0x304169E1);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(0xFFFFFFFF); mask.setCornerRadius(dp(14));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(destructive ? 0x18B84C59 : ranking ? 0x1820242C : 0x184169E1), surface, mask));
        button.setMinHeight(dp(48)); button.setMinimumHeight(dp(48));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        parent.addView(button, params);
        button.setOnClickListener(v -> action.run());
    }
}
