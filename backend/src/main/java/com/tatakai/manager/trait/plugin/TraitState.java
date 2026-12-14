package com.tatakai.manager.trait.plugin;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.CharacterTrait;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Estado inteiro de um plugin. Toda escrita troca o mapa (jsonb não vê mutação em lugar). */
public final class TraitState {
    private final Supplier<Map<String, Integer>> read;
    private final Consumer<Map<String, Integer>> write;
    private final String prefix;

    private TraitState(Supplier<Map<String, Integer>> read, Consumer<Map<String, Integer>> write, String prefix) {
        this.read = read;
        this.write = write;
        this.prefix = prefix;
    }

    public static TraitState ofParticipant(EncounterParticipant p, String prefix) {
        return new TraitState(p::getTraitState, p::setTraitState, prefix);
    }

    public static TraitState ofTrait(CharacterTrait t, String prefix) {
        return new TraitState(t::getState, t::setState, prefix);
    }

    /** Estado que não persiste (ficha sem participante, traço ausente). */
    public static TraitState detached() {
        Map<String, Integer>[] box = newBox();
        return new TraitState(() -> box[0], m -> box[0] = m, "");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Integer>[] newBox() {
        return new Map[]{new HashMap<String, Integer>()};
    }

    public int get(String k) {
        Map<String, Integer> m = read.get();
        return m == null ? 0 : m.getOrDefault(prefix + k, 0);
    }

    public void put(String k, int v) {
        Map<String, Integer> m = copy();
        m.put(prefix + k, v);
        write.accept(m);
    }

    public void add(String k, int delta) {
        put(k, get(k) + delta);
    }

    public void remove(String k) {
        Map<String, Integer> m = copy();
        m.remove(prefix + k);
        write.accept(m);
    }

    /** Só as chaves deste plugin, sem o prefixo. */
    public Map<String, Integer> view() {
        Map<String, Integer> out = new HashMap<>();
        copy().forEach((k, v) -> {
            if (k.startsWith(prefix)) out.put(k.substring(prefix.length()), v);
        });
        return out;
    }

    private Map<String, Integer> copy() {
        Map<String, Integer> m = read.get();
        return m == null ? new HashMap<>() : new HashMap<>(m);
    }
}
