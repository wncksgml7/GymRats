package com.gymrats.ui.worldcup;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public final class WorldCupRepository {
    public static final String COLLECTION = "worldCups";
    public static Task<Boolean> isOperator() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forResult(false);
        return FirebaseFirestore.getInstance().collection("worldCupOperators").document(uid)
                .get(Source.SERVER).continueWith(task -> task.isSuccessful()
                        && uid.equals(FirebaseAuth.getInstance().getUid())
                        && Boolean.TRUE.equals(task.getResult().getBoolean("enabled")));
    }
    public static boolean canPlay(DocumentSnapshot cup, long now) {
        Timestamp start = cup.getTimestamp("startAt");
        return cup.exists() && "published".equals(cup.getString("status"))
                && start != null && start.toDate().getTime() <= now;
    }
    public static boolean recruiting(DocumentSnapshot cup, long now) {
        Timestamp start = cup.getTimestamp("startAt");
        return "recruiting".equals(cup.getString("status")) && start != null
                && start.toDate().getTime() > now;
    }
    public static boolean ended(DocumentSnapshot cup, long now) {
        return "published".equals(cup.getString("status"))
                && "ENDED".equals(cup.getString("competitionStatus"));
    }
    public static List<WorldCupCandidate> candidates(DocumentSnapshot cup) {
        List<WorldCupCandidate> result = new ArrayList<>();
        Object raw = cup.get("candidates");
        if (!(raw instanceof List)) return result;
        HashSet<String> ids = new HashSet<>();
        for (Object item : (List<?>) raw) {
            if (!(item instanceof Map)) return new ArrayList<>();
            Map<?, ?> map = (Map<?, ?>) item;
            Object id = map.get("postId"), title = map.get("title"), path = map.get("thumbnailPath");
            if (!(id instanceof String) || !(title instanceof String)
                    || ((String) title).trim().isEmpty() || !ids.add((String) id)) return new ArrayList<>();
            Object video = map.get("videoPath");
            result.add(new WorldCupCandidate((String) id, (String) title,
                    path instanceof String ? (String) path : null, video instanceof String ? (String) video : null));
        }
        if (result.size() != 8 && result.size() != 16) result.clear();
        return result;
    }
    /** Re-reads candidates in the transaction and freezes their display data and order. */
    public static Task<Void> save(String id, boolean editingRecruitment, String title,
                                  Date start, Date end, boolean publish, List<String> selected) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null || !WorldCupValidation.valid(title, start.getTime(), end.getTime(),
                System.currentTimeMillis(), publish, selected)) {
            return Tasks.forException(new IllegalArgumentException("제목, 일정과 후보 수를 확인해주세요."));
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference ref = db.collection(COLLECTION).document(id);
        return db.runTransaction(tx -> {
            DocumentSnapshot operator = tx.get(db.collection("worldCupOperators").document(uid));
            if (!Boolean.TRUE.equals(operator.getBoolean("enabled"))) throw new IllegalStateException("운영자 권한이 필요합니다.");
            DocumentSnapshot existing = tx.get(ref);
            if (editingRecruitment ? !"recruiting".equals(existing.getString("status")) : existing.exists()) {
                throw new IllegalStateException("이미 공개되었거나 변경된 월드컵입니다. 목록에서 다시 확인해주세요.");
            }
            List<Map<String, Object>> frozen = new ArrayList<>();
            if (publish) for (String postId : selected) {
                DocumentSnapshot post = tx.get(db.collection("posts").document(postId));
                if (editingRecruitment && (!id.equals(post.getString("worldCupApplicationId"))
                        || !"pending".equals(post.getString("worldCupApplicationStatus")))) {
                    throw new IllegalStateException("이 월드컵에 신청한 후보만 선택할 수 있습니다.");
                }
                String postTitle = post.getString("title");
                if (!"published".equals(post.getString("status")) || postTitle == null || postTitle.trim().isEmpty()) {
                    throw new IllegalStateException("비공개 또는 삭제된 후보가 있습니다. 후보를 다시 선택해주세요.");
                }
                Map<String, Object> candidate = new HashMap<>();
                candidate.put("postId", postId); candidate.put("title", postTitle);
                candidate.put("authorId", post.getString("authorId"));
                candidate.put("thumbnailPath", post.getString("thumbnailPath"));
                candidate.put("videoPath", post.getString("videoPath")); frozen.add(candidate);
            }
            Map<String, Object> data = new HashMap<>();
            data.put("title", title.trim()); data.put("startAt", new Timestamp(start));
            data.put("endAt", new Timestamp(end)); data.put("status", publish ? "published" : "recruiting");
            data.put("candidateIds", publish ? new ArrayList<>(selected) : new ArrayList<>());
            data.put("candidates", frozen);
            data.put("createdBy", existing.exists() ? existing.getString("createdBy") : uid);
            data.put("createdAt", existing.exists() ? existing.getTimestamp("createdAt") : FieldValue.serverTimestamp());
            data.put("updatedAt", FieldValue.serverTimestamp()); data.put("schemaVersion", 1);
            tx.set(ref, data);
            return null;
        });
    }
    /** Only an unpublished recruitment can be removed; published cups keep their history. */
    public static Task<Void> cancelRecruitment(String id) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference ref = db.collection(COLLECTION).document(id);
        return db.runTransaction(tx -> {
            DocumentSnapshot operator = tx.get(db.collection("worldCupOperators").document(uid));
            DocumentSnapshot cup = tx.get(ref);
            if (!Boolean.TRUE.equals(operator.getBoolean("enabled")))
                throw new IllegalStateException("운영자 권한이 필요합니다.");
            if (!"recruiting".equals(cup.getString("status")))
                throw new IllegalStateException("이미 공개되었거나 삭제된 월드컵입니다. 목록을 다시 확인해주세요.");
            tx.delete(ref);
            return null;
        });
    }
    private WorldCupRepository() {}
}
