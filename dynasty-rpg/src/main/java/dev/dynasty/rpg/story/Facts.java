package dev.dynasty.rpg.story;

/** What is the case, as stories ask about it. Everything is a number; something that is merely so counts as 1. */
@FunctionalInterface
public interface Facts {
    /**
     * @param subject what is asked, e.g. {@code flag:bell_heard}, {@code quest:bell}, {@code coin} or {@code presence}
     * @return its value; 0 if it is not so
     */
    double value(String subject);
}
