package dev.dynasty.rpg.chronicle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What a player has seen, done and put away. Changed on the server only. */
public final class Chronicle {
    /** What is counted. */
    public enum Feat {
        /** Enemies who fell to the player and their company. */
        FOES,
        /** Battles between hosts they fought in. */
        BATTLES,
        /** Those of them that were won. */
        VICTORIES,
        /** Work that was paid for. */
        WORK
    }

    /** So many stashes are remembered; the one that was not opened for the longest time is forgotten first. */
    public static final int MOST = 60;

    private final Set<String> visited = new TreeSet<>();
    private final Map<String, Integer> feats = new TreeMap<>();
    private final List<Stash> stashes = new ArrayList<>();
    private String sought = "";

    /**
     * @param settlement number of a settlement
     * @return the name it is noted under
     */
    public static String settlement(int settlement) {
        return "s" + settlement;
    }

    /**
     * @param place number of a place in the wilds
     * @return the name it is noted under
     */
    public static String wild(int place) {
        return "p" + place;
    }

    /**
     * The player is somewhere.
     *
     * @param place name of the place
     * @return whether they have never been there before
     */
    public boolean visit(String place) {
        return visited.add(place);
    }

    /**
     * @param place name of a place
     * @return whether they have been there
     */
    public boolean knows(String place) {
        return visited.contains(place);
    }

    /** @return how many places they have been to */
    public int visited() {
        return visited.size();
    }

    /** @param what something they did once more */
    public void did(Feat what) {
        feats.merge(what.name(), 1, Integer::sum);
    }

    /**
     * @param what something they may have done
     * @return how often they did
     */
    public int times(Feat what) {
        return feats.getOrDefault(what.name(), 0);
    }

    /** @return what they put away, the latest first */
    public List<Stash> stashes() {
        return Collections.unmodifiableList(stashes);
    }

    /**
     * @param key name of a stash
     * @return the stash
     */
    public Optional<Stash> stash(String key) {
        return stashes.stream().filter(s -> s.key().equals(key)).findFirst();
    }

    /** @param now a stash as it is from now on; if nothing is left in it, it is forgotten */
    public void keep(Stash now) {
        stashes.removeIf(s -> s.key().equals(now.key()));
        if (!now.things().isEmpty()) {
            stashes.addFirst(now);
            if (stashes.size() > MOST) {
                stashes.removeLast();
            }
        }
        tidy();
    }

    /** @param key name of a stash that is no more */
    public void forget(String key) {
        stashes.removeIf(s -> s.key().equals(key));
        tidy();
    }

    private void tidy() {
        if (sought().isEmpty()) {
            sought = "";
        }
    }

    /** @return the stash the compass points to; empty if none */
    public Optional<Stash> sought() {
        return stash(sought);
    }

    /** @param key name of the stash the compass shall point to; that of the present one, or of none, to stop it */
    public void seek(String key) {
        sought = key.equals(sought) || stash(key).isEmpty() ? "" : key;
    }
}
