package com.gymrats.ui.profile;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import android.util.Log;
import com.google.firebase.firestore.Query;
import java.util.ArrayList;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 트로피: users/{uid}/trophies
// 종료된 월드컵의 최종 순위(finalRanking)에서 내가 1~3위인 대회를 찾아 트로피를 만듦
final class TrophyRepository {

    private static final int MAX_RANK = 3;

    private final FirebaseFirestore db;
    private final String uid;

    TrophyRepository() {
        this(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance().getUid());
    }

    TrophyRepository(FirebaseFirestore db, String uid) {
        this.db = db;
        this.uid = uid;
    }

    private CollectionReference trophiesRef() {
        return db.collection("users").document(uid).collection("trophies");
    }

    // 트로피 문서 ID: "월드컵ID_순위" (같은 대회 트로피가 두 번 생기지 않음)
    static String trophyId(String cupId, int rank) {
        return cupId + "_" + rank;
    }

    // 종료된 월드컵과 내 트로피를 함께 읽고, 받을 자격이 있는데 아직 없는 트로피만 만듦
    Task<Void> syncFromWorldCups() {
        if (uid == null) return Tasks.forResult(null);
        Task<QuerySnapshot> cups = db.collection("worldCups")
                .whereEqualTo("status", "published")
                .whereEqualTo("competitionStatus", "ENDED")
                .get();
        Task<QuerySnapshot> mine = trophiesRef().get();

        return Tasks.whenAllSuccess(cups, mine).continueWithTask(done -> {
            Set<String> have = new HashSet<>();
            for (DocumentSnapshot trophy : mine.getResult()) have.add(trophy.getId());

            WriteBatch batch = db.batch();
            int added = 0;
            for (DocumentSnapshot cup : cups.getResult()) {
                Object raw = cup.get("finalRanking");
                if (!(raw instanceof List)) continue;
                List<?> ranking = (List<?>) raw;

                for (int i = 0; i < Math.min(MAX_RANK, ranking.size()); i++) {
                    if (!(ranking.get(i) instanceof Map)) continue;
                    Map<?, ?> row = (Map<?, ?>) ranking.get(i);
                    int rank = i + 1;
                    // 득표가 0이면 포인트도 안 주므로 트로피도 주지 않음
                    if (!uid.equals(row.get("authorId")) || wins(row) == 0) continue;
                    if (have.contains(trophyId(cup.getId(), rank))) continue;

                    batch.set(trophiesRef().document(trophyId(cup.getId(), rank)), trophyData(cup, row, rank));
                    added++;
                }
            }
            return added == 0 ? Tasks.forResult(null) : batch.commit();
        });
    }

    // 내 트로피 전체 (최근에 받은 순)
    Task<List<DocumentSnapshot>> loadAll() {
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        return trophiesRef().orderBy("wonAt", Query.Direction.DESCENDING).get()
                .continueWith(task -> task.getResult().getDocuments());
    }

    // 받을 트로피를 먼저 만들고 목록을 읽음. 만들기가 실패해도 이미 있는 트로피는 보여 줌
    Task<List<DocumentSnapshot>> syncAndLoad() {
        return syncFromWorldCups().continueWithTask(sync -> {
            if (!sync.isSuccessful()) Log.w("Trophies", "트로피를 만들지 못했습니다", sync.getException());
            return loadAll();
        });
    }

    // 순위별 트로피 개수: counts[1] 금, counts[2] 은, counts[3] 동 (0번 칸은 안 씀)
    static int[] counts(List<DocumentSnapshot> all) {
        int[] counts = new int[MAX_RANK + 1];
        for (DocumentSnapshot trophy : all) {
            Long rank = trophy.getLong("rank");
            if (rank != null && rank >= 1 && rank <= MAX_RANK) counts[rank.intValue()]++;
        }
        return counts;
    }

    // DB구조 v4의 trophies 필드 + rank(숫자 순위), postTitle(우승작 제목)
    private static Map<String, Object> trophyData(DocumentSnapshot cup, Map<?, ?> row, int rank) {
        String cupTitle = cup.getString("title");
        Object postTitle = row.get("title");
        Timestamp endedAt = cup.getTimestamp("endedAt");

        Map<String, Object> data = new HashMap<>();
        data.put("type", "worldcup");
        data.put("title", cupTitle == null || cupTitle.isEmpty() ? "이상형 월드컵" : cupTitle);
        data.put("rankLabel", rank + "위");
        data.put("rank", rank);
        data.put("worldcupId", cup.getId());
        data.put("postId", String.valueOf(row.get("postId")));
        data.put("postTitle", postTitle instanceof String ? postTitle : "");
        data.put("isDisplayed", true);
        data.put("wonAt", endedAt != null ? endedAt : FieldValue.serverTimestamp());
        return data;
    }

    private static long wins(Map<?, ?> row) {
        Object value = row.get("wins");
        return value instanceof Number ? ((Number) value).longValue() : 0;
    }
}