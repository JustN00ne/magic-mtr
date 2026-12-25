package org.justnoone.jme.passengers.brain;

import org.justnoone.jme.passengers.util.Hash;

import java.util.List;

/**
 * Utility-based route choice: each passenger scores every way of making its journey and takes the best one.
 * <p>
 * U(a) = 100 - wT*T - wX*X - wW*W - wC*C + wR*R - wQ*Q, where each term is scaled so that a "normal" amount of it costs
 * about the same number of points (so that no single term drowns the others):
 * <ul>
 * <li>T: journey time beyond the fastest option's, 40 points for twice as long;</li>
 * <li>X: transfers, 12 points each;</li>
 * <li>W: walking between platforms, 6 points per 3 minutes;</li>
 * <li>C: crowding, 15 points for a full platform;</li>
 * <li>R: reliability, minus 20 points for a line that is never on time;</li>
 * <li>Q: waiting, 8 points per 5 minutes.</li>
 * </ul>
 * The weights w come from the passenger's {@link PassengerProfile}. A line that is not running now is never chosen.
 * <p>
 * Passengers sometimes make a mistake: they take an option that is not the best, but never one far worse than it
 * ({@link #MISTAKE_RANGE} points). And they don't change plans for nothing: a new plan must beat the one they have by
 * {@link #SWITCH_MARGIN} points.
 */
public final class UtilityPlanner {

    public static final double MISTAKE_RANGE = 15;
    public static final double SWITCH_MARGIN = 6;

    private UtilityPlanner() {
    }

    public static double utility(PassengerProfile p, RouteOption<?> option, double fastestMinutes) {
        if (!option.running) {
            return Double.NEGATIVE_INFINITY;
        }
        final double fastest = Math.max(1, fastestMinutes);
        final double timeRatio = Math.max(0, option.totalMinutes() / fastest - 1);
        return 100
                - p.wTime * 40 * timeRatio
                - p.wTransfers * 12 * option.transfers
                - p.wWalking * 6 * option.walkMinutes / 3
                - p.wCrowding * 15 * option.crowding
                - p.wReliability * 20 * (1 - option.reliability)
                - p.wWaiting * 8 * option.waitMinutes / 5;
    }

    /**
     * The option the passenger takes, or {@code null} if none can be taken.
     *
     * @param decisionKey what makes this decision different from the passenger's others (for example the platform it
     *                    stands on), so that a mistake is not repeated every time
     * @param mistakeChance 0 to 1
     */
    public static <L> RouteOption<L> choose(PassengerProfile p, List<RouteOption<L>> options, long decisionKey, double mistakeChance) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        double fastest = Double.POSITIVE_INFINITY;
        for (final RouteOption<L> option : options) {
            if (option.running) {
                fastest = Math.min(fastest, option.totalMinutes());
            }
        }
        if (Double.isInfinite(fastest)) {
            return null;
        }

        RouteOption<L> best = null;
        RouteOption<L> second = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        double secondScore = Double.NEGATIVE_INFINITY;
        for (final RouteOption<L> option : options) {
            final double score = utility(p, option, fastest);
            if (score > bestScore) {
                second = best;
                secondScore = bestScore;
                best = option;
                bestScore = score;
            } else if (score > secondScore) {
                second = option;
                secondScore = score;
            }
        }
        if (second != null && bestScore - secondScore <= MISTAKE_RANGE && Hash.unit(p.seed, decisionKey, 91_300L) < mistakeChance) {
            return second;
        }
        return best;
    }

    /**
     * Whether a passenger on {@code current} should change to {@code candidate}: always if its plan no longer runs,
     * otherwise only if the candidate is clearly better.
     */
    public static boolean shouldSwitch(PassengerProfile p, RouteOption<?> current, RouteOption<?> candidate) {
        if (candidate == null || !candidate.running) {
            return false;
        }
        if (current == null || !current.running) {
            return true;
        }
        final double fastest = Math.min(current.totalMinutes(), candidate.totalMinutes());
        return utility(p, candidate, fastest) > utility(p, current, fastest) + SWITCH_MARGIN;
    }
}
