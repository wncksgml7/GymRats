package com.gymrats.ui.worldcup;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class WorldCupValidationTest {
    private List<String> candidates(int count) {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) ids.add("post" + i);
        return ids;
    }
    @Test public void acceptsOnlyEightOrSixteenDistinctPublishedCandidates() {
        for (int size = 0; size <= 17; size++)
            assertEquals(size == 8 || size == 16,
                    WorldCupValidation.valid("운동 월드컵", 90, 200, 100, true, candidates(size)));
        List<String> duplicate = candidates(8); duplicate.set(7, "post0");
        assertFalse(WorldCupValidation.valid("운동 월드컵", 90, 200, 100, true, duplicate));
    }
    @Test public void recruitmentNeedsFutureStartButNoCandidates() {
        assertTrue(WorldCupValidation.valid("모집", 101, 200, 100, false, candidates(0)));
        assertFalse(WorldCupValidation.valid("모집", 100, 200, 100, false, candidates(0)));
    }
    @Test public void rejectsBadTitlesAndSchedules() {
        assertFalse(WorldCupValidation.valid("  ", 90, 200, 100, true, candidates(8)));
        assertFalse(WorldCupValidation.valid("a".repeat(81), 90, 200, 100, true, candidates(8)));
        assertFalse(WorldCupValidation.valid("월드컵", 200, 200, 100, true, candidates(8)));
        assertFalse(WorldCupValidation.valid("월드컵", 90, 100, 100, true, candidates(8)));
    }
    @Test public void restoresSixteenRoundProgressBeyondOldEightRoundLimit() {
        assertTrue(WorldCupValidation.restorable("01010101010101", 16));
        assertFalse(WorldCupValidation.restorable("010101010101010", 16));
        assertTrue(WorldCupValidation.restorable("010101", 8));
        assertFalse(WorldCupValidation.restorable("0101010", 8));
        assertFalse(WorldCupValidation.restorable("01x", 8));
        assertFalse(WorldCupValidation.restorable("", 4));
    }
    @Test public void explainsMissingCandidatesInsteadOfSilentlyRefusingSave() {
        String error = WorldCupValidation.error("월드컵", 90, 200, 100, true, candidates(3));
        assertNotNull(error);
        assertTrue(error.contains("3개"));
        assertTrue(error.contains("해제"));
        assertNull(WorldCupValidation.error("모집", 101, 200, 100, false, candidates(0)));
    }
}
