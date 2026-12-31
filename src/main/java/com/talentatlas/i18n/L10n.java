package com.talentatlas.i18n;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Small localization helper for the custom-drawn UI.
 *
 * Source text uses Chinese templates as keys (also used directly as the zh_cn fallback).
 * en_us.json maps each template to English, so the game language decides what players see.
 * Command feedback uses vanilla translatable components instead (resolved by each client).
 */
public final class L10n {
    private static volatile Map<String, String> englishMap;

    private L10n() {
    }

    /** Client display: resolve through Minecraft's currently selected language (with en_us fallback). */
    public static String tr(String key, Object... args) {
        String pattern = Language.getInstance().getOrDefault(key, key);
        return format(pattern, args);
    }

    /** English text for logs and server-only messages, independent of the client's language. */
    public static String en(String key, Object... args) {
        Map<String, String> map = englishMap;
        if (map == null) {
            synchronized (L10n.class) {
                map = englishMap;
                if (map == null) map = englishMap = loadEnglish();
            }
        }
        String pattern = map.getOrDefault(key, key);
        return format(pattern, args);
    }

    public static MutableComponent component(String key, Object... args) {
        return Component.translatable(key, args);
    }

    private static String format(String pattern, Object... args) {
        if (pattern == null) return "";
        if (args == null || args.length == 0) return pattern;
        try {
            return String.format(pattern, args);
        } catch (RuntimeException e) {
            return pattern;
        }
    }

    private static Map<String, String> loadEnglish() {
        Map<String, String> out = new HashMap<>();
        try (InputStream in = L10n.class.getResourceAsStream("/assets/talentatlas/lang/en_us.json")) {
            if (in == null) return out;
            JsonElement root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            if (!root.isJsonObject()) return out;
            JsonObject obj = root.getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsString());
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
