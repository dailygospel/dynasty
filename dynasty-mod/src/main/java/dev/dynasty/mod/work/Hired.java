package dev.dynasty.mod.work;

import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.rpg.work.Contract;

/** Somebody who is only there because of work that a player took on. */
public interface Hired extends Purpose {
    /** @return the work */
    Contract work();
}
