
package com.gymrats.ui.notification;

import android.os.Bundle;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;
import java.util.Collections;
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

    private ListenerRegistration followerListener;
    private SharedPreferences localReads;
    private List<DocumentSnapshot> alerts = Collections.emptyList();
    private List<DocumentSnapshot> followers = Collections.emptyList();
    private final ArrayList<String> unreadLocal = new ArrayList<>();
    private final java.util.Set<String> syncingReads = new java.util.HashSet<>();
    private String owner;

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
        binding.btnReadAll.setOnClickListener(v ->
                markAllAsRead()
        );

        if (android.os.Build.VERSION.SDK_INT >= 33 &&
                requireContext().checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED && savedInstanceState == null) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 34);
        }

        // Firestore 알림 조회
        loadNotifications();
    }

    private void loadNotifications() {

        FirebaseUser user =
                FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            showToast("로그인이 필요합니다.");
            return;
        }

        owner = user.getUid();
        localReads = requireContext().getSharedPreferences("follow_reads_" + owner, Context.MODE_PRIVATE);
        DocumentReference account = db.collection("users").document(owner);
        notificationListener = account.collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener((snapshot, error) -> {
                    if (!active(account)) return;
                    if (error != null) {
                        Log.e("NOTIFICATION", "알림 조회 실패", error);
                        showToast("일부 알림을 불러오지 못했습니다.");
                        return;
                    }
                    if (snapshot == null) return;
                    alerts = snapshot.getDocuments();
                    renderInbox();
                });

        // A relationship is visible even if the Cloud Function is delayed or offline.
        followerListener = account.collection("followers").addSnapshotListener((snapshot, error) -> {
            if (!active(account)) return;
            if (error != null) {
                Log.w("NOTIFICATION", "팔로워 조회 실패", error);
                return;
            }
            if (snapshot == null) return;
            followers = snapshot.getDocuments();
            renderInbox();
        });
    }

    private boolean active(DocumentReference account) {
        return binding != null && account.getId().equals(owner)
                && owner.equals(FirebaseAuth.getInstance().getUid());
    }

    private void renderInbox() {
        if (binding == null || !owner.equals(FirebaseAuth.getInstance().getUid())) return;
        binding.todayContainer.removeAllViews();
        binding.previousContainer.removeAllViews();
        unreadRefs.clear();
        unreadLocal.clear();
        for (FollowInbox.Row row : FollowInbox.merge(owner, alerts, followers)) {
            DocumentSnapshot doc = row.document;
            boolean locallyRead = row.key != null && localReads.getBoolean(row.key, false);
            if (locallyRead && !row.fallback && Boolean.FALSE.equals(doc.getBoolean("isRead"))) {
                syncLocalRead(row);
            }
            boolean unread = !locallyRead && (row.fallback || Boolean.FALSE.equals(doc.getBoolean("isRead")));
            if (unread) {
                if (row.fallback) unreadLocal.add(row.key);
                else unreadRefs.add(doc.getReference());
            }
            String message = row.fallback ? "새 팔로워가 생겼어요." : doc.getString("message");
            LinearLayout container = row.time != null && isToday(row.time.toDate())
                    ? binding.todayContainer : binding.previousContainer;
            addNotification(container, getIcon(row.type), message == null ? "" : message,
                    formatTime(row.time), unread, row);
        }
    }

    // A read may precede the function-created document. Only update the inbox.
    private void syncLocalRead(FollowInbox.Row row) {
        DocumentReference ref = row.document.getReference();
        String path = ref.getPath();
        if (!syncingReads.add(path)) return;
        SharedPreferences reads = localReads;
        ref.update("isRead", true).addOnCompleteListener(task -> {
            syncingReads.remove(path);
            if (task.isSuccessful()) reads.edit().remove(row.key).apply();
            else Log.w("NOTIFICATION", "팔로우 읽음 동기화 실패", task.getException());
        });
    }

    // 개별 알림 화면 구성
    private void addNotification(
            LinearLayout container,
            String icon,
            String message,
            String time,
            boolean unread,
            FollowInbox.Row row) {

        ItemNotificationBinding item =
                ItemNotificationBinding.inflate(
                        getLayoutInflater(),
                        container,
                        false
                );

        item.tvIcon.setText(icon);
        item.tvTitle.setText(message);
        item.tvTime.setText(time);

        item.unreadDot.setVisibility(
                unread ? View.VISIBLE : View.GONE
        );

        // 개별 알림 읽음 처리
        item.notificationRow.setOnClickListener(v -> {

            if (unread && row.fallback) {
                localReads.edit().putBoolean(row.key, true).apply();
                renderInbox();
            } else if (unread) {
                row.document.getReference().update("isRead", true)
                        .addOnFailureListener(e -> Log.w("NOTIFICATION", "읽음 처리 실패", e));
            }
            openTarget(row);
        });

        container.addView(item.getRoot());
    }

    private void openTarget(FollowInbox.Row row) {
        DocumentSnapshot document = row.document;
        NavController nav = NavHostFragment.findNavController(this);
        if (nav.getCurrentDestination() == null ||
                nav.getCurrentDestination().getId() != R.id.notificationFragment) return;
        String type = row.type;
        String cup = document.getString("cupId");
        String post = document.getString("postId");
        if (("world_cup_winner".equals(type) || "world_cup_rank".equals(type)) && cup != null) {
            Bundle args = new Bundle();
            args.putString("cupId", cup);
            nav.navigate(R.id.worldCupRankingFragment, args);
        } else if ("follow".equals(type)) {
            String uid = row.actor;
            if (uid == null) uid = document.getString("fromUid");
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

        boolean hadLocal = !unreadLocal.isEmpty();
        if (hadLocal) {
            SharedPreferences.Editor editor = localReads.edit();
            for (String key : unreadLocal) editor.putBoolean(key, true);
            editor.apply();
            renderInbox();
        }
        if (hadLocal && unreadRefs.isEmpty()) {
            showToast("모든 알림을 읽었습니다.");
            return;
        }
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

        if (followerListener != null) followerListener.remove();
        followerListener = null;
        alerts = Collections.emptyList();
        followers = Collections.emptyList();
        unreadLocal.clear();
        unreadRefs.clear();
        binding = null;

        super.onDestroyView();
    }
}
