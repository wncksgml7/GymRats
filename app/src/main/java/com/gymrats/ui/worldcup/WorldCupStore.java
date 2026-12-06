package com.gymrats.ui.worldcup;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.gymrats.ui.profile.PointRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Firestore-only tournament state for the school demo. */
public final class WorldCupStore {
    private static final FirebaseFirestore DB = FirebaseFirestore.getInstance();
    private WorldCupStore() { }
    private static String uid() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) throw new IllegalStateException("로그인이 필요합니다.");
        return uid;
    }
    private static DocumentReference cup(String cupId) {
        if (cupId == null || cupId.isEmpty() || cupId.contains("/"))
            throw new IllegalArgumentException("잘못된 월드컵입니다.");
        return DB.collection("worldCups").document(cupId);
    }
    private static Map<String, Object> response(String choices, boolean completed, String winner) {
        Map<String, Object> result = new HashMap<>();
        result.put("choices", choices); result.put("completed", completed);
        result.put("winnerPostId", winner);
        return result;
    }
    private static boolean playable(DocumentSnapshot cup) {
        Timestamp start = cup.getTimestamp("startAt");
        return "published".equals(cup.getString("status")) && start != null
                && start.toDate().getTime() <= System.currentTimeMillis();
    }
    private static String winner(List<?> candidates, String choices) {
        if (candidates == null || (candidates.size() != 8 && candidates.size() != 16)
                || choices.length() != candidates.size() - 1 || !choices.matches("[01]+")) return null;
        List<String> round = new ArrayList<>();
        for (Object item : candidates) {
            if (!(item instanceof Map)) return null;
            round.add(String.valueOf(((Map<?, ?>) item).get("postId")));
        }
        int offset = 0;
        while (round.size() > 1) {
            List<String> next = new ArrayList<>();
            for (int i = 0; i < round.size(); i += 2)
                next.add(round.get(i + choices.charAt(offset++) - '0'));
            round = next;
        }
        return round.get(0);
    }
    public static Task<Map<String, Object>> start(String cupId, String sessionId) {
        String userId = uid();
        DocumentReference cup = cup(cupId), session = cup.collection("playSessions").document(userId);
        return DB.runTransaction(tx -> {
            DocumentSnapshot cupDoc = tx.get(cup), old = tx.get(session);
            if (!cupDoc.exists() || !playable(cupDoc)) throw new IllegalStateException("플레이할 수 없는 월드컵입니다.");
            if (sessionId.equals(old.getString("sessionId")))
                return response(old.getString("choices"), Boolean.TRUE.equals(old.getBoolean("completed")), old.getString("winnerPostId"));
            Map<String, Object> data = new HashMap<>();
            data.put("sessionId", sessionId); data.put("choices", ""); data.put("completed", false);
            data.put("startedAt", FieldValue.serverTimestamp());
            tx.set(session, data);
            return response("", false, null);
        });
    }
    public static Task<Map<String, Object>> choose(String cupId, String sessionId, int step, int side) {
        String userId = uid();
        if (side < 0 || side > 1 || step < 0 || step > 14)
            return Tasks.forException(new IllegalArgumentException("잘못된 선택입니다."));
        DocumentReference cup = cup(cupId), session = cup.collection("playSessions").document(userId);
        DocumentReference vote = cup.collection("officialVotes").document(userId);
        DocumentReference user = DB.collection("users").document(userId);
        String eventId = "cup_" + cupId;
        DocumentReference history = user.collection("pointHistory").document(eventId);
        return DB.runTransaction(tx -> {
            DocumentSnapshot cupDoc = tx.get(cup), sessionDoc = tx.get(session);
            DocumentSnapshot voteDoc = tx.get(vote), userDoc = tx.get(user), historyDoc = tx.get(history);
            if (!cupDoc.exists() || !sessionId.equals(sessionDoc.getString("sessionId")))
                throw new IllegalStateException("대진을 다시 시작해주세요.");
            String previous = sessionDoc.getString("choices");
            if (previous == null) previous = "";
            if (previous.length() == step + 1 && previous.charAt(step) == '0' + side)
                return response(previous, Boolean.TRUE.equals(sessionDoc.getBoolean("completed")), sessionDoc.getString("winnerPostId"));
            if (Boolean.TRUE.equals(sessionDoc.getBoolean("completed")) || previous.length() != step)
                throw new IllegalStateException("대진 상태가 맞지 않습니다.");
            String choices = previous + side;
            Object raw = cupDoc.get("candidates");
            String winnerId = winner(raw instanceof List ? (List<?>) raw : null, choices);
            if (winnerId == null) {
                tx.update(session, "choices", choices);
                return response(choices, false, null);
            }
            if (!userDoc.exists()) throw new IllegalStateException("회원 정보가 없습니다.");
            boolean official = !voteDoc.exists() && playable(cupDoc)
                    && !"ENDED".equals(cupDoc.getString("competitionStatus"));
            if (official) {
                Map<String, Object> counts = cupDoc.get("winnerCounts") instanceof Map
                        ? new HashMap<>((Map<String, Object>) cupDoc.get("winnerCounts")) : new HashMap<>();
                Object count = counts.get(winnerId);
                counts.put(winnerId, (count instanceof Number ? ((Number) count).longValue() : 0L) + 1L);
                Long total = cupDoc.getLong("officialPlayCount");
                tx.update(cup, "winnerCounts", counts, "officialPlayCount", (total == null ? 0L : total) + 1L);
                Map<String, Object> voteData = new HashMap<>();
                voteData.put("uid", userId); voteData.put("winnerPostId", winnerId);
                voteData.put("createdAt", FieldValue.serverTimestamp()); tx.set(vote, voteData);
                if (!historyDoc.exists()) {
                    Map<String, Object> entry = new HashMap<>();
                    entry.put("amount", 10L); entry.put("reason", "world_cup_completion");
                    entry.put("relatedId", cupId); entry.put("sourceId", winnerId);
                    entry.put("eventId", eventId); entry.put("createdAt", FieldValue.serverTimestamp());
                    tx.set(history, entry);
                    tx.update(user, "points", FieldValue.increment(10L), "lastPointEventId", eventId);
                }
            }
            tx.update(session, "choices", choices, "completed", true,
                    "winnerPostId", winnerId, "completedAt", FieldValue.serverTimestamp());
            return response(choices, true, winnerId);
        });
    }
    private static long count(Object value) { return value instanceof Number ? ((Number) value).longValue() : 0L; }
    private static List<Map<String, Object>> ranking(DocumentSnapshot cup) {
        List<Map<String, Object>> result = new ArrayList<>();
        Object raw = cup.get("candidates");
        Map<?, ?> counts = cup.get("winnerCounts") instanceof Map ? (Map<?, ?>) cup.get("winnerCounts") : Collections.emptyMap();
        long total = count(cup.get("officialPlayCount"));
        if (raw instanceof List) for (Object item : (List<?>) raw) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> candidate = (Map<?, ?>) item;
            String postId = String.valueOf(candidate.get("postId"));
            Map<String, Object> row = new HashMap<>();
            row.put("postId", postId); row.put("title", candidate.get("title"));
            row.put("thumbnailPath", candidate.get("thumbnailPath"));
            row.put("authorId", candidate.get("authorId"));
            long wins = count(counts.get(postId)); row.put("wins", wins);
            row.put("rate", total == 0 ? 0.0 : wins * 100.0 / total);
            result.add(row);
        }
        result.sort((a, b) -> {
            int order = Long.compare(count(b.get("wins")), count(a.get("wins")));
            return order != 0 ? order : ((String) a.get("postId")).compareTo((String) b.get("postId"));
        });
        for (int i = 0; i < result.size(); i++) result.get(i).put("rank", i + 1L);
        return result;
    }
    public static Task<Void> finalizeCup(String cupId) {
        String operatorId = uid();
        DocumentReference cup = cup(cupId), operator = DB.collection("worldCupOperators").document(operatorId);
        return DB.runTransaction(tx -> {
            DocumentSnapshot operatorDoc = tx.get(operator), cupDoc = tx.get(cup);
            if (!Boolean.TRUE.equals(operatorDoc.getBoolean("enabled")))
                throw new IllegalStateException("운영자 권한이 없습니다.");
            if (!cupDoc.exists() || !"published".equals(cupDoc.getString("status")))
                throw new IllegalStateException("월드컵이 없습니다.");
            if ("ENDED".equals(cupDoc.getString("competitionStatus"))) {
                Object frozen = cupDoc.get("finalRanking");
                return frozen instanceof List ? (List<Map<String, Object>>) frozen : new ArrayList<Map<String, Object>>();
            }
            List<Map<String, Object>> frozen = ranking(cupDoc);
            // Older cups did not snapshot the owner. Resolve it once before freezing.
            for (int i = 0; i < Math.min(3, frozen.size()); i++) {
                Map<String, Object> row = frozen.get(i);
                if (count(row.get("wins")) == 0 || row.get("authorId") instanceof String) continue;
                DocumentSnapshot post = tx.get(DB.collection("posts").document((String) row.get("postId")));
                if (post.exists()) row.put("authorId", post.getString("authorId"));
            }
            Map<String, Object> update = new HashMap<>();
            update.put("competitionStatus", "ENDED"); update.put("finalRanking", frozen);
            update.put("finalPlayCount", count(cupDoc.get("officialPlayCount")));
            update.put("endedAt", FieldValue.serverTimestamp()); update.put("endedBy", operatorId);
            tx.update(cup, update);
            return frozen;
        }).continueWithTask(task -> {
            if (!task.isSuccessful()) return Tasks.forException(task.getException());
            List<Map<String, Object>> frozen = task.getResult();
            List<Task<?>> rewards = new ArrayList<>();
            for (int i = 0; i < Math.min(3, frozen.size()); i++) {
                Map<String, Object> row = frozen.get(i);
                if (count(row.get("wins")) == 0) continue;
                String owner = row.get("authorId") instanceof String ? (String) row.get("authorId") : null;
                if (owner != null && !owner.isEmpty()) {
                    int rank = i + 1;
                    rewards.add(PointRepository.award(owner, "cup_rank_" + cupId + "_" + rank,
                            new long[]{300, 200, 100}[i], "world_cup_rank_" + rank, cupId, (String) row.get("postId")));
                }
            }
            return Tasks.whenAll(rewards);
        });
    }
}
