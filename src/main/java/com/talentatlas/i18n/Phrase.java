package com.talentatlas.i18n;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A network-safe localizable sentence: a template key plus (possibly nested) arguments.
 * The same sentence is resolved independently on each receiver using its own game language.
 */
public final class Phrase {
    public final String key;
    public final List<Object> args;

    public Phrase(String key, Object... args) {
        this.key = key == null ? "" : key;
        List<Object> list = new ArrayList<>(args == null ? 0 : args.length);
        if (args != null) {
            for (Object a : args) {
                if (a instanceof Phrase p) list.add(p);
                else if (a != null) list.add(String.valueOf(a));
            }
        }
        this.args = Collections.unmodifiableList(list);
    }

    public static Phrase of(String key, Object... args) {
        return new Phrase(key, args);
    }

    /** Resolves using the local client's selected language. */
    public String resolve() {
        Object[] converted = new Object[args.size()];
        for (int i = 0; i < args.size(); i++) {
            Object a = args.get(i);
            converted[i] = a instanceof Phrase p ? p.resolve() : a;
        }
        return L10n.tr(key, converted);
    }

    /** Resolves using the bundled English catalog (for server logs). */
    public String english() {
        Object[] converted = new Object[args.size()];
        for (int i = 0; i < args.size(); i++) {
            Object a = args.get(i);
            converted[i] = a instanceof Phrase p ? p.english() : a;
        }
        return L10n.en(key, converted);
    }

    /** Translation component for vanilla chat / command feedback. */
    public MutableComponent component() {
        Object[] converted = new Object[args.size()];
        for (int i = 0; i < args.size(); i++) {
            Object a = args.get(i);
            converted[i] = a instanceof Phrase p ? p.component() : a;
        }
        return L10n.component(key, converted);
    }

    public static Phrase read(FriendlyByteBuf buf) {
        String key = buf.readUtf(8000);
        int n = buf.readVarInt();
        Object[] args = new Object[n];
        for (int i = 0; i < n; i++) {
            int type = buf.readUnsignedByte();
            args[i] = type == 1 ? read(buf) : buf.readUtf(8000);
        }
        return new Phrase(key, args);
    }

    public static void write(FriendlyByteBuf buf, Phrase phrase) {
        buf.writeUtf(phrase.key, 8000);
        buf.writeVarInt(phrase.args.size());
        for (Object a : phrase.args) {
            if (a instanceof Phrase p) {
                buf.writeByte(1);
                write(buf, p);
            } else {
                buf.writeByte(0);
                buf.writeUtf(String.valueOf(a), 8000);
            }
        }
    }

    public static ListTag toNbt(List<Phrase> phrases) {
        ListTag list = new ListTag();
        for (Phrase p : phrases) {
            CompoundTag tag = new CompoundTag();
            tag.putString("key", p.key);
            tag.put("args", argsToNbt(p));
            list.add(tag);
        }
        return list;
    }

    private static ListTag argsToNbt(Phrase p) {
        ListTag list = new ListTag();
        for (Object a : p.args) {
            if (a instanceof Phrase nested) {
                CompoundTag t = new CompoundTag();
                t.putByte("kind", (byte) 1);
                t.putString("key", nested.key);
                t.put("args", argsToNbt(nested));
                list.add(t);
            } else {
                CompoundTag t = new CompoundTag();
                t.putByte("kind", (byte) 0);
                t.putString("value", String.valueOf(a));
                list.add(t);
            }
        }
        return list;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Phrase other)) return false;
        return Objects.equals(key, other.key) && Objects.equals(args, other.args);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, args);
    }

    @Override
    public String toString() {
        return "Phrase[" + key + "]";
    }
}
