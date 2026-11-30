package com.gymrats.ui.community;

import java.util.ArrayList;
import java.util.List;

/** IDs persisted in posts and the labels shared by publishing and search. */
public final class ExerciseFilters {
    private ExerciseFilters() { }

    public static final String[] BODY_NAMES = {"가슴", "등", "하체", "어깨", "팔", "복근"};
    public static final String[] BODY_IDS = {"chest", "back", "legs", "shoulders", "arms", "abs"};
    public static final String[] EQUIPMENT_NAMES = {
            "바벨", "덤벨", "케이블", "머신", "맨몸", "밴드", "케틀벨", "플랫벤치", "인클라인벤치"};
    public static final String[] EQUIPMENT_IDS = {
            "barbell", "dumbbell", "cable", "machine", "bodyweight", "band", "kettlebell",
            "flat_bench", "incline_bench"};
    public static final String[][] DETAIL_NAMES = {
            {"윗가슴", "중간가슴", "아랫가슴"},
            {"광배근", "등상부", "등중앙", "등하부", "척추기립근"},
            {"대퇴사두근", "햄스트링", "둔근", "종아리", "내전근", "외전근"},
            {"전면 삼각근", "측면 삼각근", "후면 삼각근"},
            {"이두근", "삼두근", "상완근", "전완근"},
            {"상복부", "하복부", "복사근", "복횡근"}
    };
    public static final String[][] DETAIL_IDS = {
            {"upper_chest", "middle_chest", "lower_chest"},
            {"latissimus_dorsi", "upper_back", "middle_back", "lower_back", "erector_spinae"},
            {"quadriceps", "hamstrings", "glutes", "calves", "adductors", "abductors"},
            {"front_deltoid", "side_deltoid", "rear_deltoid"},
            {"biceps", "triceps", "brachialis", "forearms"},
            {"upper_abs", "lower_abs", "obliques", "transverse_abdominis"}
    };

    public static String label(String id) {
        for (int i = 0; i < BODY_IDS.length; i++) if (BODY_IDS[i].equals(id)) return BODY_NAMES[i];
        for (int i = 0; i < EQUIPMENT_IDS.length; i++) if (EQUIPMENT_IDS[i].equals(id)) return EQUIPMENT_NAMES[i];
        for (int i = 0; i < DETAIL_IDS.length; i++)
            for (int j = 0; j < DETAIL_IDS[i].length; j++)
                if (DETAIL_IDS[i][j].equals(id)) return DETAIL_NAMES[i][j];
        return id;
    }

    public static int detailGroup(String id) {
        for (int i = 0; i < DETAIL_IDS.length; i++)
            for (String candidate : DETAIL_IDS[i]) if (candidate.equals(id)) return i;
        return -1;
    }

    public static List<String> allDetailNames() {
        List<String> names = new ArrayList<>();
        for (String[] group : DETAIL_NAMES) java.util.Collections.addAll(names, group);
        return names;
    }
}
