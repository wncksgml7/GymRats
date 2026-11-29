package com.gymrats.ui.worldcup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Preview catalog. Replace with operator-published documents before launch. */
public final class WorldCupCatalog {
    public static final String CURRENT = "real_cup_01";
    public static final String RECRUITING = "preview_next_week";
    public static final List<String> POST_IDS = Arrays.asList(
            "IzF4dHrraTN3VSzviboI", "LfVqnRDllgqEcnA99fEJ",
            "RVcDYtGD55iSkD1YoVSM", "VK0KWqp1dUiuiIpAivws",
            "XOaizMryVm6AzotYIlQq", "jUTB1Bx36a2FfyalOKrO",
            "oWGlKXXNHMRFBRv1xLGr", "xZM5qw2oFUptHWBWdge6");
    public static final String[] ARCHIVE_IDS = {"demo_dumbbell", "demo_bodyweight"};
    public static String key(String id) { return "saved_choices_" + id; }
    public static boolean playable(String id) {
        return CURRENT.equals(id) || Arrays.asList(ARCHIVE_IDS).contains(id);
    }
    public static String title(String id) {
        if ("demo_dumbbell".equals(id)) return "최고의 덤벨 운동은?";
        if ("demo_bodyweight".equals(id)) return "맨몸 운동 최강전";
        return "나의 최애 운동법 월드컵";
    }
    public static List<WorldCupCandidate> demoCandidates(String id) {
        String[] titles = "demo_dumbbell".equals(id)
                ? new String[]{"덤벨 플라이", "덤벨 로우", "고블릿 스쿼트", "레터럴 레이즈", "덤벨 컬", "숄더 프레스", "덤벨 런지", "덤벨 데드리프트"}
                : new String[]{"푸시업", "풀업", "스쿼트", "플랭크", "런지", "딥스", "버피", "마운틴 클라이머"};
        List<WorldCupCandidate> result = new ArrayList<>();
        for (int i = 0; i < titles.length; i++) result.add(new WorldCupCandidate(id + i, titles[i], null));
        return result;
    }
    private WorldCupCatalog() {}
}
