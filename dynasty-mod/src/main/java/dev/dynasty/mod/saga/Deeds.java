package dev.dynasty.mod.saga;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.LeaveGoal;
import dev.dynasty.mod.stage.Cues;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.story.Deed;
import dev.dynasty.strategy.sim.StrategicCommand;
import dev.dynasty.terrain.SitePlan;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.clock.WorldClocks;

/** Does what stories and conversations say should happen. */
final class Deeds {
    private static final int DAY = 24000;
    private static final int HOUR = 1000;
    /** Tick of the day at which people are in bed, see {@link Campaign#isNight}. */
    private static final long NIGHTFALL = 14600;

    private Deeds() {
    }

    /**
     * @param hero whom it concerns
     * @param d what
     * @param talk conversation it happens in; null outside one
     */
    static void perform(Hero hero, Deed d, Talk talk) {
        Campaign c = hero.campaign();
        var rules = Campaign.rules();
        switch (d.verb()) {
            case "set" -> hero.saga().flags().add(d.args().get(0));
            case "clear" -> hero.saga().flags().remove(d.args().get(0));
            case "start" -> hero.follow(hero.saga().quests().start(rules.quests().get(d.args().get(0))));
            case "event" -> hero.hear(d.args().get(0));
            case "stage" -> hero.follow(hero.saga().quests().jump(rules.quests().get(d.args().get(0)), d.args().get(1)));
            case "finish" -> hero.follow(hero.saga().quests().finish(rules.quests().get(d.args().get(0)), true));
            case "fail" -> hero.follow(hero.saga().quests().finish(rules.quests().get(d.args().get(0)), false));
            case "give" -> {
                String item = d.args().get(0) + "*" + d.args().get(1);
                hero.give(item);
                hero.notice("done", Line.of("dynasty.notice.given", "@" + Hero.stack(item).getItem().getDescriptionId()), Line.NONE);
            }
            case "award" -> Forge.award(hero, d.args().get(0));
            case "take" -> hero.count(d.args().get(0), d.number(1));
            case "coin" -> {
                hero.coin(d.number(0));
                SitePlan here = hero.here();
                if (d.number(0) < 0 && here != null) {
                    c.sim().apply(new StrategicCommand.Spend(here.info().site().id(), -d.number(0)));
                }
            }
            case "renown" -> hero.renown(d.number(0));
            case "honour" -> {
                hero.saga().standing().honour(d.number(0));
                hero.notice(d.number(0) > 0 ? "honour" : "honour_lost", Line.of(d.number(0) > 0 ? "dynasty.notice.honour.up" : "dynasty.notice.honour.down", Math.abs(d.number(0))),
                        Line.of("dynasty.notice.honour.text"));
            }
            case "influence" -> hero.saga().standing().influence(d.number(0));
            case "mood" -> hero.seen(CompanionProfile.Leaning.valueOf(d.args().get(0).toUpperCase(Locale.ROOT)));
            case "approve" -> hero.approve(d.args().get(0), d.number(1));
            case "tithe" -> Court.tithe(hero);
            case "tax" -> Court.tax(hero, d.args().get(0));
            case "fief" -> Court.fief(hero);
            case "seat" -> Court.seat(hero, d.args().get(0));
            case "holding" -> later(talk, () -> Ledger.open(hero, null));
            case "recall" -> later(talk, () -> Ledger.recall(hero, d.args().get(0)));
            case "discharge" -> Court.discharge(hero);
            case "crown" -> Throne.crown(hero);
            case "relation", "gift", "errand", "enlist", "swear", "woo", "wed" -> {
                if (talk != null && talk.lord() != null) {
                    court(hero, d, talk);
                }
            }
            case "muster" -> {
                if (talk != null && talk.lord() != null) {
                    Warpath.muster(hero, talk.lord());
                }
            }
            case "horn" -> {
                if (talk != null && talk.lord() != null) {
                    Warpath.horn(hero, talk.lord());
                }
            }
            case "speech" -> {
                if (talk != null && talk.lord() != null) {
                    Warpath.speech(hero, talk.lord(), d.number(0) > 0);
                }
            }
            case "command" -> Warpath.command(hero, d.args().get(0));
            case "teach" -> teach(hero, d.args().get(0));
            case "join" -> join(hero, d.args().get(0), talk);
            case "leave" -> part(hero, d.args().get(0));
            case "practise" -> hero.practise(Skill.valueOf(d.args().get(0).toUpperCase(Locale.ROOT)), d.number(1));
            case "heal" -> {
                hero.player().setHealth(hero.player().getMaxHealth());
                Magic.show(c.level(), new SpellFx(SpellFx.Kind.HEAL, "mend", hero.player().getId(), hero.player().position(), 1));
                Magic.sound(c.level(), hero.player().position(), dev.dynasty.mod.combat.DynastySounds.cast("mend"), 0.8F);
            }
            case "collect" -> Counters.collect(hero, talk == null || talk.lord() == null ? null : Court.house(hero, talk.lord()));
            case "trade" -> later(talk, () -> Counters.market(hero));
            case "shop" -> later(talk, () -> Counters.shop(hero, d.args().get(0)));
            case "forge" -> later(talk, () -> Counters.forge(hero));
            case "favour" -> Court.favour(hero, d.args().get(0), d.number(1));
            case "enrol" -> later(talk, () -> Counters.enrol(hero, d.args().get(0)));
            case "crownforge" -> later(talk, () -> Counters.crownforge(hero));
            case "enchant" -> later(talk, () -> Counters.enchant(hero));
            case "hire" -> later(talk, () -> Counters.hire(hero));
            case "board" -> later(talk, () -> Counters.board(hero));
            case "room" -> Beds.rent(hero);
            case "rest" -> later(talk, () -> {
                Beds.leave(hero);
                rest(hero);
            });
            case "fight" -> later(talk, () -> {
                if (talk != null && talk.who() != null) {
                    talk.who().purpose().provoked(talk.who(), hero.player());
                    talk.who().setTarget(hero.player());
                }
            });
            case "vanish" -> later(talk, () -> {
                if (talk != null) {
                    talk.gone().run();
                }
            });
            case "fulfil", "forfeit", "free" -> {
                if (talk != null && talk.about() != null) {
                    switch (d.verb()) {
                        case "fulfil" -> Counters.fulfil(hero, talk.about());
                        case "forfeit" -> Counters.abandon(hero, talk.about().id());
                        default -> later(talk, () -> Counters.free(hero, talk.about()));
                    }
                }
            }
            case "dusk" -> later(talk, () -> dusk(hero));
            case "aside" -> later(talk, () -> {
                if (talk != null && talk.who() != null) {
                    Talks.aside(hero.player(), talk.who());
                }
            });
            case "fine", "jail", "resist", "pardon", "serve", "breakout", "pawn" -> Law.perform(hero, d.verb());
            case "cue" -> {
                if (List.of("oath", "crown", "wedding").contains(d.args().get(0))) {
                    // The conversation falls silent for these, and the company cheers once it is over.
                    Cues.play(hero, d.args().get(0), talk == null ? null : talk.who());
                    later(talk, () -> hero.company().hail());
                } else {
                    later(talk, () -> Cues.play(hero, d.args().get(0), talk == null ? null : talk.who()));
                }
            }
            default -> throw new IllegalArgumentException("Nobody knows how to '" + d.verb() + "'");
        }
    }

    /** Between the player and the lord they speak to. */
    private static void court(Hero hero, Deed d, Talk talk) {
        switch (d.verb()) {
            case "relation" -> Court.relation(hero, talk.lord(), d.number(0));
            case "gift" -> Court.gift(hero, talk.lord(), d.number(0));
            case "errand" -> Court.accept(hero, talk.lord());
            case "enlist" -> Court.enlist(hero, talk.lord());
            case "woo" -> Throne.woo(hero, talk.lord());
            case "wed" -> Throne.wed(hero, talk.lord());
            default -> Court.swear(hero, talk.lord());
        }
    }

    private static void later(Talk talk, Runnable deed) {
        if (talk == null) {
            deed.run();
        } else {
            talk.afterwards(deed);
        }
    }

    static void leave(Hero hero, HumanoidNpc who) {
        who.give(Purpose.NONE, new LeaveGoal(who, hero.player()));
    }

    static void teach(Hero hero, String spell) {
        Sheet sheet = hero.sheet();
        if (sheet.learn(spell)) {
            var s = Campaign.rules().spells().get(spell);
            hero.notice("spell", Line.of("dynasty.notice.spell", "@dynasty.spell." + spell), Line.fill("dynasty.spell." + spell + ".text", s.text(), Map.of()));
        }
    }

    private static void join(Hero hero, String id, Talk talk) {
        CompanionProfile p = Campaign.rules().companions().get(id);
        hero.saga().company().join(id, p.name(), 0);
        hero.notice("company", Line.of("dynasty.notice.joined", p.name()), Line.of("dynasty.notice.joined.text"));
        HumanoidNpc body = talk == null ? null : talk.who();
        later(talk, () -> {
            if (body != null) {
                hero.company().adopt(body);
            }
        });
    }

    private static void part(Hero hero, String id) {
        hero.saga().company().people().stream().filter(f -> f.kind().equals(id)).findFirst().ifPresent(f -> {
            hero.saga().company().leave(f.id());
            hero.notice("company", Line.of("dynasty.notice.left", f.name()), Line.NONE);
        });
    }

    /** Sleeps until six, wounds closed and mana full. */
    static void rest(Hero hero) {
        sleep(hero, 1);
        Topics.tell(hero.player(), new Topics.Scene("rest"));
        hero.presence().autosave(true);
    }

    /** Dozes in a corner until the honest go to bed. */
    private static void dusk(Hero hero) {
        Campaign c = hero.campaign();
        if (c.isNight()) {
            return;
        }
        long now = c.level().getOverworldClockTime();
        var clock = c.level().registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        c.server().clockManager().setTotalTicks(clock, now + Math.floorMod(NIGHTFALL - now, (long) DAY));
        Topics.tell(hero.player(), new Topics.Scene("dusk"));
    }

    /**
     * Nights go by, in the world as well.
     *
     * @param hero who sleeps through them
     * @param nights how many
     */
    static void sleep(Hero hero, int nights) {
        Campaign c = hero.campaign();
        long now = c.level().getOverworldClockTime();
        long then = (now / DAY + nights) * DAY + 200;
        // The realms read the hour off the sun, but not how often it has gone round: whole days they have to be told of.
        c.sim().advance(DAY / HOUR * ((then / HOUR - now / HOUR) / (DAY / HOUR)));
        var clock = c.level().registryAccess().get(WorldClocks.OVERWORLD).orElseThrow();
        c.server().clockManager().setTotalTicks(clock, then);
        hero.player().setHealth(hero.player().getMaxHealth());
        hero.player().removeAllEffects();
        hero.saga().mana(hero.sheet().maxMana());
        hero.company().rest();
    }
}
