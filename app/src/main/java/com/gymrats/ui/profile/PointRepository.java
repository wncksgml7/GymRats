package com.gymrats.ui.profile;

import android.util.Log;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

/** Demo point ledger. Balance and unique award record are written in one transaction. */
public final class PointRepository {
    private static final FirebaseFirestore DB = FirebaseFirestore.getInstance();
    private PointRepository() { }

    public static Task<Boolean> dailyLogin() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forResult(false);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        String day = today.toString();
        return award(uid, "login_" + today.toEpochDay(), 10, "daily_login", day, "", today.toEpochDay());
    }

    public static Task<Boolean> review(String postId, String reviewId) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forResult(false);
        return award(uid, "review_" + postId, 10, "post_review", postId, reviewId);
    }

    public static Task<Boolean> award(String uid, String eventId, long amount,
                                      String reason, String relatedId, String sourceId) {
        return award(uid, eventId, amount, reason, relatedId, sourceId, null);
    }

    public static Task<Boolean> mission(String uid, String eventId, long amount,
                                        String reason, long day) {
        return award(uid, eventId, amount, reason, String.valueOf(day), "", day);
    }

    private static Task<Boolean> award(String uid, String eventId, long amount,
                                      String reason, String relatedId, String sourceId, Long dayNumber) {
        if (uid == null || uid.isEmpty() || eventId == null || eventId.contains("/"))
            return Tasks.forException(new IllegalArgumentException("잘못된 포인트 이벤트입니다."));
        DocumentReference user = DB.collection("users").document(uid);
        DocumentReference history = user.collection("pointHistory").document(eventId);
        DocumentReference mission = reason.startsWith("daily_") && !"daily_login".equals(reason)
                ? DailyMissionRepository.todayRef(DB, uid, dayNumber) : null;
        boolean rankAward = reason.matches("world_cup_rank_[123]");
        int rank = rankAward ? Integer.parseInt(reason.substring(reason.length() - 1)) : 0;
        Task<Boolean> pointTask = DB.runTransaction(tx -> {
            DocumentSnapshot userDoc = tx.get(user);
            DocumentSnapshot old = tx.get(history);
            DocumentSnapshot progress = mission == null ? null : tx.get(mission);
            if (old.exists()) return false;
            if (!userDoc.exists()) {
                if (reason.startsWith("world_cup_rank_")) return false;
                throw new IllegalStateException("회원 정보가 없습니다.");
            }
            if (progress != null) {
                boolean likes = DailyMissionRepository.likedIds(progress).size() >= 5;
                boolean review = Boolean.TRUE.equals(progress.getBoolean("reviewDone"));
                if (("daily_likes".equals(reason) && !likes)
                        || ("daily_review".equals(reason) && !review)
                        || ("daily_all".equals(reason) && !(likes && review)))
                    throw new IllegalStateException("미션 조건을 아직 달성하지 못했습니다.");
            }
            Map<String, Object> entry = new HashMap<>();
            entry.put("amount", amount);
            entry.put("reason", reason);
            entry.put("relatedId", relatedId);
            entry.put("sourceId", sourceId);
            entry.put("eventId", eventId);
            if (dayNumber != null) entry.put("dayNumber", dayNumber);
            entry.put("createdAt", FieldValue.serverTimestamp());
            tx.set(history, entry);
            tx.update(user, "points", FieldValue.increment(amount), "lastPointEventId", eventId);
            return true;
        });
        if (!rankAward) return pointTask;
        return pointTask.continueWithTask(task -> {
            if (!task.isSuccessful()) return Tasks.forException(task.getException());
            DocumentReference notification = user.collection("notifications").document(eventId);
            return DB.runTransaction(tx -> {
                if (!tx.get(notification).exists())
                    tx.set(notification, rankNotification(relatedId, sourceId, rank, amount));
                return null;
            }).continueWith(done -> {
                if (!done.isSuccessful()) Log.w("PointRepository", "순위 알림 저장 실패. 운영자 재진입 시 재시도합니다.", done.getException());
                return task.getResult();
            });
        });
    }

    private static Map<String, Object> rankNotification(String cupId, String postId, int rank, long amount) {
        Map<String, Object> data = new HashMap<>();
        data.put("type", "world_cup_rank");
        data.put("message", "월드컵에서 회원님의 게시글이 " + rank + "위를 차지했습니다! " + amount + " P가 지급되었습니다.");
        data.put("cupId", cupId);
        data.put("postId", postId);
        data.put("rank", rank);
        data.put("isRead", false);
        data.put("createdAt", FieldValue.serverTimestamp());
        return data;
    }
}
