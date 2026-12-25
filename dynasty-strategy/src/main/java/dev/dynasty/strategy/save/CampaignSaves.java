package dev.dynasty.strategy.save;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import dev.dynasty.content.GameContent;
import dev.dynasty.core.event.EventBus;
import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.persistence.CampaignPersistence;
import dev.dynasty.persistence.CampaignStore;
import dev.dynasty.persistence.PersistenceException;
import dev.dynasty.persistence.SectionCodec;
import dev.dynasty.strategy.diplomacy.Envoy;
import dev.dynasty.strategy.diplomacy.Treaty;
import dev.dynasty.strategy.economy.MoneySupply;
import dev.dynasty.strategy.holding.Estate;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.magic.Ritual;
import dev.dynasty.strategy.realm.ChronicleEntry;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Kingdom;
import dev.dynasty.strategy.realm.KingdomPair;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.Settlement;
import dev.dynasty.strategy.realm.WorldState;
import dev.dynasty.strategy.sim.Simulation;
import dev.dynasty.strategy.travel.OutlawBand;
import dev.dynasty.strategy.travel.Party;
import dev.dynasty.strategy.war.Aftermath;
import dev.dynasty.strategy.war.Battle;
import dev.dynasty.strategy.war.Host;
import dev.dynasty.strategy.war.Scars;
import dev.dynasty.strategy.war.Siege;
import dev.dynasty.strategy.war.War;
import dev.dynasty.strategy.worldgen.ContinentMap;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/** Saves and loads whole strategic campaigns through the crash-safe {@link CampaignStore}. */
public final class CampaignSaves {
    private final GameContent content;
    private final CampaignPersistence persistence;
    private final SectionCodec<Clock> clock;
    private final SectionCodec<ContinentMap> continent;
    private final SectionCodec<Realms> realms;
    private final SectionCodec<Lords> lords;
    private final SectionCodec<Settlements> settlements;
    private final SectionCodec<MoneySupply> economy;
    private final SectionCodec<Diplomacy> diplomacy;
    private final SectionCodec<Chronicle> chronicle;
    private final SectionCodec<Travel> travel;
    private final SectionCodec<Magic> magic;
    private final SectionCodec<Wars> war;
    private final SectionCodec<Holdings> holdings;
    private final List<SectionCodec<?>> extras;

    record Clock(long tick) {
    }

    record Realms(List<Kingdom> kingdoms, List<Clan> clans) {
    }

    record Lords(List<Lord> lords) {
    }

    record Settlements(List<Settlement> settlements) {
    }

    record Diplomacy(List<Relation> relations, List<Treaty> treaties, List<Weariness> weariness, List<Statute> laws, List<Envoy> envoys) {
    }

    record Statute(KingdomId kingdom, String subject, String law) {
    }

    record Relation(KingdomPair pair, double value) {
    }

    record Weariness(KingdomId kingdom, double tired) {
    }

    record Chronicle(List<ChronicleEntry> entries) {
    }

    record Travel(List<Party> parties, List<OutlawBand> outlaws) {
    }

    record Wars(List<War> wars, List<Host> hosts, List<Battle> battles, List<Aftermath> aftermaths, int raised, List<Siege> sieges, List<Scars> scars) {
    }

    record Holdings(List<Estate> estates) {
    }

    record Magic(List<Reserve> aether, List<Ritual> rituals) {
    }

    record Reserve(ClanId clan, double aether) {
    }

    /**
     * A campaign read back.
     *
     * @param simulation the world, ready to continue
     * @param extras state of the additional sections by id
     * @param problems newer saves that were damaged and passed over
     */
    public record Loaded(Simulation simulation, Map<String, Object> extras, List<String> problems) {
        /** Defensive copies. */
        public Loaded {
            problems = List.copyOf(problems);
            extras = Map.copyOf(extras);
        }
    }

    /**
     * Everything to be written, taken at one tick boundary. Immutable, so it can be handed to a save thread.
     *
     * @param sections state by section id
     */
    public record Snapshot(Map<String, Object> sections) {
        /** Defensive copy. */
        public Snapshot {
            sections = Map.copyOf(sections);
        }
    }

    /**
     * @param store where saves live
     * @param content content the campaign was made with
     * @param gameVersion DYNASTY version recorded in each save
     */
    public CampaignSaves(CampaignStore store, GameContent content, String gameVersion) {
        this(store, content, gameVersion, List.of());
    }

    /**
     * @param store where saves live
     * @param content content the campaign was made with
     * @param gameVersion DYNASTY version recorded in each save
     * @param extras sections other modules keep in the same save, so that all of a campaign is always from the same moment
     */
    public CampaignSaves(CampaignStore store, GameContent content, String gameVersion, List<SectionCodec<?>> extras) {
        this.content = content;
        Gson gson = Json.create(content);
        clock = new RecordCodec<>("clock", 1, Clock.class, gson);
        continent = new ContinentCodec(gson);
        realms = new RecordCodec<>("realms", 1, Realms.class, gson);
        lords = new RecordCodec<>("lords", 1, Lords.class, gson);
        settlements = new RecordCodec<>("settlements", 1, Settlements.class, gson);
        economy = new RecordCodec<>("economy", 1, MoneySupply.class, gson);
        diplomacy = new RecordCodec<>("diplomacy", 3, Diplomacy.class, gson);
        chronicle = new RecordCodec<>("chronicle", 1, Chronicle.class, gson);
        travel = new RecordCodec<>("travel", 1, Travel.class, gson, () -> new Travel(List.of(), List.of()));
        war = new RecordCodec<>("war", 2, Wars.class, gson, () -> new Wars(List.of(), List.of(), List.of(), List.of(), 0, List.of(), List.of()));
        holdings = new RecordCodec<>("holdings", 1, Holdings.class, gson, () -> new Holdings(List.of()));
        this.extras = List.copyOf(extras);
        persistence = new CampaignPersistence(store, Migrations.registry(), gameVersion);
        magic = new RecordCodec<>("magic", 1, Magic.class, gson, () -> new Magic(List.of(), List.of()));
        List.of(clock, continent, realms, lords, settlements, economy, diplomacy, chronicle, travel, war, holdings, magic).forEach(persistence::register);
        extras.forEach(persistence::register);
    }

    /**
     * Captures a campaign. Cheap enough for the server thread: records are shared, not copied.
     *
     * @param sim campaign
     * @return snapshot
     */
    public Snapshot snapshot(Simulation sim) {
        return snapshot(sim, Map.of());
    }

    /**
     * Captures a campaign together with the state of the additional sections.
     *
     * @param sim campaign
     * @param more immutable state by section id, one for each additional section
     * @return snapshot
     */
    public Snapshot snapshot(Simulation sim, Map<String, ?> more) {
        WorldState s = sim.snapshot();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put(clock.sectionId(), new Clock(sim.clock().tick()));
        out.put(continent.sectionId(), sim.map());
        out.put(realms.sectionId(), new Realms(List.copyOf(s.kingdoms().values()), List.copyOf(s.clans().values())));
        out.put(lords.sectionId(), new Lords(List.copyOf(s.lords().values())));
        out.put(settlements.sectionId(), new Settlements(List.copyOf(s.settlements().values())));
        out.put(economy.sectionId(), s.money());
        out.put(diplomacy.sectionId(), new Diplomacy(s.relations().entrySet().stream()
                .map(e -> new Relation(e.getKey(), e.getValue())).toList(),
                List.copyOf(s.treaties()), s.weariness().entrySet().stream().map(e -> new Weariness(e.getKey(), e.getValue())).toList(),
                s.laws().entrySet().stream().flatMap(e -> e.getValue().entrySet().stream().map(l -> new Statute(e.getKey(), l.getKey(), l.getValue()))).toList(), List.copyOf(s.envoys())));
        out.put(chronicle.sectionId(), new Chronicle(List.copyOf(s.chronicle())));
        out.put(magic.sectionId(), new Magic(s.aether().entrySet().stream().map(e -> new Reserve(e.getKey(), e.getValue())).toList(), List.copyOf(s.rituals())));
        out.put(travel.sectionId(), new Travel(List.copyOf(s.parties().values()), List.copyOf(s.outlaws().values())));
        out.put(war.sectionId(), new Wars(List.copyOf(s.wars().values()), List.copyOf(s.hosts().values()), List.copyOf(s.battles().values()),
                List.copyOf(s.aftermaths()), s.raised(), List.copyOf(s.sieges().values()), List.copyOf(s.scars().values())));
        out.put(holdings.sectionId(), new Holdings(List.copyOf(s.estates().values())));
        out.putAll(more);
        return new Snapshot(out);
    }

    /**
     * Writes a snapshot. May run on a save thread.
     *
     * @param snapshot snapshot
     * @return save generation
     * @throws IOException on IO failure; the previous save stays current
     */
    public long write(Snapshot snapshot) throws IOException {
        return persistence.save(snapshot.sections());
    }

    /**
     * Loads the newest valid save.
     *
     * @param events event bus for the resumed simulation
     * @return the campaign, ready to continue
     * @throws PersistenceException if no valid save exists or it cannot be read by this version
     * @throws IOException on IO failure
     */
    public Simulation load(EventBus events) throws PersistenceException, IOException {
        return loadAll(events).simulation();
    }

    /**
     * Loads the newest valid save with everything in it.
     *
     * @param events event bus for the resumed simulation
     * @return the campaign
     * @throws PersistenceException if no valid save exists or it cannot be read by this version
     * @throws IOException on IO failure
     */
    public Loaded loadAll(EventBus events) throws PersistenceException, IOException {
        CampaignPersistence.LoadedCampaign c = persistence.load();
        long tick = c.get(clock).tick();
        WorldState s = new WorldState(tick / CampaignDate.HOURS_PER_DAY);
        c.get(realms).kingdoms().forEach(s::put);
        c.get(realms).clans().forEach(s::put);
        c.get(lords).lords().forEach(s::put);
        c.get(settlements).settlements().forEach(s::put);
        c.get(diplomacy).relations().forEach(r -> s.changeRelation(r.pair(), r.value()));
        c.get(diplomacy).treaties().forEach(s::seal);
        c.get(diplomacy).weariness().forEach(w -> s.tire(w.kingdom(), w.tired()));
        c.get(diplomacy).laws().forEach(l -> s.enact(l.kingdom(), l.subject(), l.law()));
        c.get(diplomacy).envoys().forEach(s::send);
        s.setMoney(c.get(economy));
        s.recordAll(c.get(chronicle).entries());
        c.get(magic).aether().forEach(r -> s.keepAether(r.clan(), r.aether()));
        c.get(magic).rituals().forEach(s::hold);
        c.get(travel).parties().forEach(s::put);
        c.get(travel).outlaws().forEach(s::put);
        c.get(war).wars().forEach(s::put);
        c.get(war).hosts().forEach(s::put);
        c.get(war).sieges().forEach(s::put);
        c.get(war).scars().forEach(s::put);
        c.get(war).battles().forEach(s::put);
        c.get(war).aftermaths().forEach(s::remember);
        s.setRaised(c.get(war).raised());
        c.get(holdings).estates().forEach(s::put);
        Map<String, Object> more = new LinkedHashMap<>();
        extras.forEach(x -> more.put(x.sectionId(), c.sections().get(x.sectionId())));
        return new Loaded(new Simulation(content, c.get(continent), s, tick, events), more, c.problems());
    }

    /** Maps one record type straight to JSON. */
    private record RecordCodec<T>(String sectionId, int currentVersion, Class<T> type, Gson gson, Supplier<T> absent) implements SectionCodec<T> {
        RecordCodec(String sectionId, int currentVersion, Class<T> type, Gson gson) {
            this(sectionId, currentVersion, type, gson, () -> null);
        }

        @Override
        public Optional<T> whenMissing() {
            return Optional.ofNullable(absent.get());
        }

        @Override
        public JsonElement encode(T value) {
            return gson.toJsonTree(value, type);
        }

        @Override
        public T decode(JsonElement data) {
            return parse(gson, data, type);
        }
    }

    /** Encodes the map once and reuses the result: it never changes during a campaign. */
    private static final class ContinentCodec implements SectionCodec<ContinentMap> {
        private final Gson gson;
        private ContinentMap cachedMap;
        private JsonElement cached;

        ContinentCodec(Gson gson) {
            this.gson = gson;
        }

        @Override
        public String sectionId() {
            return "continent";
        }

        @Override
        public int currentVersion() {
            return 1;
        }

        @Override
        public synchronized JsonElement encode(ContinentMap map) {
            if (map != cachedMap) {
                cached = gson.toJsonTree(ContinentData.of(map), ContinentData.class);
                cachedMap = map;
            }
            return cached;
        }

        @Override
        public ContinentMap decode(JsonElement data) {
            return parse(gson, data, ContinentData.class).toMap();
        }
    }

    private static <T> T parse(Gson gson, JsonElement data, Class<T> type) {
        try {
            return gson.fromJson(data, type);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /**
     * Fingerprints a campaign for determinism checks. Holdings only count once somebody who plays has some.
     *
     * @param snapshot snapshot
     * @return SHA-256 per section over its serialized bytes, in section order
     */
    public Map<String, String> fingerprint(Snapshot snapshot) {
        Map<String, String> out = new LinkedHashMap<>();
        for (SectionCodec<?> c : List.of(clock, continent, realms, lords, settlements, economy, diplomacy, chronicle, travel, war)) {
            out.put(c.sectionId(), hash(encode(c, snapshot.sections().get(c.sectionId()))));
        }
        if (snapshot.sections().get(holdings.sectionId()) instanceof Holdings h && !h.estates().isEmpty()) {
            out.put(holdings.sectionId(), hash(encode(holdings, h)));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static <T> JsonElement encode(SectionCodec<T> codec, Object value) {
        return codec.encode((T) value);
    }

    private static String hash(JsonElement json) {
        try {
            byte[] bytes = json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
