package com.talentatlas.data;

import com.talentatlas.TalentAtlas;
import com.talentatlas.i18n.Phrase;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Holds the authoritative, server-side dataset and owns the one authoring file:
 * config/talentatlas/talents.json
 */
public final class TalentDataManager {
    public static final String FOLDER = "talentatlas";
    public static final String FILE_NAME = "talents.json";
    public static final int MAX_JSON_CHARS = 4_000_000;
    public static final String EDITOR_PACK_NAME = "talentatlas_editor";

    private static volatile TalentDataset dataset = new TalentDataset();
    private static volatile List<Phrase> errors = List.of();
    private static volatile List<Phrase> warnings = List.of();

    private TalentDataManager() {
    }

    public static TalentDataset get() {
        return dataset;
    }

    public static List<Phrase> errors() {
        return errors;
    }

    public static List<Phrase> warnings() {
        return warnings;
    }
    private static volatile TalentDataset dataPackDataset = new TalentDataset();
    private static volatile List<Phrase> dataPackErrors = List.of();
    private static volatile List<Phrase> dataPackWarnings = List.of();

    public static Path filePath() {
        return FMLPaths.CONFIGDIR.get().resolve(FOLDER).resolve(FILE_NAME);
    }

    /** Loads the JSON file. A broken file never crashes the game; diagnostics are kept for the editor. */
    public static synchronized void load() {
        if (!dataPackDataset.trees.isEmpty() || !dataPackErrors.isEmpty()) {
            dataset = dataPackDataset;
            errors = dataPackErrors;
            warnings = dataPackWarnings;
            return;
        }
        Path path = filePath();
        if (!Files.exists(path)) {
            dataset = new TalentDataset();
            errors = List.of();
            warnings = List.of();
            TalentAtlas.LOGGER.info("[天赋星图] No talent dataset yet at {}. Players see an empty author-ready panel.", path);
            return;
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8);
            TalentDataset parsed = TalentJson.parse(text);
            TalentValidator.Validation validation = TalentValidator.validate(parsed, true);
            dataset = parsed;
            errors = List.copyOf(validation.errors);
            warnings = List.copyOf(validation.warnings);
            if (validation.ok()) {
                TalentAtlas.LOGGER.info("[天赋星图] Loaded {} talent tree(s), {} talent(s), {} warning(s) from {}",
                        parsed.trees.size(), parsed.totalTalents(), validation.warnings.size(), path);
            } else {
                TalentAtlas.LOGGER.error("[天赋星图] Loaded with {} error(s) and {} warning(s) from {}: {}",
                        validation.errors.size(), validation.warnings.size(), path, validation.summaryEnglish(8));
            }
            for (Phrase warning : validation.warnings) TalentAtlas.LOGGER.warn("[天赋星图] {}", warning.english());
        } catch (TalentFormatException e) {
            dataset = new TalentDataset();
            Phrase detail = new Phrase("无法读取 talents.json：%s", e.phrase);
            errors = List.of(detail);
            warnings = List.of();
            TalentAtlas.LOGGER.error("[天赋星图] Cannot parse {}: {}", path, e.phrase.english());
        } catch (IOException e) {
            dataset = new TalentDataset();
            Phrase detail = new Phrase("无法读取 talents.json：%s", String.valueOf(e.getMessage()));
            errors = List.of(detail);
            warnings = List.of();
            TalentAtlas.LOGGER.error("[天赋星图] Cannot read {}", path, e);
        }
    }

    /** Called by the data-pack reload listener. Data packs take priority over the legacy config file. */
    public static synchronized void acceptDataPack(TalentDataset parsed, List<Phrase> errs, List<Phrase> warns) {
        dataPackDataset = parsed == null ? new TalentDataset() : parsed;
        dataPackErrors = List.copyOf(errs == null ? List.of() : errs);
        dataPackWarnings = List.copyOf(warns == null ? List.of() : warns);
        load();
    }

    public static final class SaveResult {
        public final boolean ok;
        public final Phrase message;
        public final List<Phrase> errors;
        public final List<Phrase> warnings;

        public SaveResult(boolean ok, Phrase message, List<Phrase> errors, List<Phrase> warnings) {
            this.ok = ok;
            this.message = message;
            this.errors = errors;
            this.warnings = warnings;
        }
    }

    /**
     * Validates and writes the dataset produced by the in-game author editor.
     * The client is not trusted to bypass validation: everything is re-parsed and re-checked here.
     */
    public static synchronized SaveResult saveFromEditor(String json, MinecraftServer server) {
        if (json == null || json.isBlank()) {
            return new SaveResult(false, new Phrase("没有可保存的数据"), List.of(new Phrase("JSON 为空")), List.of());
        }
        if (json.length() > MAX_JSON_CHARS) {
            return new SaveResult(false, new Phrase("数据过大，拒绝保存"),
                    List.of(new Phrase("JSON 超过 %s 字符", MAX_JSON_CHARS)), List.of());
        }
        TalentDataset parsed;
        try {
            parsed = TalentJson.parse(json);
        } catch (TalentFormatException e) {
            return new SaveResult(false, new Phrase("保存失败：%s", e.phrase),
                    List.of(e.phrase), List.of());
        }
        TalentValidator.Validation validation = TalentValidator.validate(parsed, true);
        if (!validation.ok()) {
            return new SaveResult(false,
                    new Phrase("保存失败：有 %s 个错误需要先修正。第一个：%s", validation.errors.size(), validation.firstError()),
                    List.copyOf(validation.errors), List.copyOf(validation.warnings));
        }
        if (server == null) {
            Phrase detail = new Phrase("没有可用的服务端，无法写入数据包");
            return new SaveResult(false, detail, List.of(detail), List.of());
        }

        Path packRoot = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(EDITOR_PACK_NAME).normalize();
        Path dataRoot = packRoot.resolve("data").normalize();
        Set<Path> written = new HashSet<>();
        try {
            Files.createDirectories(dataRoot);
            Path meta = packRoot.resolve("pack.mcmeta");
            if (!Files.exists(meta)) {
                Files.writeString(meta,
                        "{\n  \"pack\": {\n    \"pack_format\": 15,\n    \"description\": \"Talent Atlas editor data\"\n  }\n}\n",
                        StandardCharsets.UTF_8);
            }
            for (TalentTree tree : parsed.trees) {
                ResourceLocation id = treeResourceId(tree.id);
                if (id == null) throw new IllegalArgumentException("非法天赋页 ID：" + tree.id);
                Path file = dataRoot.resolve(id.getNamespace()).resolve("talentatlas").resolve("trees")
                        .resolve(id.getPath() + ".json").normalize();
                if (!file.startsWith(dataRoot)) throw new IllegalArgumentException("非法天赋页路径：" + tree.id);
                Files.createDirectories(file.getParent());
                Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(tmp, TalentJson.treeFileToPrettyJson(tree) + "\n", StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException atomicUnsupported) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
                written.add(file);
            }
            // Drop tree files that were removed from the dataset, but only inside our own editor pack.
            try (Stream<Path> stream = Files.walk(dataRoot)) {
                List<Path> stale = new ArrayList<>();
                stream.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().endsWith(".json"))
                        .filter(p -> {
                            Path parent = p.getParent();
                            Path grand = parent == null ? null : parent.getParent();
                            return parent != null && "trees".equals(parent.getFileName().toString())
                                    && grand != null && "talentatlas".equals(grand.getFileName().toString());
                        })
                        .filter(p -> !written.contains(p.normalize()))
                        .forEach(stale::add);
                for (Path p : stale) Files.deleteIfExists(p);
            }
        } catch (IOException | RuntimeException e) {
            TalentAtlas.LOGGER.error("[天赋星图] Cannot save editor data pack under {}", packRoot, e);
            Phrase detail = new Phrase("写入数据包失败：%s", String.valueOf(e.getMessage()));
            return new SaveResult(false, detail, List.of(detail), List.of());
        }

        dataPackDataset = parsed;
        dataPackErrors = List.of();
        dataPackWarnings = List.copyOf(validation.warnings);
        dataset = parsed;
        errors = List.of();
        warnings = List.copyOf(validation.warnings);
        TalentAtlas.LOGGER.info("[天赋星图] Saved {} talent tree(s) and {} talent(s) to data pack {} ({} warning(s))",
                parsed.trees.size(), parsed.totalTalents(), packRoot, validation.warnings.size());

        Phrase message;
        if (validation.warnings.isEmpty()) {
            message = new Phrase("已保存 %s 个天赋页、%s 个天赋到数据包", parsed.trees.size(), parsed.totalTalents());
        } else {
            message = new Phrase("已保存 %s 个天赋页、%s 个天赋到数据包（%s 条警告）",
                    parsed.trees.size(), parsed.totalTalents(), validation.warnings.size());
        }
        return new SaveResult(true, message, List.of(), List.copyOf(validation.warnings));
    }

    private static ResourceLocation treeResourceId(String rawId) {
        String id = rawId == null ? "" : rawId.trim();
        if (id.isEmpty() || id.startsWith(":")) return null;
        if (!id.contains(":")) id = "talentatlas:" + id;
        return ResourceLocation.tryParse(id);
    }

    /** Rediscovers and enables the editor data pack, then reloads server resources. */
    public static void reloadDataPacks(MinecraftServer server) {
        PackRepository repo = server.getPackRepository();
        repo.reload();
        Set<String> selected = new LinkedHashSet<>(repo.getSelectedIds());
        String editorId = null;
        for (Pack pack : repo.getAvailablePacks()) {
            String id = pack.getId();
            if (id.equals("file/" + EDITOR_PACK_NAME) || id.endsWith("/" + EDITOR_PACK_NAME)) {
                editorId = id;
                break;
            }
        }
        if (editorId != null) selected.add(editorId);
        repo.setSelected(selected);
        server.reloadResources(selected);
    }

    public static String datasetJson() {
        return TalentJson.toJson(dataset);
    }

    /** Forces a reload; used by /talentatlas reload. */
    public static synchronized void reload() {
        load();
    }

    public static List<Phrase> diagnostics() {
        List<Phrase> out = new ArrayList<>();
        out.addAll(errors);
        out.addAll(warnings);
        return out;
    }
}
