package com.gymrats.ui.worldcup;

import java.util.Arrays;
import java.util.List;

/** Local preview cup data. */
public final class WorldCupCatalog {
    public static final String CURRENT = "real_cup_01";
    public static final String RECRUITING = "preview_next_week";
    public static final List<String> POST_IDS = Arrays.asList(
            "IzF4dHrraTN3VSzviboI", "LfVqnRDllgqEcnA99fEJ",
            "RVcDYtGD55iSkD1YoVSM", "VK0KWqp1dUiuiIpAivws",
            "XOaizMryVm6AzotYIlQq", "jUTB1Bx36a2FfyalOKrO",
            "oWGlKXXNHMRFBRv1xLGr", "xZM5qw2oFUptHWBWdge6");

    public static String key(String id) { return "saved_choices_" + id; }
    public static String title(String id) { return "나의 최애 운동법 월드컵"; }
    private WorldCupCatalog() { }
}
