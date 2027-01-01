package com.talentatlas.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.talentatlas.TalentAtlas;
import com.talentatlas.i18n.Phrase;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Loads talent trees from every data pack: data/<namespace>/talentatlas/trees/<path>.json */
public final class TalentReloadListener extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "talentatlas/trees";
    private static final Gson GSON = new GsonBuilder().setLenient().create();

    public TalentReloadListener() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        TalentDataset dataset = new TalentDataset();
        List<Phrase> errors = new ArrayList<>();
        List<Phrase> warnings = new ArrayList<>();
        int loaded = 0;
        for (Map.Entry<ResourceLocation, JsonElement> entry : resources.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                dataset.trees.add(TalentJson.parseTreeFile(entry.getValue(), id));
                loaded++;
            } catch (TalentFormatException e) {
                errors.add(new Phrase("数据包天赋页 %s 无法读取：%s", id, e.phrase));
            } catch (RuntimeException e) {
                errors.add(new Phrase("数据包天赋页 %s 无法读取：%s", id, String.valueOf(e.getMessage())));
            }
        }
        if (loaded > 0 || !errors.isEmpty()) {
            TalentValidator.Validation validation = TalentValidator.validate(dataset, true);
            errors.addAll(validation.errors);
            warnings.addAll(validation.warnings);
            for (Phrase warning : warnings) TalentAtlas.LOGGER.warn("[天赋星图] {}", warning.english());
        }
        TalentAtlas.LOGGER.info("[天赋星图] Data pack load: {} tree(s) from {} file(s), {} error(s)",
                loaded, resources.size(), errors.size());
        for (Phrase error : errors) TalentAtlas.LOGGER.error("[天赋星图] {}", error.english());
        TalentDataManager.acceptDataPack(dataset, errors, warnings);
    }
}