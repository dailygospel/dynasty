package dev.dynasty.mod.saga;

import com.google.gson.JsonElement;
import dev.dynasty.combat.Prowess;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.DynastyItems;
import dev.dynasty.mod.entity.Guise;
import dev.dynasty.mod.holding.Ledger;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.people.Retinue;
import dev.dynasty.mod.people.Townsfolk;
import dev.dynasty.mod.stage.Scenery;
import dev.dynasty.mod.vault.Crown;
import dev.dynasty.mod.vault.DelveDirector;
import dev.dynasty.rpg.Saga;
import dev.dynasty.rpg.Sagas;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Boon;
import dev.dynasty.rpg.character.Creation;
import dev.dynasty.rpg.character.Meal;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.company.CompanionProfile;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.magic.Spell;
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.story.Facts;
import dev.dynasty.rpg.story.QuestLog;
import dev.dynasty.rpg.work.Contract;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.worldgen.PointOfInterest;
import dev.dynasty.terrain.Delve;
import dev.dynasty.terrain.Homeland;
import dev.dynasty.terrain.SitePlan;
import dev.dynasty.terrain.Sundered;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/** A player as the campaign knows them: what they can do, what they own, and how the stories they are in go on. */
public final class Hero implements Facts {
    /** What a beaten enemy teaches, for every point of what they could take. */
    private static final double LESSON = 0.1;
    /** Parts of the way to the next level that a story brings at its end, and at every step on the way there. */
    private static final double STORY = 0.6;
    private static final double STEP = 0.15;
    /** The same for a finished job. */
    static final double WORK = 0.35;

    private static final int SYNC = 10;
    private static final int LOOK = 20;
    /** Noted in the saga of whoever has been given a star clock, so that nobody gets a second one. */
    private static final String CLOCK = "star_clock";

    private final Campaign campaign;
    private final ServerPlayer player;
    private final Saga saga;
    private final Retinue retinue;
    private final Presence presence;
    private final Warpath warpath;
    private final Stable stable;
    private final Belongings belongings;
    private final Gifts gifts;
    /** What people have told them lately, the latest last. */
    private final Set<String> heard = new LinkedHashSet<>();
    private Talk talk;
    private Counters.Desk desk;
    private JsonElement told;
    private float manaTold = -1;
    private java.util.List<String> freeTold = java.util.List.of();

    Hero(Campaign campaign, ServerPlayer player) {
        this.campaign = campaign;
        this.player = player;
        this.saga = campaign.saga(player);
        this.retinue = new Retinue(this);
        this.presence = new Presence(this);
        this.warpath = new Warpath(this);
        this.stable = new Stable(this);
        this.belongings = new Belongings(this);
        this.gifts = new Gifts(this);
        saga.sheet().ifPresent(s -> s.settle(Campaign.rules()));
    }

    /** @return small talk they have heard already, the latest last; nobody saves it */
    Set<String> heard() {
        return heard;
    }

    /** @return the campaign */
    public Campaign campaign() {
        return campaign;
    }

    /** @return the player */
    public ServerPlayer player() {
        return player;
    }

    /** @return their part in the campaign */
    public Saga saga() {
        return saga;
    }

    /** @return the bodies of their company */
    public Retinue company() {
        return retinue;
    }

    /** @return what their perks do in a fight */
    public Gifts gifts() {
        return gifts;
    }

    /** @return whether there is a character yet */
    public boolean isMade() {
        return saga.sheet().isPresent();
    }

    /**
     * @return the character
     * @throws java.util.NoSuchElementException if none was made yet
     */
    public Sheet sheet() {
        return saga.sheet().orElseThrow();
    }

    // ---- becoming somebody

    /**
     * Sets out as somebody.
     *
     * @param choice who
     * @return whether that was possible
     */
    public boolean begin(Creation choice) {
        if (isMade() || choice.problem(Campaign.rules()).isPresent()) {
            return false;
        }
        saga.begin(new Sheet(choice, Campaign.rules()));
        Campaign.rules().backgrounds().get(choice.background()).items().forEach(this::give);
        harden(true);
        saga.flags().add(CLOCK);
        give(new ItemStack(DynastyItems.STAR_CLOCK));
        saga.mana(sheet().maxMana());
        stable.first();
        sync();
        Topics.tell(player, new Topics.Scene("begin"));
        return true;
    }

    /**
     * Brings the body in line with the sheet.
     *
     * @param fresh whether to be in full health afterwards
     */
    void harden(boolean fresh) {
        if (!isMade()) {
            return;
        }
        var health = player.getAttribute(Attributes.MAX_HEALTH);
        double most = sheet().maxHealth() / Combat.POINTS;
        if (health != null && Math.abs(health.getBaseValue() - most) > 0.001) {
            double grown = most - health.getBaseValue();
            health.setBaseValue(most);
            if (grown > 0) {
                player.heal((float) grown);
            }
        }
        if (fresh) {
            player.setHealth(player.getMaxHealth());
        }
    }

    // ---- every tick

    void tick() {
        if (isMade()) {
            double most = sheet().maxMana();
            if (saga.mana() < most && player.isAlive()) {
                saga.mana(Math.min(most, saga.mana() + sheet().manaPerTick() * (1 + gifts.boon(Boon.FOUNT))));
            }
            Meals.tick(this);
            if (!saga.rap().isLocked()) {
                retinue.tick();
            }
            Law.tick(this);
            stable.tick();
            belongings.tick();
            gifts.tick();
            if (player.tickCount % LOOK == 7) {
                warpath.look();
                if (!saga.rap().isLocked() && player.isAlive() && saga.flags().add(CLOCK)) {
                    // They set out before there were any.
                    give(new ItemStack(DynastyItems.STAR_CLOCK));
                    notice("clock", Line.of("dynasty.notice.clock"), Line.of("dynasty.notice.clock.text"));
                }
            }
        }
        if (talk != null && !talk.stands()) {
            hush();
        }
        if (desk != null && desk.at().distanceTo(player.position()) > 9) {
            desk = null;
        }
        if (player.tickCount % SYNC == 0) {
            sync();
        }
        if (player.tickCount % 3 == 0 && isMade()) {
            java.util.List<String> free = sheet().wheel().stream().filter(s -> gifts.cost(Campaign.rules().spells().get(s)) <= 0).toList();
            if (Math.abs(manaTold - saga.mana()) > 0.05 || !free.equals(freeTold)) {
                manaTold = (float) saga.mana();
                freeTold = free;
                net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new ManaState(manaTold, (float) sheet().maxMana(), free));
            }
        }
        presence.tick();
    }

    /** Tells the player whatever has changed about them. */
    public void sync() {
        JsonElement now = Sagas.single(saga);
        if (!now.equals(told)) {
            told = now;
            saga.sheet().ifPresent(s -> Guise.wear(player, s));
            Topics.tell(player, new Topics.Self(now));
        }
    }

    // ---- learning and spending

    /**
     * @param weapon weapon in hand
     * @return how good they are with it
     */
    public Prowess prowess(WeaponClass weapon) {
        return sheet().prowess(Campaign.rules(), skill(weapon)).nourished(Meals.now(this, Meal::stamina));
    }

    /**
     * @param weapon kind of weapon
     * @return the skill it takes
     */
    public static Skill skill(WeaponClass weapon) {
        return switch (weapon) {
            case TWO_HANDED -> Skill.TWO_HANDED;
            case BOW -> Skill.ARCHERY;
            default -> Skill.ONE_HANDED;
        };
    }

    /** @return how many times as fast as usual wounds close out of danger */
    public double mending() {
        return isMade() ? Math.max(1, Meals.now(this, Meal::mending)) + gifts.boon(Boon.GRACE) : 1;
    }

    /** @return missing health, in points */
    public double wounds() {
        return (player.getMaxHealth() - player.getHealth()) * Combat.POINTS;
    }

    /**
     * @param spell which
     * @return whether there is mana enough for it
     */
    public boolean canAfford(Spell spell) {
        return saga.mana() >= gifts.cost(spell);
    }

    /** @return whether an enemy is near, or was a moment ago */
    public boolean isInDanger() {
        return player.tickCount - player.getLastHurtByMobTimestamp() < 200 || !player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player.getBoundingBox().inflate(20),
                m -> m.getTarget() != null && dev.dynasty.mod.magic.Sorcery.isFoe(player, m)).isEmpty();
    }

    /**
     * Pays for a spell.
     *
     * @param spell which
     * @return whether there was mana enough
     */
    public boolean spend(Spell spell) {
        double cost = isMade() ? gifts.cost(spell) : Double.MAX_VALUE;
        if (saga.mana() < cost) {
            return false;
        }
        saga.mana(saga.mana() - cost);
        return true;
    }

    /**
     * Learns by doing.
     *
     * @param skill what
     * @param uses how much; a good blow counts as 1
     */
    public void practise(Skill skill, double uses) {
        if (!isMade()) {
            return;
        }
        for (Sheet.Growth g : sheet().practise(skill, uses)) {
            String name = "@dynasty.skill." + g.skill().key();
            if (g.node()) {
                notice("perk", Line.of("dynasty.notice.perk", name), Line.of("dynasty.notice.perk.text", g.value()));
            } else if (g.value() % 5 == 0) {
                notice("skill", Line.of("dynasty.notice.skill", name, g.value()), Line.NONE);
            }
            risen(g.level());
        }
    }

    /** @param level the level they have just reached; 0 for none */
    private void risen(int level) {
        if (level > 0) {
            notice("level", Line.of("dynasty.notice.level", level), Line.of("dynasty.notice.level.text"));
            harden(true);
            saga.mana(sheet().maxMana());
        }
    }

    /**
     * An enemy is beaten.
     *
     * @param toughness how much they could take
     * @param own whether it was the player's own blow, and not that of somebody in their company
     */
    void beat(double toughness, boolean own) {
        if (isMade()) {
            risen(sheet().gain(toughness * (own ? LESSON : LESSON / 2)));
        }
    }

    /** @param share how much finished work brings, as part of the way to the next level */
    void accomplish(double share) {
        if (isMade()) {
            risen(sheet().accomplish(share));
        }
    }

    /**
     * Gives or takes coin.
     *
     * @param pence how much; negative to pay
     * @return whether the purse allowed it
     */
    public boolean coin(long pence) {
        if (!sheet().pay(pence)) {
            return false;
        }
        if (pence != 0) {
            notice("coin", Line.of(pence > 0 ? "dynasty.notice.coin.gain" : "dynasty.notice.coin.pay", Gossip.money(Math.abs(pence))), Line.NONE);
        }
        return true;
    }

    /**
     * People hear of the player.
     *
     * @param more renown won
     */
    public void renown(int more) {
        Rank before = saga.rank();
        sheet().renown(more);
        notice("done", Line.of("dynasty.notice.renown", more), Line.NONE);
        if (saga.rank() != before) {
            notice("triumph", Line.of("dynasty.rank." + saga.rank().key()), Line.of("dynasty.notice.rank.text", saga.rank().soldiers()));
        }
    }

    /**
     * The company saw what the player did, and makes up its mind.
     *
     * @param deed what it says about them
     */
    void seen(CompanionProfile.Leaning deed) {
        for (Follower f : List.copyOf(saga.company().people())) {
            if (f.isCompanion()) {
                approve(f.kind(), Campaign.rules().companions().get(f.kind()).feels(deed));
            }
        }
    }

    /**
     * @param companion whose mind changes
     * @param change by how much
     */
    void approve(String companion, int change) {
        if (change == 0) {
            return;
        }
        int before = saga.approval(companion);
        saga.approve(companion, change);
        String name = Campaign.rules().companions().get(companion).name();
        boolean devoted = before < CompanionProfile.DEVOTION && saga.approval(companion) >= CompanionProfile.DEVOTION;
        boolean trusts = before < CompanionProfile.TRUST && saga.approval(companion) >= CompanionProfile.TRUST;
        notice(change > 0 ? "approve" : "disapprove", Line.of(change > 0 ? "dynasty.notice.approves" : "dynasty.notice.disapproves", name),
                devoted ? Line.of("dynasty.notice.devoted") : trusts ? Line.of("dynasty.notice.trusts") : Line.NONE);
        if (devoted) {
            retinue.renew(companion);
        }
        if (saga.approval(companion) <= CompanionProfile.ENOUGH) {
            saga.company().people().stream().filter(f -> f.kind().equals(companion)).findFirst().ifPresent(f -> {
                saga.company().leave(f.id());
                notice("lost", Line.of("dynasty.notice.enough", name), Line.of("dynasty.notice.enough.text"));
            });
        }
    }

    /**
     * Puts something into the player's hands.
     *
     * @param item item id, optionally with {@code *count}
     */
    public void give(String item) {
        give(stack(item));
    }

    /**
     * Puts something into the player's hands. A shield goes onto a free arm, armour onto whoever wears none.
     *
     * @param stack what
     */
    public void give(ItemStack stack) {
        ItemStack held = player.getOffhandItem();
        if (stack.getItem() instanceof dev.dynasty.mod.combat.ShieldItem && held.isEmpty()) {
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, stack);
        } else if (stack.getItem() instanceof dev.dynasty.mod.combat.ArmourItem a && player.getItemBySlot(slot(a)).isEmpty()) {
            player.setItemSlot(slot(a), stack);
        } else if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static net.minecraft.world.entity.EquipmentSlot slot(dev.dynasty.mod.combat.ArmourItem a) {
        return a.isHelmet() ? net.minecraft.world.entity.EquipmentSlot.HEAD : net.minecraft.world.entity.EquipmentSlot.CHEST;
    }

    /**
     * @param item item id, optionally with {@code *count}
     * @return the stack
     */
    public static ItemStack stack(String item) {
        int star = item.indexOf('*');
        String id = star < 0 ? item : item.substring(0, star);
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), star < 0 ? 1 : Integer.parseInt(item.substring(star + 1)));
    }

    int count(String item, int remove) {
        Predicate<ItemStack> is = s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(item);
        return player.getInventory().clearOrCountMatchingItems(is, remove == 0, remove, player.inventoryMenu.getCraftSlots());
    }

    // ---- stories

    @Override
    public double value(String subject) {
        int colon = subject.indexOf(':');
        String topic = colon < 0 ? subject : subject.substring(0, colon);
        String of = colon < 0 ? "" : subject.substring(colon + 1);
        SitePlan here = here();
        return switch (topic) {
            case "flag" -> saga.flags().contains(of) ? 1 : 0;
            case "quest", "done", "failed" -> saga.quests().value(Campaign.rules().quests(), topic, of);
            case "coin" -> isMade() ? sheet().purse() : 0;
            case "renown" -> isMade() ? sheet().renown() : 0;
            case "level" -> isMade() ? sheet().level() : 0;
            case "item" -> count("dynasty:" + of, 0);
            case "night" -> campaign.isNight() ? 1 : 0;
            case "at" -> here != null && isAt(here, of) ? 1 : 0;
            case "work" -> of.equals("ready") ? Counters.due(this, null).size() : of.equals("awaited") ? Counters.awaited(this).isPresent() ? 1 : 0 : saga.contracts().stream().filter(c -> c.kind() == Contract.Kind.ESCORT).count();
            case "honour" -> saga.standing().honour();
            case "influence" -> saga.standing().influence();
            case "merit" -> saga.standing().merit();
            case "served" -> saga.standing().served(campaign.day());
            case "hired" -> saga.standing().isHired() ? 1 : 0;
            case "sworn" -> saga.standing().isSworn() ? 1 : 0;
            case "crowned" -> saga.standing().isCrowned() ? 1 : 0;
            case "throne" -> Throne.isReady(this) ? 1 : 0;
            case "governs" -> Ledger.governs(campaign, of).isPresent() ? 1 : 0;
            case "fiefs" -> Court.fiefs(this).size();
            case "chest" -> Court.own(this) == null ? 0 : Court.own(this).treasury();
            case "crime" -> Law.value(this, of);
            case "silver" -> Law.silver(this);
            case "room" -> Beds.paid(this, here) ? 1 : 0;
            case "horse" -> saga.horse().filter(m -> !m.isHumble()).isPresent() ? 1 : 0;
            case "delve" -> DelveDirector.next(campaign).isPresent() ? 1 : 0;
            case "scene" -> Scenery.has(campaign, of) ? 1 : 0;
            case "men" -> saga.company().soldiers();
            case "approval" -> saga.approval(of);
            case "companion" -> saga.company().people().stream().anyMatch(f -> f.kind().equals(of)) ? 1 : 0;
            default -> talent(topic);
        };
    }

    private boolean isAt(SitePlan here, String of) {
        return switch (of) {
            case "fief" -> Court.isMine(this, here.info().site().id());
            case "inn" -> here.pieces().stream().anyMatch(p -> p.blueprint().function().equals("inn"));
            default -> here.info().site().id().equals(place(of));
        };
    }

    private SettlementId place(String of) {
        Homeland h = campaign.homeland();
        return switch (of) {
            case "home" -> h.home();
            case "neighbour" -> h.neighbour();
            default -> h.town();
        };
    }

    private double talent(String name) {
        if (!isMade()) {
            return 0;
        }
        String key = name.toUpperCase(Locale.ROOT);
        for (Attribute a : Attribute.values()) {
            if (a.name().equals(key)) {
                return sheet().get(a);
            }
        }
        for (Skill s : Skill.values()) {
            if (s.name().equals(key)) {
                return sheet().get(s);
            }
        }
        return 0;
    }

    /**
     * Something happened that a story may be waiting for.
     *
     * @param event what
     */
    public void hear(String event) {
        follow(saga.quests().hear(Campaign.rules().quests(), event, 1));
    }

    /**
     * Does what a story would do.
     *
     * @param d what
     */
    public void perform(dev.dynasty.rpg.story.Deed d) {
        Deeds.perform(this, d, null);
        sync();
    }

    /**
     * An outlaw band lost one of its people to this player.
     *
     * @param hideout which band
     * @param last whether nobody is left of it
     */
    public void beaten(int hideout, boolean last) {
        Counters.struck(this, hideout, last);
    }

    /**
     * One more of whatever some work is about is done: a wolf, a raider, a herb.
     *
     * @param w the work
     */
    public void advance(Contract w) {
        Counters.advance(this, w);
    }

    void follow(List<QuestLog.Change> changes) {
        for (QuestLog.Change c : changes) {
            String quest = c.quest().id();
            Line title = Line.fill("dynasty.quest." + quest, c.quest().title(), Map.of());
            switch (c.kind()) {
                case STARTED -> notice("quest", title, Line.of("dynasty.notice.quest.started"));
                case PROGRESS -> {
                }
                case STAGE -> {
                    var stage = QuestLog.stage(c.quest(), saga.quests().entries().get(quest));
                    accomplish(STEP);
                    notice("quest", title, Line.fill("dynasty.quest." + quest + "." + stage.id() + ".goal.0", stage.goals().get(0).text(), names()));
                }
                case FINISHED -> {
                    notice("triumph", title, Line.of("dynasty.notice.quest.done"));
                    accomplish(STORY);
                }
                case FAILED -> notice("lost", title, Line.of("dynasty.notice.quest.failed"));
            }
            c.deeds().forEach(d -> Deeds.perform(this, d, null));
        }
        if (!changes.isEmpty()) {
            sync();
            presence.refresh();
        }
    }

    // ---- land

    /** @return the player's own house; null before they swore fealty */
    public Clan clan() {
        return Court.own(this);
    }

    /** @return settlements their house holds */
    public List<Settlement> land() {
        return Court.fiefs(this);
    }

    /**
     * @param at a settlement
     * @return whether it is theirs
     */
    public boolean holds(SettlementId at) {
        return Court.isMine(this, at);
    }

    /**
     * @param who a lord
     * @return what they think of the player, -100 to 100
     */
    public int opinion(LordId who) {
        return Court.opinion(this, who);
    }

    /**
     * Whoever holds a settlement hears what the player has done for it.
     *
     * @param at the settlement
     * @param much how much better they think of the player for it
     */
    public void thank(SettlementId at, int much) {
        var lord = dev.dynasty.mod.people.Townsfolk.holder(campaign, campaign.plan(at));
        if (lord != null && !holds(at)) {
            Court.relation(this, lord.id(), much);
        }
    }

    /** Fetches what their land has brought in, except for what it needs itself. */
    public void tithe() {
        Court.tithe(this);
    }

    /** Opens the smith's counter where they stand. */
    public void forge() {
        Counters.forge(this);
    }

    /** @return the settlement the player is in; null in the wilds */
    public SitePlan here() {
        return campaign.planAt(player.blockPosition(), 24);
    }

    /** @return what the names in texts stand for, here and now */
    public Map<String, String> names() {
        Homeland h = campaign.homeland();
        Map<String, String> m = new HashMap<>();
        m.put("player", isMade() ? sheet().name() : player.getGameProfile().name());
        m.put("village", name(h.home()));
        m.put("neighbour", name(h.neighbour()));
        m.put("town", name(h.town()));
        m.put("castle", name(h.castle()));
        List<PointOfInterest> places = campaign.sim().map().pointsOfInterest();
        m.put("camp", places.get(h.camp()).name());
        m.put("den", places.get(h.den()).name());
        for (Sundered part : Sundered.values()) {
            Delve d = Crown.place(campaign, part);
            m.put(part.key(), d == null ? "" : places.get(d.place()).name());
        }
        m.putAll(Scenery.names(campaign));
        DelveDirector.next(campaign).ifPresent(d -> m.put("delve", places.get(d.place()).name()));
        Counters.awaited(this).ifPresent(w -> m.put("goods", Counters.goods(this, w).nested()));
        Court.names(this, m);
        Law.names(this, m);
        m.put("lord", Townsfolk.styled(campaign, Townsfolk.holder(campaign, campaign.plan(h.castle()))));
        return m;
    }

    /**
     * @param id settlement
     * @return its name
     */
    public String name(SettlementId id) {
        return campaign.settlement(id).name();
    }

    // ---- talking

    Talk talk() {
        return talk;
    }

    void talk(Talk next) {
        if (talk != null) {
            talk.close();
        }
        talk = next;
    }

    void hush() {
        if (talk != null) {
            Talk over = talk;
            talk = null;
            over.close();
            Topics.tell(player, new Topics.Hush());
            over.finish();
        }
    }

    Counters.Desk desk() {
        return desk;
    }

    void desk(Counters.Desk at) {
        desk = at;
    }

    /**
     * Shows something at the edge of the screen.
     *
     * @param icon picture
     * @param title headline
     * @param text more about it
     */
    public void notice(String icon, Line title, Line text) {
        Topics.tell(player, new Topics.Notice(icon, title, text));
    }

    /** @return their part in the wars */
    Warpath warpath() {
        return warpath;
    }

    /** @return their horse */
    public Stable stable() {
        return stable;
    }

    /** @return what they put away */
    Belongings belongings() {
        return belongings;
    }

    /** @return where they are and what is around them */
    Presence presence() {
        return presence;
    }
}
