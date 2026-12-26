package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.holding.Siting;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.prefs.Stopwatch;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Tales;
import dev.dynasty.mod.client.screen.Book;
import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Keepsake;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Follower;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/** Compass, story, company, mana, great enemies and whoever stands before the player. */
public final class Overlay {
    /** Whose health is shown across the screen rather than above their head. */
    public static final Set<String> GREAT = Set.of("warden", "prelate", "vane", "rook", "hamo", "exarch", "barrow_king", "blighted_foreman", "troll_mother", "listener", "abbot", "caldren", "vesper", "sallow");

    private static final int TAPE = 200;
    private static final float DEGREES = 130;
    private static final int LEFT = 8;
    private static final int GREAT_WIDTH = 240;

    /** Where the story, the company and the groups of a battle ended in the last frame. */
    private static int columnFoot;
    private static int taleFoot;
    private static float mana = 1;
    private static HumanoidNpc boss;
    private static float bossShown;
    private static float bossHealth;
    private static float bossGhost;
    private static float prompt;
    private static Component promptName = Component.empty();
    private static Component promptTitle = Component.empty();
    private static String promptIcon = "talk";
    private static boolean promptOpen;
    private static boolean promptFresh;
    private static int promptInk = Skin.DIM;
    private static int promptVerb = Skin.GOLD;

    private Overlay() {
    }

    /** Registers what is drawn, and takes away what DYNASTY has no use for. */
    public static void register() {
        Keys.register();
        Homespun.register();
        // Neither experience orbs nor levels exist here; mana takes their place above the hotbar.
        HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, old -> g -> mana(g));
        HudElementRegistry.removeElement(VanillaHudElements.EXPERIENCE_LEVEL);
        HudElementRegistry.removeElement(VanillaHudElements.ARMOR_BAR);
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, DynastyMod.id("overlay"), g -> draw(g));
        // Nothing to aim at while somebody is speaking.
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, old -> g -> {
            if (!(Minecraft.getInstance().gui.screen() instanceof TalkScreen)) {
                old.extractRenderState(g);
            }
        });
        HudElementRegistry.addLast(DynastyMod.id("curtain"), g -> Curtain.draw(g, elapsed()));
    }

    private static float elapsed() {
        return Minecraft.getInstance().isPaused() ? 0 : Math.min(3, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks());
    }

    private static void draw(GuiGraphicsExtractor g) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer me = client.player;
        if (me == null || Known.sheet().isEmpty() || Curtain.isShut()) {
            return;
        }
        float ticks = elapsed();
        boolean talking = client.gui.screen() instanceof TalkScreen;
        if (!talking) {
            // The groups of a battle stand where the tape is while the wheel is open.
            if (Orders.shown() < 0.95F) {
                compass(g, me, 1 - Orders.shown());
            }
            if (!BattleHud.isOn()) {
                Clock.draw(g, 1 - Math.max(Orders.shown(), Wheel.shown()));
            }
            // On a battlefield stories can wait.
            // They make way for whatever is written large across the screen, if there is no room for both.
            int edge = LEFT + 13 + taleWide(g);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(-edge * Notices.aside(g, edge), 0);
            int y = company(g, BattleHud.isOn() ? 10 : tale(g, me));
            pose.popMatrix();
            columnFoot = BattleHud.draw(g, y, ticks);
            Coach.draw(g, columnFoot, ticks);
            great(g, me, ticks);
            if (!Siting.isOn()) {
                before(g, client, ticks);
            }
            Wheel.draw(g, ticks);
            Orders.draw(g, ticks);
            BattleHud.aftermath(g, ticks);
            Siting.draw(g);
        }
        if (Stopwatch.isRunning()) {
            Skin.right(g, Lettering.SMALL.key("dynasty.pace.running", Stopwatch.left()), g.guiWidth() - 6, g.guiHeight() - 12, Skin.DIM, true);
        }
        Notices.draw(g, ticks);
        if (!talking) {
            Hints.draw(g, ticks);
        }
    }

    /**
     * What floats above people's heads must not run through words.
     *
     * @return whether something is written there, or a wheel is open
     */
    public static boolean isTaken(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        if (Wheel.shown() > 0 || Orders.shown() > 0) {
            return true;
        }
        int off = Math.max(0, Math.max(x0 - g.guiWidth() / 2, g.guiWidth() / 2 - x1));
        boolean above = BattleHud.isOn() ? y0 < BattleHud.UNDER && x1 > BattleHud.beside(g) && x0 < g.guiWidth() - BattleHud.beside(g) : y0 < 32 && off < TAPE / 2 + 9;
        boolean beside = x0 < LEFT + 13 + taleWide(g) && y0 < columnFoot;
        boolean great = isGreatShown() && off < GREAT_WIDTH / 2 + 2 && y1 > g.guiHeight() - 94 && y0 < g.guiHeight() - 67;
        return above || beside || great || !BattleHud.isOn() && Clock.isTaken(y0, x1) || Notices.isTaken(y0, x1, y1);
    }

    // ---- compass

    private static void compass(GuiGraphicsExtractor g, LocalPlayer me, float all) {
        int mid = g.guiWidth() / 2;
        int y = 5;
        Skin.plate(g, mid - TAPE / 2 - 9, y, TAPE + 18, 15, Notices.tint(-1, all));
        float yaw = me.getViewYRot(1) + 180;
        List<Pin> pins = new ArrayList<>();
        // Only what lies straight ahead gets words, or two names would be written over each other.
        Component words = null;
        float ahead = 7;
        int ink = 0;
        for (Topics.Mark m : Known.world().marks()) {
            double dx = m.x() + 0.5 - me.getX();
            double dz = m.z() + 0.5 - me.getZ();
            double far = Math.hypot(dx, dz);
            boolean story = m.kind().equals("quest") || m.kind().equals("side") || m.kind().equals("work");
            boolean sought = story || m.kind().equals("stash") || m.kind().equals("rift");
            float off = Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(dx, -dz)) - yaw);
            float k = edge(off);
            if (sought && k <= 0) {
                // What one is after never leaves the tape.
                off = Math.signum(off) * DEGREES * 0.47F;
                k = 0.75F;
            }
            if (k <= 0) {
                continue;
            }
            pins.add(new Pin(m.kind(), mid + Math.round(off / DEGREES * TAPE), sought ? 14 : 11, k));
            if (Math.abs(off) < ahead) {
                ahead = Math.abs(off);
                ink = Notices.tint(sought ? Skin.GOLD : Skin.PARCHMENT, 1 - ahead / 8);
                // The tracker already says what a story wants; the tape only adds how far it is.
                Component name = story ? Component.empty() : m.label().show();
                words = Lettering.SMALL.of(name.copy().append(Component.translatable("dynasty.hud.distance", (int) far)));
            }
        }
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        for (int i = 0; i < 24; i++) {
            float off = Mth.wrapDegrees(i * 15 - yaw);
            int x = mid + Math.round(off / DEGREES * TAPE);
            boolean letters = i % 3 == 0;
            boolean main = i % 6 == 0;
            // A letter makes room for a mark, or neither could be read.
            float k = edge(off);
            for (Pin p : pins) {
                k = Math.min(k, Math.clamp((Math.abs(p.x - x) - p.size / 2F - (letters ? main ? 3 : 5 : -2)) / 5, 0, 1));
            }
            k *= all;
            if (k <= 0.02) {
                continue;
            }
            if (letters) {
                Component c = (main ? Lettering.CAPTION : Lettering.SMALL).key("dynasty.compass." + names[i / 3]);
                Skin.centred(g, c, x, y + (main ? 3 : 4), Notices.tint(main ? Skin.PARCHMENT : Skin.DIM, k), true);
            } else {
                g.fill(x, y + 6, x + 1, y + 9, Notices.tint(0xFF8C7A5B, k));
            }
        }
        for (Pin p : pins) {
            Skin.emblem(g, p.kind, p.x - p.size / 2, y + 8 - p.size / 2, p.size, ARGB.color((int) (255 * p.shown * all), 0xFFFFFF));
        }
        if (words != null && !BattleHud.isOn()) {
            // On a small screen the page about a battle's end reaches up to here.
            Skin.centred(g, words, mid, y + 17, Notices.tint(ink, all * (1 - BattleHud.read())), true);
        }
        g.fill(mid, y + 13, mid + 1, y + 16, Notices.tint(Skin.GOLD, all));
    }

    /** A mark on the tape. */
    private record Pin(String kind, int x, int size, float shown) {
    }

    private static float edge(float off) {
        return Math.clamp((DEGREES / 2 - Math.abs(off)) / 14, 0, 1);
    }

    // ---- story and company

    private static int taleWide(GuiGraphicsExtractor g) {
        // Up to the plate of the compass, which is a little wider than its tape.
        return Math.min(150, g.guiWidth() / 2 - TAPE / 2 - 34);
    }

    private static int tale(GuiGraphicsExtractor g, LocalPlayer me) {
        Tales.Tale t = Tales.followed();
        int y = 10;
        if (t == null) {
            return y;
        }
        int w = taleWide(g);
        if (Pref.GROUND.isOn() && taleFoot > y) {
            // As tall as it was in the last frame.
            Skin.plate(g, LEFT - 6, y - 6, w + 24, taleFoot - y + 8, -1);
        }
        Skin.emblem(g, t.icon(), LEFT - 2, y - 2, 12);
        // A long name takes up less room in Minecraft's letters than in ours.
        var title = Skin.lines(t.title(), Lettering.CAPTION, w);
        for (var line : title.size() < 3 ? title : Skin.lines(t.title(), Lettering.BOLD, w)) {
            g.text(Minecraft.getInstance().font, line, LEFT + 13, y, Skin.GOLD, true);
            y += 11;
        }
        y += 2;
        for (Tales.Goal goal : t.goals()) {
            if (goal.done()) {
                continue;
            }
            g.fill(LEFT + 3, y + 4, LEFT + 5, y + 6, Skin.GOLD);
            y = Skin.paragraph(g, goal.text(), Lettering.SMALL, LEFT + 10, y, w, Skin.PARCHMENT, true) + 2;
        }
        taleFoot = y;
        return y + (Pref.GROUND.isOn() ? 9 : 4);
    }

    /** Up to this many soldiers are called by their names. */
    private static final int NAMED = 3;
    private static final int ABREAST = 6;

    private static int company(GuiGraphicsExtractor g, int y) {
        Company company = Known.saga().company();
        List<Follower> people = company.people();
        if (people.isEmpty()) {
            return y;
        }
        // Beside the bar of a battle there may be no room for names.
        int room = BattleHud.isOn() ? BattleHud.beside(g) - LEFT : Integer.MAX_VALUE;
        // Nor may a long list of them run down to what stands at the foot of the screen.
        long named = people.stream().filter(Follower::isCompanion).count();
        boolean slim = people.stream().anyMatch(f -> Skin.width(Lettering.SMALL.plain(f.name())) > room) || named * 16 > g.guiHeight() * 2 / 5;
        List<Follower> ranks = people.stream().filter(f -> slim || !f.isCompanion()).toList();
        boolean many = slim || ranks.size() > NAMED;
        int abreast = Math.min(ABREAST, room / 15);
        for (Follower f : people) {
            if (many && ranks.contains(f)) {
                continue;
            }
            int health = Known.world().company().getOrDefault(f.id(), Math.round((float) f.health() * 100));
            boolean down = health < 0;
            Skin.text(g, Lettering.SMALL.plain(f.name()), LEFT, y, down ? Skin.foul() : f.isCompanion() ? Skin.GOLD : Skin.PARCHMENT);
            g.fill(LEFT, y + 10, LEFT + 60, y + 13, 0xC0181211);
            g.fill(LEFT + 1, y + 11, LEFT + 1 + Math.round(58 * Math.max(0, health) / 100F), y + 12, health < 30 ? 0xFFD85A4A : 0xFFB4302A);
            y += 16;
        }
        // A whole troop would run down the screen: what they fight with and how they are says enough.
        for (int i = 0; many && i < ranks.size(); i++) {
            Follower f = ranks.get(i);
            int health = Math.max(0, Known.world().company().getOrDefault(f.id(), Math.round((float) f.health() * 100)));
            int px = LEFT + i % abreast * 15;
            int py = y + i / abreast * 17;
            Skin.emblem(g, Book.arm(f.kind()), px, py, 12, health < 30 ? 0xFFFF9A8A : -1);
            g.fill(px, py + 12, px + 12, py + 15, 0xC0181211);
            g.fill(px + 1, py + 13, px + 1 + Math.round(10 * health / 100F), py + 14, health < 30 ? 0xFFD85A4A : 0xFFB4302A);
        }
        if (many) {
            y += (ranks.size() + abreast - 1) / abreast * 17 + 2;
        }
        if (BattleHud.isOn()) {
            return y + 4;
        }
        int x = LEFT + Keys.cap(g, Keys.order(), LEFT, y) + 4;
        Skin.text(g, Lettering.SMALL.key("dynasty.order." + company.order().name().toLowerCase(java.util.Locale.ROOT)), x, y + 2, Skin.DIM);
        return y + 18;
    }

    // ---- mana

    private static void mana(GuiGraphicsExtractor g) {
        if (Known.sheet().isEmpty() || Known.sheet().get().spells().isEmpty()) {
            return;
        }
        mana = Mth.lerp(0.25F, mana, Known.manaShare());
        int x = g.guiWidth() / 2 - 91;
        int y = g.guiHeight() - 30;
        Skin.sprite(g, "hud/trough", x, y, 182, 7);
        int now = Math.round(178 * mana);
        g.enableScissor(x + 2, y + 2, x + 2 + now, y + 5);
        Skin.sprite(g, "hud/mana", x + 2, y + 1, 178, 5);
        g.disableScissor();
        if (now > 1 && now < 177) {
            g.fill(x + 1 + now, y + 2, x + 2 + now, y + 5, 0xFFE4F4FF);
        }
        Skin.emblem(g, "mana", x + 86, y - 2, 10);
    }

    // ---- great enemies

    /** @return whether the health of a great enemy is on the screen */
    static boolean isGreatShown() {
        return bossShown > 0;
    }

    private static void great(GuiGraphicsExtractor g, LocalPlayer me, float ticks) {
        HumanoidNpc now = null;
        for (Onlooker o : Onlookers.all()) {
            if (o.body() instanceof HumanoidNpc n && GREAT.contains(n.role().id()) && n.isAggressive() && n.distanceTo(me) < 40 && !n.isRemoved()) {
                now = n;
            }
        }
        if (now != null && now != boss) {
            boss = now;
            bossHealth = 1;
            bossGhost = 1;
        }
        bossShown = Math.clamp(bossShown + (now != null || boss != null && boss.isDeadOrDying() && bossGhost > 0.01F ? 0.06F : -0.05F) * ticks, 0, 1);
        if (boss == null || bossShown <= 0) {
            return;
        }
        float share = boss.getHealth() / boss.getMaxHealth();
        bossHealth = Mth.lerp(Math.min(1, 0.5F * ticks), bossHealth, share);
        bossGhost = Math.max(bossHealth, bossGhost - 0.008F * ticks);
        // The wheel of spells reaches down to it.
        float k = Notices.smooth(bossShown) * (1 - Wheel.shown());
        if (k <= 0) {
            return;
        }
        int w = GREAT_WIDTH;
        int x = (g.guiWidth() - w) / 2;
        int y = g.guiHeight() - 78;
        Component name = boss.hasCustomName() ? boss.getCustomName() : boss.getType().getDescription();
        Skin.centred(g, Lettering.TITLE.of(name), g.guiWidth() / 2, y - 14, Notices.tint(Skin.PARCHMENT, k), true);
        g.fill(x - 2, y + 1, x + w + 2, y + 9, Notices.tint(0xE0120C0A, k));
        g.fill(x, y + 3, x + Math.round(w * bossGhost), y + 7, Notices.tint(0xFFE9D9B8, k));
        g.fill(x, y + 3, x + Math.round(w * bossHealth), y + 7, Notices.tint(boss.isShielded() ? 0xFF54A8F0 : 0xFFA82822, k));
        g.fill(x, y + 3, x + Math.round(w * bossHealth), y + 4, Notices.tint(boss.isShielded() ? 0xFFB8E0FF : 0xFFE0604E, k));
        g.outline(x - 2, y + 1, w + 4, 8, Notices.tint(0xFF8A6A34, k));
    }

    // ---- whoever stands before the player

    private static void before(GuiGraphicsExtractor g, Minecraft client, float ticks) {
        // Nobody chats across a great enemy, and its name stands where theirs would.
        Entity e = bossShown <= 0 && client.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
        if (e instanceof HumanoidNpc n) {
            e = n.meant(client.player, o -> o.hasCustomName() && Known.saga().company().people().stream().anyMatch(f -> f.name().equals(o.getCustomName().getString())));
        }
        boolean seen = false;
        promptFresh = false;
        if (e instanceof HumanoidNpc n && n.isAlive() && !n.isAggressive() && n.distanceTo(client.player) < 5 && !Known.battle().stage().equals("fighting")) {
            promptName = n.hasCustomName() ? n.getCustomName() : Component.translatable("dynasty.role." + n.role().id());
            promptTitle = n.hasCustomName() ? Component.translatable(n.title()) : Component.empty();
            promptOpen = n.isOpen();
            promptIcon = "talk";
            seen = true;
        } else if (e instanceof Keepsake k) {
            promptName = k.topic().isEmpty() || k.topic().equals("found") ? k.item().getHoverName() : Component.translatable("dynasty.thing." + k.topic());
            promptTitle = Component.empty();
            promptOpen = true;
            promptIcon = k.topic().isEmpty() ? "pick" : "look";
            seen = true;
        } else if (e == null && client.hitResult instanceof BlockHitResult hit && !Known.reach().kind().isEmpty() && client.gui.screen() == null) {
            stores(client, hit);
            seen = true;
        }
        if (seen && !promptFresh) {
            promptInk = Skin.DIM;
            promptVerb = Skin.GOLD;
        }
        prompt = Math.clamp(prompt + (seen ? 0.25F : -0.2F) * Math.max(ticks, 0.01F), 0, 1);
        if (prompt <= 0) {
            return;
        }
        float k = Notices.smooth(prompt) * (1 - bossShown) * (1 - Orders.shown()) * (1 - Wheel.shown());
        int x = g.guiWidth() / 2;
        int y = g.guiHeight() / 2 + 18;
        Component name = Lettering.BOLD.of(promptName);
        Skin.centred(g, name, x, y, Notices.tint(Skin.PARCHMENT, k), true);
        y += 11;
        if (!promptTitle.getString().isEmpty()) {
            Skin.centred(g, Lettering.SMALL.of(promptTitle), x, y, Notices.tint(promptInk, k), true);
            y += 11;
        }
        if (promptOpen && k > 0.6F && !Orders.isOpen() && !Wheel.isOpen()) {
            Component verb = Lettering.SMALL.key("dynasty.hud." + promptIcon);
            Component key = client.options.keyUse.getTranslatedKeyMessage();
            int w = Math.max(13, Skin.width(Lettering.SMALL.of(key)) + 8) + 4 + Skin.width(verb);
            int left = x - w / 2;
            left += Keys.cap(g, key, left, y + 1) + 4;
            Skin.text(g, verb, left, y + 3, promptVerb);
        }
    }

    /** A barrel, a chest, a bed, or something in a cell: whose it is, and whether now is a good moment. */
    private static void stores(Minecraft client, BlockHitResult hit) {
        Topics.Reach r = Known.reach();
        promptFresh = true;
        promptOpen = true;
        promptInk = Skin.DIM;
        promptVerb = Skin.GOLD;
        switch (r.kind()) {
            case "steal", "band" -> {
                promptName = client.level.getBlockState(hit.getBlockPos()).getBlock().getName();
                promptTitle = r.seen() ? Component.translatable("dynasty.hud.watched")
                        : r.kind().equals("band") ? Component.translatable("dynasty.hud.band") : Component.translatable("dynasty.hud.whose", r.whose());
                promptInk = r.seen() ? Skin.foul() : Skin.DIM;
                promptVerb = Skin.foul();
                promptIcon = "steal";
            }
            case "bed" -> {
                promptName = Component.translatable("dynasty.hud.bed.bed");
                promptTitle = Component.empty();
                promptIcon = "sleep";
            }
            case "inn", "lodging" -> {
                promptName = Component.translatable("dynasty.hud.bed." + r.kind());
                // Guests are told the price even while somebody is looking; the red says the rest.
                promptTitle = r.kind().equals("inn") ? Component.translatable("dynasty.hud.bed.price")
                        : r.seen() ? Component.translatable("dynasty.hud.watched") : Component.translatable("dynasty.hud.whose", r.whose());
                promptInk = r.seen() ? Skin.foul() : Skin.DIM;
                promptVerb = Skin.foul();
                promptIcon = "trespass";
            }
            case "search" -> {
                promptName = client.level.getBlockState(hit.getBlockPos()).getBlock().getName();
                promptTitle = Component.empty();
                promptIcon = "search";
            }
            default -> {
                promptName = Component.translatable("dynasty.hud.cell." + r.kind());
                promptTitle = Component.empty();
                promptIcon = r.kind().equals("box") ? "search" : "look";
            }
        }
    }

}
