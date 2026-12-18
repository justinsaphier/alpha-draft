package com.alphadraft.skeleton.league;

import java.util.List;

// How a month's calls compare with the best ones possible, from the month's returns. Pure arithmetic
// over Scoring.points, so it always adds up to the points the team was given.
//   perfect    every stock called the right way, with the 2x on the biggest move
//   allLong    the same 2x pick, with every stock long: what no opinion at all would have scored
//   callSkill  actual minus allLong: what the long and short calls added
//   bestFix    the one change worth the most, or null when nothing would have scored better
public record WhatIf(double actual, double perfect, double allLong, double callSkill, Fix bestFix) {

    // A stock's call and its return in percent.
    public record Called(String ticker, String direction, boolean levered, double returnPct) {

        double points(String call, boolean twice) {
            return Scoring.points(returnPct / 100, call, twice);
        }
    }

    public enum Kind { FLIP, MOVE_2X }

    // text reads on from "The best single change was": "calling NEE short".
    public record Fix(Kind kind, String ticker, double gain, String text) {
    }

    // Gains smaller than this are rounding, not advice.
    private static final double NOTHING = 1e-9;

    public static WhatIf of(List<Called> picks) {
        double actual = 0;
        double perfect = 0;
        double allLong = 0;
        double biggest = 0;
        Called levered = null;
        for (Called pick : picks) {
            actual += pick.points(pick.direction(), pick.levered());
            allLong += pick.points(CallService.LONG, pick.levered());
            perfect += Math.abs(pick.returnPct());
            biggest = Math.max(biggest, Math.abs(pick.returnPct()));
            if (pick.levered()) {
                levered = pick;
            }
        }
        return new WhatIf(actual, perfect + biggest, allLong, actual - allLong, bestFix(picks, levered));
    }

    private static Fix bestFix(List<Called> picks, Called levered) {
        // The extra points the 2x brought, which moving it gives up.
        double extra = levered == null ? 0 : levered.points(levered.direction(), false);
        Fix best = null;
        for (Called pick : picks) {
            String other = CallService.SHORT.equals(pick.direction()) ? CallService.LONG : CallService.SHORT;
            double flip = pick.points(other, pick.levered()) - pick.points(pick.direction(), pick.levered());
            if (flip > (best == null ? NOTHING : best.gain())) {
                best = new Fix(Kind.FLIP, pick.ticker(), flip,
                        "calling " + pick.ticker() + (CallService.SHORT.equals(other) ? " short" : " long"));
            }
            double move = pick.levered() ? 0 : pick.points(pick.direction(), false) - extra;
            if (move > (best == null ? NOTHING : best.gain())) {
                best = new Fix(Kind.MOVE_2X, pick.ticker(), move, "putting the 2x on " + pick.ticker());
            }
        }
        return best;
    }
}
