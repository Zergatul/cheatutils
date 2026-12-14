package com.zergatul.cheatutils.calculators;

/**
 * Implements {@code InteractionConfig.actionIntervalTicks}. At most one action per tick, fractional intervals
 * alternate between shorter and longer gaps, 1.5 means 2 actions per 3 ticks.
 */
public final class ActionInterval {

    // tolerance for accumulated floating point error, 1.5 interval adds 2/3 per tick
    private static final double EPSILON = 1e-9;

    private final double intervalTicks;
    // action is allowed when credit reaches 1, first action is allowed right away
    private double credit = 1;

    /** @param intervalTicks at least 1 */
    public ActionInterval(double intervalTicks) {
        this.intervalTicks = intervalTicks;
    }

    /** Called once per tick, before {@link #end} */
    public boolean begin() {
        return credit >= 1 - EPSILON;
    }

    /**
     * Called once per tick
     * @param used whether action was started in this tick
     */
    public void end(boolean used) {
        if (used) {
            credit = credit - 1 + 1 / intervalTicks;
        } else if (credit >= 1 - EPSILON) {
            // action was allowed but not used, don't accumulate while idle
            credit = 1;
        } else {
            credit += 1 / intervalTicks;
        }
    }
}