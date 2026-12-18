package com.tatakai.manager.trait.service;

import com.tatakai.manager.catalog.entity.TraitDefinition;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.catalog.entity.TraitAcquisition;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Traços que outro traço concede (ex.: Físico Perfeito dá o efeito de 31 traços, sem os pontos). Além de valerem
 * pelo plugin, entram na ficha como linhas próprias, para o jogador ver e para pedidos de requisito.
 */
public final class TraitGrants {

    /** Marca, no estado da linha, o traço que veio de uma concessão (some junto com quem o concedeu). */
    public static final String MARK = "_granted";

    private TraitGrants() { }

    /** Acrescenta à ficha as linhas dos traços concedidos que ela ainda não tem, sem ganhos de construção. Devolve quantas. */
    public static int add(CharacterSheet s, TraitRegistry registry, List<TraitDefinition> catalog, TraitAcquisition how) {
        Set<String> have = new HashSet<>();
        s.getTraits().forEach(t -> { if (t.getTraitKey() != null) have.add(t.getTraitKey()); });
        int added = 0;
        for (CharacterTrait row : List.copyOf(s.getTraits())) {
            var plugin = row.getTraitKey() == null ? null : registry.find(row.getTraitKey()).orElse(null);
            if (plugin == null) continue;
            for (String key : plugin.grants()) {
                if (have.contains(key)) continue;
                TraitDefinition def = catalog.stream().filter(d -> key.equals(d.getKey())).findFirst().orElse(null);
                if (def == null) continue;
                s.getTraits().add(CharacterTrait.builder().sheet(s).traitId(def.getId()).traitKey(key)
                        .traitVersion(def.getVersion()).name(def.getName()).rarity(def.getRarity()).category(def.getCategory())
                        .description(def.getDescription()).acquiredIn(how).gainsApplied(false)
                        .state(new java.util.HashMap<>(java.util.Map.of(MARK, 1))).build());
                have.add(key);
                added++;
            }
        }
        return added;
    }

    /** Depois de tirar um traço: remove as linhas concedidas que nenhum traço restante concede mais. Devolve quantas. */
    public static int removeOrphans(CharacterSheet s, TraitRegistry registry) {
        Set<String> stillGranted = new HashSet<>();
        for (CharacterTrait row : s.getTraits()) {
            if (isGranted(row) || row.getTraitKey() == null) continue;
            registry.find(row.getTraitKey()).ifPresent(p -> stillGranted.addAll(p.grants()));
        }
        int before = s.getTraits().size();
        s.getTraits().removeIf(row -> isGranted(row) && !stillGranted.contains(row.getTraitKey()));
        return before - s.getTraits().size();
    }

    private static boolean isGranted(CharacterTrait row) {
        return row.getState() != null && row.getState().containsKey(MARK);
    }
}
