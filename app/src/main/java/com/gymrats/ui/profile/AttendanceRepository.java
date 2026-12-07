package com.gymrats.ui.profile;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;

// 출석 기록: 홈에서 출석하기를 누르면 생기는 pointHistory/login_{날짜번호} 문서를 읽음
final class AttendanceRepository {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final String PREFIX = "login_";

    private final FirebaseFirestore db;
    private final String uid;

    AttendanceRepository() {
        this(FirebaseFirestore.getInstance(), FirebaseAuth.getInstance().getUid());
    }

    AttendanceRepository(FirebaseFirestore db, String uid) {
        this.db = db;
        this.uid = uid;
    }

    // 오늘 날짜 번호 (출석 기록과 같은 한국 시간 기준)
    static long today() {
        return LocalDate.now(KST).toEpochDay();
    }

    // firstDay~lastDay 사이에 출석한 날짜 번호 목록
    // 문서 이름(login_숫자) 범위로 찾기 때문에 따로 색인을 만들 필요 없음
    Task<Set<Long>> attendedDays(long firstDay, long lastDay) {
        if (uid == null) return Tasks.forException(new IllegalStateException("로그인이 필요합니다."));
        return db.collection("users").document(uid).collection("pointHistory")
                .orderBy(FieldPath.documentId())
                .startAt(PREFIX + firstDay)
                .endAt(PREFIX + lastDay)
                .get()
                .continueWith(task -> {
                    Set<Long> days = new HashSet<>();
                    for (DocumentSnapshot doc : task.getResult()) {
                        try {
                            days.add(Long.parseLong(doc.getId().substring(PREFIX.length())));
                        } catch (NumberFormatException ignored) { }
                    }
                    return days;
                });
    }

    // 연속 출석: 오늘 출석했으면 오늘부터, 아직 안 했으면 어제부터 거꾸로 셈
    static int streak(Set<Long> days, long today) {
        long day = days.contains(today) ? today : today - 1;
        int count = 0;
        while (days.contains(day)) {
            count++;
            day--;
        }
        return count;
    }
}