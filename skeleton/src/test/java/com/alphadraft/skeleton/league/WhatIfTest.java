package com.alphadraft.skeleton.league;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class WhatIfTest {

    private static WhatIf.Called call(String ticker, String direction, boolean levered, double returnPct) {
        return new WhatIf.Called(ticker, direction, levered, returnPct);
    }

    @Test
    void comparesTheCallsWithPerfectAndAllLongOnes() {
        WhatIf card = WhatIf.of(List.of(call("AAA", "LONG", true, 5), call("BBB", "SHORT", false, -8),
                call("CCC", "LONG", false, -11)));
        assertEquals(10 + 8 - 11, card.actual(), 1e-9);
        assertEquals(5 + 8 + 11 + 11, card.perfect(), 1e-9);
        assertEquals(10 - 8 - 11, card.allLong(), 1e-9);
        assertEquals(16, card.callSkill(), 1e-9);
        assertEquals(WhatIf.Kind.FLIP, card.bestFix().kind());
        assertEquals("CCC", card.bestFix().ticker());
        assertEquals(22, card.bestFix().gain(), 1e-9);
        assertEquals("calling CCC short", card.bestFix().text());
    }

    @Test
    void movingThe2xCanBeWorthMoreThanAFlip() {
        WhatIf card = WhatIf.of(List.of(call("AAA", "SHORT", true, 2), call("BBB", "LONG", false, 20)));
        assertEquals(WhatIf.Kind.MOVE_2X, card.bestFix().kind());
        assertEquals("BBB", card.bestFix().ticker());
        assertEquals(22, card.bestFix().gain(), 1e-9, "the 2x stops doubling a loss and starts doubling a gain");
    }

    // Flipping the 2x pick counts twice.
    @Test
    void aWrong2xCallIsTheDearestMistake() {
        WhatIf card = WhatIf.of(List.of(call("AAA", "LONG", true, -10), call("BBB", "LONG", false, -12)));
        assertEquals("calling AAA short", card.bestFix().text());
        assertEquals(40, card.bestFix().gain(), 1e-9);
    }

    @Test
    void aPerfectMonthAFlatMonthAndAnEmptyOneHaveNothingToFix() {
        WhatIf perfect = WhatIf.of(List.of(call("AAA", "LONG", false, 5), call("BBB", "SHORT", true, -8)));
        assertEquals(perfect.perfect(), perfect.actual(), 1e-9);
        assertNull(perfect.bestFix());
        assertNull(WhatIf.of(List.of(call("AAA", "SHORT", true, 0))).bestFix());
        assertNull(WhatIf.of(List.of()).bestFix());
        assertEquals(0, WhatIf.of(List.of()).perfect(), 0);
    }

    // A sheet without a 2x (its stock could not be scored): putting one somewhere is a gain by itself.
    @Test
    void aMissing2xIsScoredAsNone() {
        WhatIf card = WhatIf.of(List.of(call("AAA", "LONG", false, 5), call("BBB", "LONG", false, 7)));
        assertEquals(12, card.actual(), 1e-9);
        assertEquals(19, card.perfect(), 1e-9);
        assertEquals("putting the 2x on BBB", card.bestFix().text());
        assertEquals(7, card.bestFix().gain(), 1e-9);
    }
}
