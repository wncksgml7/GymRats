package com.gymrats.ui.community;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.HashMap;
import java.util.Map;

final class PostReports {
    private static final FirebaseFirestore DB = FirebaseFirestore.getInstance();
    private PostReports() { }

    static Task<Void> submit(String postId, String reason, String detail) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        if (reason == null || reason.trim().isEmpty() || detail == null || detail.trim().isEmpty()
                || detail.trim().length() > 1000)
            return Tasks.forException(new IllegalArgumentException("신고 사유를 확인해주세요."));
        DocumentReference post = DB.collection("posts").document(postId);
        DocumentReference report = post.collection("reports").document(uid);
        return DB.runTransaction(tx -> {
            DocumentSnapshot postData = tx.get(post);
            DocumentSnapshot previous = tx.get(report);
            if (!postData.exists() || !"published".equals(postData.getString("status")))
                throw new IllegalStateException("신고할 수 없는 게시글입니다.");
            if (uid.equals(postData.getString("authorId")))
                throw new IllegalStateException("내 게시글은 신고할 수 없습니다.");
            if (previous.exists()) throw new IllegalStateException("이미 신고한 게시글입니다.");
            Map<String, Object> data = new HashMap<>();
            data.put("reporterId", uid);
            data.put("reason", reason.trim());
            data.put("detail", detail.trim());
            data.put("createdAt", FieldValue.serverTimestamp());
            tx.set(report, data);
            Map<String, Object> changes = new HashMap<>();
            changes.put("reportCount", FieldValue.increment(1));
            changes.put("reportStatus", "open");
            changes.put("lastReportedAt", FieldValue.serverTimestamp());
            tx.update(post, changes);
            return null;
        });
    }

    static Task<Boolean> isOperator() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forResult(false);
        return DB.collection("worldCupOperators").document(uid).get()
                .continueWith(task -> task.isSuccessful() && task.getResult() != null
                        && Boolean.TRUE.equals(task.getResult().getBoolean("enabled")));
    }

    static Task<Void> decide(String postId, boolean deletePost, String explanation) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        String note = explanation == null ? "" : explanation.trim();
        if (note.isEmpty() || note.length() > 1000)
            return Tasks.forException(new IllegalArgumentException("결정 사유를 1~1000자로 입력해주세요."));
        DocumentReference operator = DB.collection("worldCupOperators").document(uid);
        DocumentReference post = DB.collection("posts").document(postId);
        return post.collection("reports").get().continueWithTask(listTask -> {
            if (!listTask.isSuccessful()) return Tasks.forException(listTask.getException());
            return DB.runTransaction(tx -> {
                DocumentSnapshot operatorData = tx.get(operator);
                DocumentSnapshot postData = tx.get(post);
                if (!Boolean.TRUE.equals(operatorData.getBoolean("enabled")))
                    throw new IllegalStateException("운영자 권한이 없습니다.");
                if (!postData.exists() || !"open".equals(postData.getString("reportStatus")))
                    throw new IllegalStateException("이미 처리된 신고입니다.");
                String authorId = postData.getString("authorId");
                Map<String, Object> changes = new HashMap<>();
                changes.put("reportStatus", "resolved");
                changes.put("reportDecision", deletePost ? "deleted" : "dismissed");
                changes.put("reportDecisionReason", note);
                changes.put("reportDecidedAt", FieldValue.serverTimestamp());
                changes.put("reportDecidedBy", uid);
                if (deletePost) changes.put("status", "deleted");
                tx.update(post, changes);
                String result = deletePost ? "게시글이 신고 검토 후 삭제되었습니다." : "게시글에 대한 신고를 검토하고 유지하기로 결정했습니다.";
                if (authorId != null && !uid.equals(authorId))
                    notification(tx, authorId, postId, result + " 사유: " + note);
                for (DocumentSnapshot report : listTask.getResult().getDocuments()) {
                    String reporter = report.getString("reporterId");
                    if (reporter != null && !reporter.equals(authorId) && !uid.equals(reporter))
                        notification(tx, reporter, postId, result + " 사유: " + note);
                }
                return null;
            });
        });
    }

    private static void notification(com.google.firebase.firestore.Transaction tx,
            String userId, String postId, String message) {
        DocumentReference ref = DB.collection("users").document(userId)
                .collection("notifications").document();
        Map<String, Object> data = new HashMap<>();
        data.put("type", "report"); data.put("message", message);
        data.put("postId", postId); data.put("isRead", false);
        data.put("createdAt", FieldValue.serverTimestamp());
        tx.set(ref, data);
    }
}
