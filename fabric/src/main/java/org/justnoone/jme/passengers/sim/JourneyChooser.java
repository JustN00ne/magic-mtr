package org.justnoone.jme.passengers.sim;

import org.justnoone.jme.passengers.brain.PassengerProfile;
import org.justnoone.jme.passengers.brain.RouteOption;
import org.justnoone.jme.passengers.brain.UtilityPlanner;
import org.justnoone.jme.passengers.config.CrowdConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;

/**
 * Turns the network planner's ways of making a journey into {@link RouteOption}s, with what the passenger can know
 * about each (time, changes, walking, waiting, crowding, how reliable its lines have been), and lets the passenger's
 * {@link UtilityPlanner utility} choose.
 */
public final class JourneyChooser {

    private JourneyChooser() {
    }

    /**
     * The legs of the journey a passenger chooses, or {@code null} if it cannot get there.
     *
     * @param skipRoute lines it will not take ({@code null}: none)
     */
    public static List<Journey.Leg> choose(NetworkPlanner planner, long seed, long origin, long destStation, int maxLegs, LongPredicate skipRoute) {
        final List<RouteOption<Journey.Leg>> options = options(planner, seed, origin, destStation, maxLegs, skipRoute);
        final PassengerProfile profile = Passengers.profile(seed);
        final RouteOption<Journey.Leg> chosen = UtilityPlanner.choose(profile, options, origin, CrowdConfig.get().mistakeChance);
        return chosen == null ? null : chosen.legs;
    }

    static List<RouteOption<Journey.Leg>> options(NetworkPlanner planner, long seed, long origin, long destStation, int maxLegs, LongPredicate skipRoute) {
        final List<RouteOption<Journey.Leg>> out = new ArrayList<>();
        for (final List<Journey.Leg> legs : planner.candidates(origin, destStation, seed, maxLegs, skipRoute)) {
            final RouteOption<Journey.Leg> option = describe(planner, legs);
            if (option != null) {
                out.add(option);
            }
        }
        return out;
    }

    static RouteOption<Journey.Leg> describe(NetworkPlanner planner, List<Journey.Leg> legs) {
        if (legs == null || legs.isEmpty()) {
            return null;
        }
        final CrowdConfig cfg = CrowdConfig.get();
        double ride = 0;
        double walk = 0;
        double wait = 0;
        double crowding = 0;
        double reliability = 1;
        Journey.Leg previous = null;
        for (final Journey.Leg leg : legs) {
            final int stops = planner.stopsOf(leg);
            if (stops < 0) {
                return null;
            }
            ride += stops * cfg.minutesPerStop;
            if (previous != null && previous.alightPlatform != leg.boardPlatform) {
                walk += cfg.transferWalkMinutes;
            }
            wait += headwayMinutes(leg.boardPlatform) / 2;
            crowding = Math.max(crowding, crowding(leg.boardPlatform));
            reliability *= Passengers.memory().reliability(leg.routeId);
            previous = leg;
        }
        return new RouteOption<>(legs, ride, legs.size() - 1, walk, wait, crowding, reliability, true);
    }

    private static double headwayMinutes(long platformId) {
        final PlatformCrowd pc = platformCrowd(platformId);
        final long ticks = pc != null && pc.lastHeadwayTicks > 0 ? pc.lastHeadwayTicks : 20L * CrowdConfig.get().defaultHeadwaySeconds;
        return ticks / 20.0 / 60.0;
    }

    private static double crowding(long platformId) {
        final PlatformCrowd pc = platformCrowd(platformId);
        if (pc == null) {
            return 0;
        }
        return Math.min(1, pc.waiting().size() / (double) Math.max(1, CrowdConfig.get().platformWaitingMax));
    }

    static PlatformCrowd platformCrowd(long platformId) {
        final StationCrowd station = CrowdManager.get().stationOf(platformId);
        return station == null ? null : station.platform(platformId);
    }
}
