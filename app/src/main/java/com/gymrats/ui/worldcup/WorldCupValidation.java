package com.gymrats.ui.worldcup;

import java.util.HashSet;
import java.util.List;

public final class WorldCupValidation {
    public static boolean valid(String title, long start, long end, long now,
                                boolean publish, List<String> candidates) {
        return error(title, start, end, now, publish, candidates) == null;
    }
    public static String error(String title, long start, long end, long now,
                               boolean publish, List<String> candidates) {
        if (title == null || title.trim().isEmpty()) return "월드컵 제목을 입력해주세요.";
        if (title.length() > 80) return "제목은 80자 이내로 입력해주세요.";
        if (end <= start) return "종료 시각은 시작 시각보다 늦어야 합니다. 종료일을 다음 날 이후로 선택해주세요.";
        if (end <= now) return "이미 지난 종료일입니다. 미래의 종료일을 선택해주세요.";
        if (!publish && start <= now) return "모집을 먼저 열려면 플레이 시작일을 미래로 설정해주세요.";
        if (!publish) return null;
        if (candidates.size() != 8 && candidates.size() != 16)
            return "현재 후보를 " + candidates.size() + "개 선택했습니다. 바로 공개하려면 8개 또는 16개를 선택해주세요.\n\n후보 없이 모집부터 시작하려면 ‘후보를 확정하고 플레이 일정 공개’를 해제해주세요.";
        if (new HashSet<>(candidates).size() != candidates.size()
                || candidates.contains(null) || candidates.contains("")) return "중복되거나 잘못된 후보가 있습니다. 후보를 다시 선택해주세요.";
        return null;
    }
    public static boolean restorable(String choices, int candidateCount) {
        return (candidateCount == 8 || candidateCount == 16) && choices != null
                && choices.matches("[01]{0," + (candidateCount - 2) + "}");
    }
    private WorldCupValidation() {}
}
