package com.gymrats.ui.profile;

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

    private static Task<Boolean> award(String uid, String eventId, long amount,
                                      String reason, String relatedId, String sourceId, Long dayNumber) {
        if (uid == null || uid.isEmpty() || eventId == null || eventId.contains("/"))
            return Tasks.forException(new IllegalArgumentException("잘못된 포인트 이벤트입니다."));
        DocumentReference user = DB.collection("users").document(uid);
        DocumentReference history = user.collection("pointHistory").document(eventId);
        return DB.runTransaction(tx -> {
            DocumentSnapshot userDoc = tx.get(user);
            DocumentSnapshot old = tx.get(history);
            if (old.exists()) return false;
            if (!userDoc.exists()) {
                if (reason.startsWith("world_cup_rank_")) return false;
                throw new IllegalStateException("회원 정보가 없습니다.");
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
    }
}
