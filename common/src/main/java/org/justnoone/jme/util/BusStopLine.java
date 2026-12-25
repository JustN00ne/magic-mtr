package org.justnoone.jme.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One line on a bus or tram stop sign: its number and the stops still to come, the last one being its destination. Kept
 * free of Minecraft classes so it can be unit tested.
 */
public final class BusStopLine {

    /**
     * A line's number at the start of a route's name: "110", "N12", "M3b", "Line 6" (without the word).
     */
    private static final Pattern NUMBER = Pattern.compile("^(?:(?:line|lijn|bus|tram|linha|linie|ligne|route)\\s+)?([A-Za-z]{0,3}\\d{1,4}[A-Za-z]?)(?=$|[\\s:,.\\-–()/])", Pattern.CASE_INSENSITIVE);

    public final String number;
    public final boolean tram;
    public final List<String> stops;

    public BusStopLine(String number, boolean tram, List<String> stops) {
        this.number = number;
        this.tram = tram;
        this.stops = Collections.unmodifiableList(new ArrayList<>(stops));
    }

    /**
     * Whether a route of this type is on a stop sign: 1 as a tram, 0 as a bus, -1 not at all.
     */
    public static int kind(String routeTypeKey) {
        if (RouteTypeKeys.TRAIN_BUS.equals(routeTypeKey) || RouteTypeKeys.TRAIN_TROLLEYBUS.equals(routeTypeKey)) {
            return 0;
        }
        return RouteTypeKeys.TRAIN_TRAM.equals(routeTypeKey) || RouteTypeKeys.TRAIN_LIGHT_RAIL.equals(routeTypeKey) ? 1 : -1;
    }

    /**
     * The number of a route: the one set in MTR (light rail routes have one), else the one its name starts with, else
     * the name.
     */
    public static String number(String routeNumber, String routeName) {
        if (routeNumber != null && !routeNumber.trim().isEmpty()) {
            return first(routeNumber);
        }
        final String name = first(routeName);
        final Matcher matcher = NUMBER.matcher(name);
        return matcher.find() ? matcher.group(1) : name;
    }

    /**
     * The first language of an MTR name, without the remark after {@code ||}.
     */
    public static String first(String name) {
        final List<String> lines = StationSignText.lines(name);
        return lines.isEmpty() ? "" : lines.get(0);
    }

    /**
     * One entry per number (variants of a line become the one with most stops), in the order of the numbers.
     */
    public static List<BusStopLine> merge(List<BusStopLine> lines) {
        final Map<String, BusStopLine> byNumber = new LinkedHashMap<>();
        for (final BusStopLine line : lines) {
            byNumber.merge((line.tram ? "t" : "b") + line.number, line, (a, b) -> b.stops.size() > a.stops.size() ? b : a);
        }
        final List<BusStopLine> merged = new ArrayList<>(byNumber.values());
        merged.sort((a, b) -> {
            final int compared = Long.compare(digits(a.number), digits(b.number));
            return compared == 0 ? a.number.compareToIgnoreCase(b.number) : compared;
        });
        return merged;
    }

    /**
     * At most {@code count} of the stops: the next ones, and always the destination.
     */
    public static List<String> shown(List<String> stops, int count) {
        if (stops.size() <= count) {
            return stops;
        }
        final List<String> shown = new ArrayList<>(stops.subList(0, count - 1));
        shown.add(stops.get(stops.size() - 1));
        return shown;
    }

    private static long digits(String number) {
        final String digits = number.replaceAll("\\D", "");
        return digits.isEmpty() || digits.length() > 9 ? Long.MAX_VALUE : Long.parseLong(digits);
    }
}
