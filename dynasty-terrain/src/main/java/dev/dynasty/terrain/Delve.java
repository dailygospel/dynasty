package dev.dynasty.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * A place under the land: a door on the surface, stairs, and rooms one behind the other until somebody is met who does not
 * want to be disturbed.
 *
 * @param place position among the map's places of interest
 * @param kind what sort of place it is: {@code vault}, {@code barrow}, {@code mine}, {@code lair}, {@code well} or {@code crypt}
 * @param tier how hard it is, 1 to {@link #TIERS}
 * @param x block x of the middle of its door's ground
 * @param z block z of the same
 * @param y ground plane around the door
 * @param rooms rooms in the order in which they are reached; the first is the way in
 * @param arches openings between them
 */
public record Delve(int place, String kind, int tier, int x, int z, int y, List<Room> rooms, List<SitePlan.Piece> arches) {
    /** Highest tier. */
    public static final int TIERS = 4;
    /** Radius of level ground around the door, and the width of the slope around it. */
    static final int PLATEAU = 17;
    static final int FALLOFF = 14;

    /** Defensive copies. */
    public Delve {
        rooms = List.copyOf(rooms);
        arches = List.copyOf(arches);
    }

    /**
     * One room.
     *
     * @param number position in {@link Delve#rooms()}
     * @param sort {@code mouth}, {@code pass}, {@code bend}, {@code stair}, {@code room}, {@code riddle}, {@code hall}, {@code store} or {@code lord}
     * @param piece where it is
     */
    public record Room(int number, String sort, SitePlan.Piece piece) {
        /**
         * @param kind kind of place
         * @return every such place in the room
         */
        public List<Spot> spots(String kind) {
            List<Spot> out = new ArrayList<>();
            for (Anchor a : piece.blueprint().anchors()) {
                if (a.kind().equals(kind)) {
                    out.add(piece.spot(a));
                }
            }
            return out;
        }

        /**
         * @param bx block x
         * @param by block y
         * @param bz block z
         * @return whether a block belongs to the room or its walls
         */
        public boolean holds(int bx, int by, int bz) {
            int low = piece.y() - piece.blueprint().sink();
            return bx >= piece.x() && bx <= piece.maxX() && bz >= piece.z() && bz <= piece.maxZ() && by >= low && by < low + piece.blueprint().height();
        }
    }

    /** @return every template it consists of; openings come last, because they break through walls */
    public List<SitePlan.Piece> pieces() {
        List<SitePlan.Piece> out = new ArrayList<>(rooms.stream().map(Room::piece).toList());
        out.addAll(arches);
        return out;
    }

    /**
     * @param bx block x
     * @param by block y
     * @param bz block z
     * @return the room a block belongs to; null if to none, or if it is above the ground
     */
    public Room at(int bx, int by, int bz) {
        for (Room r : rooms) {
            if (r.holds(bx, by, bz) && (r.number > 0 || by < y - 2)) {
                return r;
            }
        }
        return null;
    }

    /** @return the room at the end */
    public Room last() {
        return rooms.stream().filter(r -> r.sort.equals("lord")).findFirst().orElseThrow();
    }

    /** @return where one stands before the door */
    public Spot step() {
        return rooms.getFirst().spots("step").getFirst();
    }
}
