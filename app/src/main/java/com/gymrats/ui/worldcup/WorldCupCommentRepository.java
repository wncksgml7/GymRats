package com.gymrats.ui.worldcup;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class WorldCupCommentRepository {
    static CollectionReference comments(String cupId) {
        return FirebaseFirestore.getInstance().collection(WorldCupRepository.COLLECTION).document(cupId).collection("comments");
    }
    static Task<Void> add(String cupId, String requestId, String winnerId, String content) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        if (content.trim().isEmpty() || content.length() > 1000)
            return Tasks.forException(new IllegalArgumentException("댓글은 1~1,000자로 입력해주세요."));
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference reference = comments(cupId).document(requestId);
        return db.runTransaction(tx -> {
            DocumentSnapshot cup = tx.get(db.collection(WorldCupRepository.COLLECTION).document(cupId));
            if (!WorldCupRepository.canPlay(cup, System.currentTimeMillis())) throw new IllegalStateException("공개된 월드컵에만 댓글을 남길 수 있습니다.");
            List<WorldCupCandidate> candidates = WorldCupRepository.candidates(cup);
            int winnerIndex = -1;
            for (int i = 0; i < candidates.size(); i++) if (candidates.get(i).postId.equals(winnerId)) winnerIndex = i;
            if (winnerIndex < 0) throw new IllegalStateException("우승 후보를 확인할 수 없습니다. 월드컵을 다시 플레이해주세요.");
            DocumentSnapshot previous = tx.get(reference);
            if (previous.exists()) {
                if (uid.equals(previous.getString("authorId")) && winnerId.equals(previous.getString("winnerPostId"))
                        && content.trim().equals(previous.getString("content"))) return null;
                throw new IllegalStateException("이미 처리된 댓글입니다. 목록을 확인해주세요.");
            }
            Map<String, Object> data = new HashMap<>();
            data.put("authorId", uid); data.put("content", content.trim());
            data.put("winnerIndex", winnerIndex); data.put("winnerPostId", winnerId);
            data.put("winnerTitle", candidates.get(winnerIndex).title); data.put("createdAt", FieldValue.serverTimestamp());
            tx.set(reference, data); return null;
        });
    }
    static Task<Void> edit(DocumentReference reference, String content) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        String body = content.trim();
        if (body.isEmpty() || body.length() > 1000)
            return Tasks.forException(new IllegalArgumentException("댓글은 1~1,000자로 입력해주세요."));
        return FirebaseFirestore.getInstance().runTransaction(tx -> {
            DocumentSnapshot current = tx.get(reference);
            if (!current.exists() || !uid.equals(current.getString("authorId")))
                throw new IllegalStateException("본인 댓글만 수정할 수 있습니다.");
            tx.update(reference, "content", body, "updatedAt", FieldValue.serverTimestamp());
            return null;
        });
    }
    static Task<Void> delete(DocumentReference reference) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        return FirebaseFirestore.getInstance().runTransaction(tx -> {
            DocumentSnapshot current = tx.get(reference);
            if (!current.exists() || !uid.equals(current.getString("authorId")))
                throw new IllegalStateException("본인 댓글만 삭제할 수 있습니다.");
            tx.delete(reference);
            return null;
        });
    }
    static String error(Exception error) {
        if (error instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) error).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED)
            return "댓글 접근 권한이 없습니다. Firebase에 월드컵 댓글 규칙이 적용되어 있는지 확인해주세요.";
        return "댓글 요청에 실패했습니다. " + (error.getMessage() == null ? "연결 상태를 확인하고 다시 시도해주세요." : error.getMessage());
    }
    private WorldCupCommentRepository() {}
}
