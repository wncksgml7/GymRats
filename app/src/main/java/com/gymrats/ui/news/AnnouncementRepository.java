package com.gymrats.ui.news;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.HashMap;
import java.util.Map;

public final class AnnouncementRepository {
    public static final String[] CATEGORIES = {"공지", "월드컵 결과", "업데이트"};
    public static CollectionReference collection() {
        return FirebaseFirestore.getInstance().collection("announcements");
    }
    public static Query latest() { return collection().orderBy("createdAt", Query.Direction.DESCENDING); }
    public static Task<Void> publish(String id, String title, String body, String category) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("다시 로그인해주세요."));
        if (title.trim().isEmpty() || title.length() > 100 || body.trim().isEmpty() || body.length() > 5000
                || !java.util.Arrays.asList(CATEGORIES).contains(category))
            return Tasks.forException(new IllegalArgumentException("제목과 내용을 확인해주세요."));
        DocumentReference ref = collection().document(id);
        return FirebaseFirestore.getInstance().runTransaction(tx -> {
            DocumentSnapshot operator = tx.get(FirebaseFirestore.getInstance().collection("worldCupOperators").document(uid));
            if (!Boolean.TRUE.equals(operator.getBoolean("enabled"))) throw new IllegalStateException("운영자만 공지를 등록할 수 있습니다.");
            DocumentSnapshot existing = tx.get(ref);
            if (existing.exists()) {
                if (uid.equals(existing.getString("authorId")) && title.trim().equals(existing.getString("title"))
                        && body.trim().equals(existing.getString("body")) && category.equals(existing.getString("category"))) return null;
                throw new IllegalStateException("이미 등록된 공지입니다. 목록에서 확인해주세요.");
            }
            Map<String, Object> data = new HashMap<>();
            data.put("title", title.trim()); data.put("body", body.trim()); data.put("category", category);
            data.put("authorId", uid); data.put("createdAt", FieldValue.serverTimestamp());
            tx.set(ref, data); return null;
        });
    }
    public static String error(Exception error) {
        if (error instanceof FirebaseFirestoreException) {
            FirebaseFirestoreException.Code code = ((FirebaseFirestoreException) error).getCode();
            if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                return "공지 접근 권한이 없습니다. Firebase의 announcements 규칙과 운영자 설정을 확인해주세요.";
            if (code == FirebaseFirestoreException.Code.UNAVAILABLE)
                return "서버에 연결하지 못했습니다. 네트워크 연결 후 다시 시도해주세요.";
        }
        return "요청에 실패했습니다. " + (error.getMessage() == null ? "다시 시도해주세요." : error.getMessage());
    }
    private AnnouncementRepository() {}
}
