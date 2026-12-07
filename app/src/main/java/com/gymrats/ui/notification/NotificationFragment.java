
package com.gymrats.ui.notification;

import android.os.Bundle;
import android.net.Uri;
import androidx.navigation.NavController;
import com.gymrats.R;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.WriteBatch;

import com.gymrats.databinding.FragmentNotificationBinding;
import com.gymrats.databinding.ItemNotificationBinding;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class NotificationFragment extends Fragment {

    private FragmentNotificationBinding binding;

    private FirebaseFirestore db;
    private ListenerRegistration notificationListener;

    private boolean examples;
    private int exampleRequest;
    private final java.util.Set<String> readExamples = new java.util.HashSet<>();

    private enum Example {
        REVIEW("review", "내 운동법에 별점 5점 후기가 등록됐어요.", "방금 전", true, false),
        FOLLOW("follow", "새 회원이 나를 팔로우했어요.", "오늘", true, false),
        REPLY("reply", "내 댓글에 답글이 달렸어요.", "오늘", true, true),
        POST("new_post", "팔로우한 회원이 새 운동법을 올렸어요.", "어제", false, false),
        CUP("world_cup_rank", "내 운동법이 월드컵에서 2위를 차지했어요.", "어제", false, false),
        COMMENT("comment", "내 운동법에 댓글이 달렸어요.", "이틀 전", false, true);

        final String type, message, time;
        final boolean today, initiallyRead;
        Example(String type, String message, String time, boolean today, boolean initiallyRead) {
            this.type = type;
            this.message = message;
            this.time = time;
            this.today = today;
            this.initiallyRead = initiallyRead;
        }
    }

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        resetExampleReads();
        if (state != null) {
            examples = state.getBoolean("examples");
            ArrayList<String> saved = state.getStringArrayList("readExamples");
            if (saved != null) { readExamples.clear(); readExamples.addAll(saved); }
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("examples", examples);
        out.putStringArrayList("readExamples", new ArrayList<>(readExamples));
    }

    private void resetExampleReads() {
        readExamples.clear();
        for (Example e : Example.values()) if (e.initiallyRead) readExamples.add(e.name());
    }

    // 읽지 않은 알림의 Firestore 문서 목록
    private final ArrayList<DocumentReference> unreadRefs =
            new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {

        binding = FragmentNotificationBinding.inflate(
                inflater, container, false
        );

        return binding.getRoot();
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();

        // 뒤로가기
        binding.btnBack.setOnClickListener(v ->
                NavHostFragment.findNavController(this)
                        .navigateUp()
        );

        // 모두 읽음
        binding.btnReadAll.setOnClickListener(v -> {
            if (!examples) { markAllAsRead(); return; }
            for (Example e : Example.values()) readExamples.add(e.name());
            renderExamples();
        });
        binding.toggleExamples.setOnClickListener(v -> { examples = !examples; switchInbox(); });
        binding.resetExamples.setOnClickListener(v -> { resetExampleReads(); renderExamples(); });

        if (android.os.Build.VERSION.SDK_INT >= 33 &&
                requireContext().checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED && savedInstanceState == null) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 34);
        }

        switchInbox();
    }

    private void switchInbox() {
        exampleRequest++;
        if (notificationListener != null) { notificationListener.remove(); notificationListener = null; }
        unreadRefs.clear();
        binding.todayContainer.removeAllViews();
        binding.previousContainer.removeAllViews();
        binding.toggleExamples.setText(examples ? "내 알림으로" : "예시 알림 보기");
        binding.resetExamples.setVisibility(examples ? View.VISIBLE : View.GONE);
        binding.btnReadAll.setEnabled(true);
        if (examples) renderExamples(); else loadNotifications();
    }

    private void renderExamples() {
        binding.todayContainer.removeAllViews();
        binding.previousContainer.removeAllViews();
        for (Example e : Example.values()) {
            addNotification(e.today ? binding.todayContainer : binding.previousContainer,
                    getIcon(e.type), e.message, e.time, !readExamples.contains(e.name()), () -> {
                        readExamples.add(e.name());
                        renderExamples();
                        boolean profile = e == Example.FOLLOW;
                        boolean cup = e == Example.CUP;
                        String kind = profile ? "프로필" : cup ? "월드컵 랭킹" : "게시글";
                        new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                                .setTitle("예시 알림")
                                .setMessage(e.message + "\n\n이 종류의 알림은 " + kind + " 화면으로 이동해요.")
                                .setNegativeButton("닫기", null)
                                .setPositiveButton(kind + " 예시 열기", (d, w) -> openExample(e))
                                .show();
                    });
        }
    }

    private void openExample(Example e) {
        int request = ++exampleRequest;
        boolean cup = e == Example.CUP;
        boolean profile = e == Example.FOLLOW;
        Query query = profile ? db.collection("publicProfiles")
                : db.collection(cup ? "worldCups" : "posts").whereEqualTo("status", "published");
        query.limit(1).get().addOnCompleteListener(task -> {
            if (binding == null || !examples || request != exampleRequest) return;
            if (!task.isSuccessful()) { showToast("예시 화면을 불러오지 못했어요."); return; }
            if (task.getResult().isEmpty()) { showToast("열 수 있는 예시 데이터가 아직 없어요."); return; }
            String id = task.getResult().getDocuments().get(0).getId();
            openTarget(e.type, cup ? id : null, profile || cup ? null : id, profile ? id : null);
        });
    }

    private void loadNotifications() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            showToast("로그인이 필요합니다.");
            return;
        }

        String uid = user.getUid();

        notificationListener = db.collection("users")
                .document(uid)
                .collection("notifications")
                .orderBy(
                        "createdAt",
                        Query.Direction.DESCENDING
                )
                .addSnapshotListener((snapshot, error) -> {

                    if (binding == null || examples) return;

                    if (error != null) {
                        Log.e("NOTIFICATION",
                                "알림 조회 실패", error);
                        showToast("알림을 불러오지 못했습니다.");
                        return;
                    }

                    if (snapshot == null) return;

                    // 기존 화면 초기화
                    binding.todayContainer.removeAllViews();
                    binding.previousContainer.removeAllViews();
                    unreadRefs.clear();

                    for (DocumentSnapshot document
                            : snapshot.getDocuments()) {

                        String type =
                                document.getString("type");

                        String message =
                                document.getString("message");

                        Boolean isRead =
                                document.getBoolean("isRead");

                        Timestamp createdAt =
                                document.getTimestamp("createdAt");

                        // isRead가 false인 알림만 미읽음 처리
                        boolean unread =
                                Boolean.FALSE.equals(isRead);

                        if (unread) {
                            unreadRefs.add(document.getReference());
                        }

                        LinearLayout container;

                        if (createdAt != null
                                && isToday(createdAt.toDate())) {
                            container = binding.todayContainer;
                        } else {
                            container = binding.previousContainer;
                        }

                        addNotification(
                                container,
                                getIcon(type),
                                message == null ? "" : message,
                                formatTime(createdAt),
                                unread,
                                () -> {
                                    if (unread) document.getReference().update("isRead", true)
                                            .addOnFailureListener(e -> Log.w("NOTIFICATION", "읽음 처리 실패", e));
                                    String actor = document.getString("actorId");
                                    if (actor == null) actor = document.getString("fromUid");
                                    openTarget(type, document.getString("cupId"), document.getString("postId"), actor);
                                }
                        );
                    }
                });
    }

    // 개별 알림 화면 구성
    private void addNotification(
            LinearLayout container,
            String icon,
            String message,
            String time,
            boolean unread,
            Runnable onOpen) {

        ItemNotificationBinding item =
                ItemNotificationBinding.inflate(
                        getLayoutInflater(),
                        container,
                        false
                );

        item.tvIcon.setText(icon);
        item.tvTitle.setText(message);
        item.tvTime.setText(time + (unread ? " · 안 읽음" : " · 읽음"));

        item.unreadDot.setVisibility(
                unread ? View.VISIBLE : View.GONE
        );

        item.notificationRow.setOnClickListener(v -> onOpen.run());

        container.addView(item.getRoot());
    }

    private void openTarget(String type, String cup, String post, String uid) {
        NavController nav = NavHostFragment.findNavController(this);
        if (nav.getCurrentDestination() == null ||
                nav.getCurrentDestination().getId() != R.id.notificationFragment) return;
        if (("world_cup_winner".equals(type) || "world_cup_rank".equals(type)) && cup != null) {
            Bundle args = new Bundle();
            args.putString("cupId", cup);
            nav.navigate(R.id.worldCupRankingFragment, args);
        } else if ("follow".equals(type)) {
            if (uid == null || uid.isEmpty()) { showToast("연결된 회원 정보가 없습니다."); return; }
            nav.navigate(Uri.parse("gymrats://author").buildUpon().appendPath(uid).build());
        } else if (post != null && !post.isEmpty()) {
            nav.navigate(Uri.parse("gymrats://post").buildUpon().appendPath(post).build());
        } else {
            showToast("연결된 게시글 정보가 없습니다.");
        }
    }

    // 모든 알림 읽음 처리
    private void markAllAsRead() {

        if (unreadRefs.isEmpty()) {
            showToast("읽지 않은 알림이 없습니다.");
            return;
        }

        // 변경 중인 목록의 복사본
        ArrayList<DocumentReference> targets =
                new ArrayList<>(unreadRefs);

        binding.btnReadAll.setEnabled(false);

        // 대량 알림도 처리하도록 batch 분할
        ArrayList<Task<Void>> tasks = new ArrayList<>();
        WriteBatch batch = db.batch();
        int count = 0;

        for (DocumentReference ref : targets) {

            batch.update(ref, "isRead", true);
            count++;

            if (count == 400) {
                tasks.add(batch.commit());
                batch = db.batch();
                count = 0;
            }
        }

        if (count > 0) {
            tasks.add(batch.commit());
        }

        Tasks.whenAll(tasks)
                .addOnSuccessListener(unused -> {
                    if (binding != null) {
                        binding.btnReadAll.setEnabled(true);
                    }
                    showToast("모든 알림을 읽었습니다.");
                })
                .addOnFailureListener(e -> {
                    Log.e("NOTIFICATION",
                            "모두 읽음 실패", e);

                    if (binding != null) {
                        binding.btnReadAll.setEnabled(true);
                    }

                    showToast("일부 알림을 처리하지 못했습니다.");
                });
    }

    // 알림 종류별 아이콘
    private String getIcon(String type) {
        if ("world_cup_winner".equals(type) || "world_cup_rank".equals(type)) return "🏆";

        if ("review".equals(type)) return "☆";
        if ("follow".equals(type)) return "♙";
        if ("comment".equals(type)) return "▢";

        return "▣";
    }

    // 오늘인지 확인
    private boolean isToday(Date date) {

        Calendar today = Calendar.getInstance();
        Calendar target = Calendar.getInstance();

        target.setTime(date);

        return today.get(Calendar.YEAR)
                == target.get(Calendar.YEAR)
                && today.get(Calendar.DAY_OF_YEAR)
                == target.get(Calendar.DAY_OF_YEAR);
    }

    // 알림 시간 표시
    private String formatTime(Timestamp timestamp) {

        if (timestamp == null) {
            return "시간 정보 없음";
        }

        Date date = timestamp.toDate();

        if (isToday(date)) {

            long difference = Math.max(
                    0L,
                    System.currentTimeMillis() - date.getTime()
            );

            long minutes = difference / 60000L;

            if (minutes < 1) return "방금 전";
            if (minutes < 60) return minutes + "분 전";

            return (minutes / 60) + "시간 전";
        }

        return new SimpleDateFormat(
                "M월 d일",
                Locale.KOREA
        ).format(date);
    }

    private void showToast(String message) {

        if (getContext() != null) {
            Toast.makeText(
                    requireContext(),
                    message,
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    @Override
    public void onDestroyView() {

        if (notificationListener != null) {
            notificationListener.remove();
            notificationListener = null;
        }

        exampleRequest++;
        unreadRefs.clear();
        binding = null;

        super.onDestroyView();
    }
}
