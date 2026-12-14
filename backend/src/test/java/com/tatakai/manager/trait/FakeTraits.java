package com.tatakai.manager.trait;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.TraitPlugin;
import com.tatakai.manager.trait.service.TraitRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Plugins falsos para provar que o núcleo chama os encaixes (não testa traço nenhum). */
public final class FakeTraits {
    private FakeTraits() {}

    public interface Fake extends TraitPlugin {
        @Override default Coverage coverage() { return Coverage.AUTO; }
        @Override default String note() { return "nota " + key(); }
    }

    public static Fake plain(String key, String... grants) {
        return new Fake() {
            @Override public String key() { return key; }
            @Override public Set<String> grants() { return Set.of(grants); }
        };
    }

    public static TraitRegistry registry(TraitPlugin... plugins) {
        return new TraitRegistry(List.of(plugins));
    }

    public static CharacterSheet sheet(String... keys) {
        CharacterSheet s = CharacterSheet.builder().id(UUID.randomUUID()).build();
        s.setTraits(new ArrayList<>());
        for (String k : keys) give(s, k);
        return s;
    }

    public static void give(CharacterSheet s, String key) {
        s.getTraits().add(CharacterTrait.builder().id(UUID.randomUUID()).sheet(s).name("Traço " + key)
                .traitKey(key).build());
    }
}
