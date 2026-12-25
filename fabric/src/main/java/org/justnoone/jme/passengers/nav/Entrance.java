package org.justnoone.jme.passengers.nav;

import java.util.Collections;
import java.util.List;

/** One way between a station and the street: a door, a ticket gate line, the top of a staircase. */
public final class Entrance {

    /** What makes it an entrance, from the surest sign to the weakest. */
    public enum Kind {
        /** A Station Entrance block: the builder says so. */
        MARKER, SIGN, GATE, DOORWAY, STREET, FARTHEST
    }

    public final Kind kind;
    /** The cell everyone using this entrance passes: the gate, the door. The same as the first cell if there is none. */
    public final NavNode portal;
    /** Where people appear and disappear, nearest to the portal first. */
    public final List<NavNode> cells;
    /** How long the walk to the nearest platform is. */
    public final double cost;

    Entrance(Kind kind, NavNode portal, List<NavNode> cells, double cost) {
        this.kind = kind;
        this.portal = portal;
        this.cells = Collections.unmodifiableList(cells);
        this.cost = cost;
    }
}
