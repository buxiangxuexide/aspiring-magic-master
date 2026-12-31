package com.talentatlas.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A raw, forward-compatible effect object. {@code type} selects the handler;
 * the remaining fields live in {@link #raw}. Unknown effects are ignored at runtime.
 */
public final class TalentEffect {
    public static final String ATTRIBUTE = "attribute";
    public static final String SPELL = "spell";
    public static final String TAG = "tag";
    public static final String COMMAND = "command";

    public final String type;
    public final JsonObject raw;

    public TalentEffect(String type, JsonObject raw) {
        this.type = type;
        this.raw = raw;
    }

    public boolean is(String t) {
        return type != null && type.equals(t);
    }

    public String str(String key) {
        JsonElement e = raw.get(key);
        if (e != null && e.isJsonPrimitive()) {
            try {
                return e.getAsString();
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    public String str(String key, String fallback) {
        String s = str(key);
        return s == null ? fallback : s;
    }

    public Double number(String key) {
        JsonElement e = raw.get(key);
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            try {
                return e.getAsDouble();
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    public double number(String key, double fallback) {
        Double d = number(key);
        return d == null ? fallback : d;
    }

    public TalentEffect copy() {
        return new TalentEffect(type, raw.deepCopy());
    }
}
