package com.gymrats.ui.profile;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One KST day of mission progress. Activity writes share their original transaction. */
public final class DailyMissionRepository {
    private DailyMissionRepository() { }

    public static long today() { return LocalDate.now(ZoneId.of("Asia/Seoul")).toEpochDay(); }

    public static DocumentReference todayRef(FirebaseFirestore db, String uid, long day) {
        return db.collection("users").document(uid).collection("dailyMissions").document(String.valueOf(day));
    }

    public static List<String> likedIds(DocumentSnapshot doc) {
        List<String> ids = new ArrayList<>();
        if (doc != null && doc.get("likedPostIds") instanceof List)
            for (Object value : (List<?>) doc.get("likedPostIds"))
                if (value instanceof String && !ids.contains(value)) ids.add((String) value);
        return ids;
    }

    public static Map<String, Object> progress(long day, List<String> ids, boolean reviewDone) {
        Map<String, Object> data = new HashMap<>();
        data.put("dayNumber", day);
        data.put("likedPostIds", new ArrayList<>(ids));
        data.put("reviewDone", reviewDone);
        return data;
    }

    public static Task<Boolean> claim(String kind) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return com.google.android.gms.tasks.Tasks.forResult(false);
        if ("attendance".equals(kind)) return PointRepository.dailyLogin();
        long day = today();
        String reason;
        long amount;
        switch (kind) {
            case "likes": reason = "daily_likes"; amount = 10; break;
            case "review": reason = "daily_review"; amount = 10; break;
            case "all": reason = "daily_all"; amount = 20; break;
            default: return com.google.android.gms.tasks.Tasks.forException(
                    new IllegalArgumentException("잘못된 미션입니다."));
        }
        return PointRepository.mission(uid, "mission_" + kind + "_" + day,
                amount, reason, day);
    }
}
