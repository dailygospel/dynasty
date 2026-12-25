package dev.dynasty.mod.stage;

import dev.dynasty.mod.band.Raid;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.mod.vault.VaultDirector;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Moments a conversation asks for that take more than words. */
public final class Cues {
    private Cues() {
    }

    /**
     * @param hero who brought it about
     * @param cue which moment
     * @param who who was spoken to; may be null
     */
    public static void play(Hero hero, String cue, HumanoidNpc who) {
        switch (cue) {
            case "vane_dies", "vesper_dies" -> {
                Topics.tell(hero.player(), new Topics.Scene("dark"));
                if (who != null) {
                    who.setPermanentlyInvulnerable(false);
                    who.setOpen(false);
                    Magic.sound(hero.campaign().level(), who.position(), DynastySounds.HIT_HEAVY, 1);
                    who.kill(hero.campaign().level());
                }
            }
            case "shard_taken", "shard_broken" -> {
                Vec3 at = hero.player().position().add(hero.player().getLookAngle().scale(1.4)).add(0, 1.2, 0);
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.SHARD, cue, hero.player().getId(), at, cue.endsWith("broken") ? 2 : 1));
                Magic.sound(hero.campaign().level(), at, DynastySounds.SHARD, 1.5F);
                VaultDirector.settle(hero.campaign());
            }
            case "oath" -> {
                ServerPlayer p = hero.player();
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.OATH, cue, p.getId(), p.position(), 1));
                Magic.sound(hero.campaign().level(), p.position(), DynastySounds.OATH, 1.2F);
                Topics.tell(p, new Topics.Scene("oath"));
            }
            case "crown", "wedding" -> {
                ServerPlayer p = hero.player();
                boolean crown = cue.equals("crown");
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.OATH, cue, p.getId(), p.position(), crown ? 1.6F : 1));
                Magic.sound(hero.campaign().level(), p.position(), crown ? DynastySounds.CROWN : DynastySounds.WEDDING, 1.3F);
                Topics.tell(p, new Topics.Scene(cue));
            }
            case "rite_ward", "rite_bounty", "rite_blight" -> {
                ServerPlayer p = hero.player();
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.OATH, cue, p.getId(), p.position(), 1));
                Magic.sound(hero.campaign().level(), p.position(), DynastySounds.RITE, 1.2F);
            }
            case "shard_won" -> {
                Vec3 at = hero.player().position().add(hero.player().getLookAngle().scale(1.4)).add(0, 1.2, 0);
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.SHARD, cue, hero.player().getId(), at, 1));
                Magic.sound(hero.campaign().level(), at, DynastySounds.SHARD, 1.5F);
            }
            case "crown_broken" -> {
                Vec3 at = hero.player().position().add(hero.player().getLookAngle().scale(1.4)).add(0, 1.2, 0);
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.SHARD, cue, hero.player().getId(), at, 2));
                Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.TOLL, cue, -1, at.add(0, 5, 0), 3));
                Magic.sound(hero.campaign().level(), at, DynastySounds.SHARD, 1.5F);
                Magic.sound(hero.campaign().level(), at, DynastySounds.TOLL_FAR, 2);
            }
            case "sundering" -> {
                // Everybody hears that it has stopped.
                for (ServerPlayer p : hero.campaign().level().players()) {
                    Magic.show(hero.campaign().level(), new SpellFx(SpellFx.Kind.TOLL, cue, -1, p.position().add(0, 6, 0), 3));
                    Magic.sound(hero.campaign().level(), p.position(), DynastySounds.TOLL_FAR, 2);
                    if (Heroes.of(p) != null && Heroes.of(p).isMade()) {
                        Heroes.of(p).notice("lost", Line.of("dynasty.notice.sundering"), Line.of("dynasty.notice.sundering.text"));
                    }
                }
            }
            case "kindle" -> Scenery.kindle(hero);
            case "raid" -> Raid.begin(hero);
            case "rising" -> Raid.rise(hero);
            case "tome_read" -> VaultDirector.read(hero.campaign());
            default -> {
                if (cue.startsWith("fight/")) {
                    Scenery.fight(hero, cue.substring("fight/".length()));
                    return;
                }
                throw new IllegalArgumentException("Nobody knows the cue '" + cue + "'");
            }
        }
    }
}
