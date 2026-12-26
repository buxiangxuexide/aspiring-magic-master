package com.irontalents.data;

import com.irontalents.IronTalents;
import com.irontalents.i18n.Phrase;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Holds the authoritative, server-side dataset and owns the one authoring file:
 * config/irontalents/talents.json
 */
public final class TalentDataManager {
    public static final String FOLDER = "irontalents";
    public static final String FILE_NAME = "talents.json";
    public static final int MAX_JSON_CHARS = 4_000_000;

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

    public static Path filePath() {
        return FMLPaths.CONFIGDIR.get().resolve(FOLDER).resolve(FILE_NAME);
    }

    /** Loads the JSON file. A broken file never crashes the game; diagnostics are kept for the editor. */
    public static synchronized void load() {
        Path path = filePath();
        if (!Files.exists(path)) {
            dataset = new TalentDataset();
            errors = List.of();
            warnings = List.of();
            IronTalents.LOGGER.info("[憧憬成为魔法大师] No talent dataset yet at {}. Players see an empty author-ready panel.", path);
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
                IronTalents.LOGGER.info("[憧憬成为魔法大师] Loaded {} talent tree(s), {} talent(s), {} warning(s) from {}",
                        parsed.trees.size(), parsed.totalTalents(), validation.warnings.size(), path);
            } else {
                IronTalents.LOGGER.error("[憧憬成为魔法大师] Loaded with {} error(s) and {} warning(s) from {}: {}",
                        validation.errors.size(), validation.warnings.size(), path, validation.summaryEnglish(8));
            }
            for (Phrase warning : validation.warnings) IronTalents.LOGGER.warn("[憧憬成为魔法大师] {}", warning.english());
        } catch (TalentFormatException e) {
            dataset = new TalentDataset();
            Phrase detail = new Phrase("无法读取 talents.json：%s", e.phrase);
            errors = List.of(detail);
            warnings = List.of();
            IronTalents.LOGGER.error("[憧憬成为魔法大师] Cannot parse {}: {}", path, e.phrase.english());
        } catch (IOException e) {
            dataset = new TalentDataset();
            Phrase detail = new Phrase("无法读取 talents.json：%s", String.valueOf(e.getMessage()));
            errors = List.of(detail);
            warnings = List.of();
            IronTalents.LOGGER.error("[憧憬成为魔法大师] Cannot read {}", path, e);
        }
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
    public static synchronized SaveResult saveFromEditor(String json) {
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

        Path path = filePath();
        Path tmp = path.resolveSibling(FILE_NAME + ".tmp");
        try {
            Files.createDirectories(path.getParent());
            // Keep the last working copy as a one-generation backup for hand-edited data.
            if (Files.exists(path)) {
                try {
                    Files.copy(path, path.resolveSibling(FILE_NAME + ".bak"), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException ignored) {
                    // A failed backup must not block saving a valid dataset.
                }
            }
            Files.writeString(tmp, TalentJson.toPrettyJson(parsed), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            IronTalents.LOGGER.error("[憧憬成为魔法大师] Cannot save {}", path, e);
            Phrase detail = new Phrase("写入文件失败：%s", String.valueOf(e.getMessage()));
            return new SaveResult(false, detail, List.of(detail), List.of());
        }

        dataset = parsed;
        errors = List.of();
        warnings = List.copyOf(validation.warnings);
        IronTalents.LOGGER.info("[憧憬成为魔法大师] Saved {} talent tree(s) and {} talent(s) to {} ({} warning(s))",
                parsed.trees.size(), parsed.totalTalents(), path, validation.warnings.size());

        Phrase message;
        if (validation.warnings.isEmpty()) {
            message = new Phrase("已保存 %s 个天赋页、%s 个天赋", parsed.trees.size(), parsed.totalTalents());
        } else {
            message = new Phrase("已保存 %s 个天赋页、%s 个天赋（%s 条警告）",
                    parsed.trees.size(), parsed.totalTalents(), validation.warnings.size());
        }
        return new SaveResult(true, message, List.of(), List.copyOf(validation.warnings));
    }

    public static String datasetJson() {
        return TalentJson.toJson(dataset);
    }

    /** Forces a reload; used by /irontalents reload. */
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
