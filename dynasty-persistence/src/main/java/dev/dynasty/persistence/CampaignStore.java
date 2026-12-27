package dev.dynasty.persistence;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Generation-based campaign store rooted at {@code <world>/dynasty/}.
 *
 * <pre>
 * dynasty/
 *   CURRENT                      name of the newest committed generation
 *   generations/
 *     gen-000000000042/
 *       kingdoms.json.gz         one file per section
 *       ...
 *       manifest.json            written last; lists every section with SHA-256
 * </pre>
 *
 * <p>Not thread-safe; callers serialise saves (the save thread owns the store).
 */
public final class CampaignStore {
    /** Manifest format version (the store layout itself, not section schemas). */
    public static final int FORMAT_VERSION = 1;
    /** Default number of generations kept as rolling backups. */
    public static final int DEFAULT_KEEP = 5;

    private static final String CURRENT = "CURRENT";
    private static final String MANIFEST = "manifest.json";
    private static final Pattern GEN = Pattern.compile("gen-(\\d{12})");
    private static final Pattern SECTION_ID = Pattern.compile("[a-z0-9_]{1,64}");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final Path root;
    private final Path generations;
    private final int keep;

    /**
     * @param root the {@code dynasty/} directory
     * @param keep generations to keep, &gt;= 2
     */
    public CampaignStore(Path root, int keep) {
        this.root = Objects.requireNonNull(root);
        this.generations = root.resolve("generations");
        if (keep < 2) {
            throw new IllegalArgumentException("keep must be >= 2 so a fallback always exists");
        }
        this.keep = keep;
    }

    /** @param root the {@code dynasty/} directory */
    public CampaignStore(Path root) {
        this(root, DEFAULT_KEEP);
    }

    /**
     * Writes a new generation and makes it current.
     *
     * @param gameVersion DYNASTY version string
     * @param sections sections to write
     * @return the new generation number
     * @throws IOException on IO failure; the previous generation remains current
     */
    public long save(String gameVersion, Map<String, SectionData> sections) throws IOException {
        Objects.requireNonNull(gameVersion);
        if (sections.isEmpty()) {
            throw new IllegalArgumentException("Nothing to save");
        }
        sections.keySet().forEach(CampaignStore::checkSectionId);
        Files.createDirectories(generations);
        cleanupUncommitted();

        long gen = listGenerations().stream().mapToLong(Long::longValue).max().orElse(0L) + 1;
        Path dir = generations.resolve(genName(gen));
        Files.createDirectory(dir);

        JsonObject entries = new JsonObject();
        for (Map.Entry<String, SectionData> e : new TreeMap<>(sections).entrySet()) {
            JsonObject wrapper = new JsonObject();
            wrapper.addProperty("schemaVersion", e.getValue().schemaVersion());
            wrapper.add("data", e.getValue().data());
            byte[] bytes = gzip(GSON.toJson(wrapper).getBytes(StandardCharsets.UTF_8));
            String file = e.getKey() + ".json.gz";
            AtomicFiles.write(dir.resolve(file), bytes);

            JsonObject entry = new JsonObject();
            entry.addProperty("file", file);
            entry.addProperty("schemaVersion", e.getValue().schemaVersion());
            entry.addProperty("sha256", sha256(bytes));
            entry.addProperty("bytes", bytes.length);
            entries.add(e.getKey(), entry);
        }

        JsonObject manifest = new JsonObject();
        manifest.addProperty("format", FORMAT_VERSION);
        manifest.addProperty("generation", gen);
        manifest.addProperty("gameVersion", gameVersion);
        manifest.addProperty("savedAtEpochMillis", System.currentTimeMillis());
        manifest.add("sections", entries);
        AtomicFiles.write(dir.resolve(MANIFEST), GSON.toJson(manifest).getBytes(StandardCharsets.UTF_8));

        AtomicFiles.write(root.resolve(CURRENT), genName(gen).getBytes(StandardCharsets.UTF_8));
        prune(gen);
        return gen;
    }

    /**
     * Loads the newest valid generation, preferring the one named by {@code CURRENT}.
     *
     * @return the loaded data
     * @throws NoValidSaveException if nothing valid exists
     * @throws IOException if the store cannot be listed
     */
    public LoadResult load() throws IOException, NoValidSaveException {
        List<String> problems = new ArrayList<>();
        List<Long> candidates = new ArrayList<>(listGenerations());
        candidates.sort(Comparator.reverseOrder());

        Optional<Long> current = readCurrent();
        if (current.isPresent() && candidates.remove(current.get())) {
            candidates.addFirst(current.get());
        } else if (current.isEmpty() && !candidates.isEmpty()) {
            problems.add("CURRENT pointer missing or unreadable");
        }

        for (long gen : candidates) {
            try {
                return read(gen, problems);
            } catch (CorruptGenerationException e) {
                problems.add(genName(gen) + ": " + e.getMessage());
            }
        }
        throw new NoValidSaveException(problems.isEmpty() ? List.of("no generations on disk") : problems);
    }

    /** @return whether any generation directory exists */
    public boolean exists() throws IOException {
        return !listGenerations().isEmpty();
    }

    private LoadResult read(long gen, List<String> problems) throws CorruptGenerationException, IOException {
        Path dir = generations.resolve(genName(gen));
        JsonObject manifest;
        try {
            manifest = JsonParser.parseString(Files.readString(dir.resolve(MANIFEST))).getAsJsonObject();
        } catch (NoSuchFileException e) {
            throw new CorruptGenerationException("manifest missing (save was interrupted)");
        } catch (JsonParseException | IllegalStateException | CharacterCodingException e) {
            throw new CorruptGenerationException("manifest unreadable: " + e.getMessage());
        }
        try {
            int format = manifest.get("format").getAsInt();
            if (format > FORMAT_VERSION) {
                throw new CorruptGenerationException("store format v" + format + " is newer than supported v" + FORMAT_VERSION);
            }
            Map<String, SectionData> out = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> e : manifest.getAsJsonObject("sections").entrySet()) {
                JsonObject entry = e.getValue().getAsJsonObject();
                byte[] bytes;
                try {
                    bytes = Files.readAllBytes(dir.resolve(entry.get("file").getAsString()));
                } catch (NoSuchFileException ex) {
                    throw new CorruptGenerationException("section '" + e.getKey() + "' file missing");
                }
                if (!sha256(bytes).equals(entry.get("sha256").getAsString())) {
                    throw new CorruptGenerationException("section '" + e.getKey() + "' checksum mismatch");
                }
                JsonObject wrapper = JsonParser.parseString(new String(gunzip(bytes), StandardCharsets.UTF_8)).getAsJsonObject();
                out.put(e.getKey(), new SectionData(wrapper.get("schemaVersion").getAsInt(), wrapper.get("data")));
            }
            return new LoadResult(gen, manifest.get("gameVersion").getAsString(), out, problems);
        } catch (RuntimeException e) {
            throw new CorruptGenerationException("malformed: " + e);
        }
    }

    private Optional<Long> readCurrent() {
        try {
            Matcher m = GEN.matcher(Files.readString(root.resolve(CURRENT), StandardCharsets.UTF_8).trim());
            return m.matches() ? Optional.of(Long.parseLong(m.group(1))) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private List<Long> listGenerations() throws IOException {
        List<Long> out = new ArrayList<>();
        if (!Files.isDirectory(generations)) {
            return out;
        }
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(generations)) {
            for (Path p : ds) {
                Matcher m = GEN.matcher(p.getFileName().toString());
                if (m.matches() && Files.isDirectory(p)) {
                    out.add(Long.parseLong(m.group(1)));
                }
            }
        }
        return out;
    }

    /** Removes generation directories that never got a manifest (interrupted saves). */
    private void cleanupUncommitted() throws IOException {
        for (long gen : listGenerations()) {
            Path dir = generations.resolve(genName(gen));
            if (!Files.exists(dir.resolve(MANIFEST))) {
                deleteRecursively(dir);
            }
        }
    }

    private void prune(long newest) throws IOException {
        List<Long> gens = new ArrayList<>(listGenerations());
        gens.sort(Comparator.reverseOrder());
        for (int i = keep; i < gens.size(); i++) {
            if (gens.get(i) != newest) {
                deleteRecursively(generations.resolve(genName(gens.get(i))));
            }
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
    }

    static String genName(long gen) {
        return "gen-%012d".formatted(gen);
    }

    private static void checkSectionId(String id) {
        if (!SECTION_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid section id: '" + id + "'");
        }
    }

    private static byte[] gzip(byte[] in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(in.length / 4 + 64);
        try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(in);
        }
        return bos.toByteArray();
    }

    private static byte[] gunzip(byte[] in) {
        try (InputStream gz = new GZIPInputStream(new ByteArrayInputStream(in))) {
            return gz.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static final class CorruptGenerationException extends Exception {
        private static final long serialVersionUID = 1L;

        CorruptGenerationException(String message) {
            super(message);
        }
    }
}
