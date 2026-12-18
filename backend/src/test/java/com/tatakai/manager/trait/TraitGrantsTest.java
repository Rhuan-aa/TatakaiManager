package com.tatakai.manager.trait;

import com.tatakai.manager.catalog.entity.TraitAcquisition;
import com.tatakai.manager.catalog.entity.TraitDefinition;
import com.tatakai.manager.catalog.entity.TraitRarity;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.trait.service.TraitGrants;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Traços concedidos por outro traço (ex.: Físico Perfeito)")
class TraitGrantsTest {

    private static TraitDefinition def(String key, String name) {
        return TraitDefinition.builder().id(UUID.randomUUID()).key(key).name(name).rarity(TraitRarity.COMMON).version(1).build();
    }

    @Test
    @DisplayName("entram na ficha como linhas próprias, sem ganhos, uma vez só, sem duplicar o que a ficha já tem")
    void addsGrantedRowsOnce() {
        var registry = FakeTraits.registry(FakeTraits.plain("DONO", "A", "B"), FakeTraits.plain("A"), FakeTraits.plain("B"));
        var sheet = CharacterSheet.builder().traits(new ArrayList<>()).build();
        sheet.getTraits().add(CharacterTrait.builder().sheet(sheet).traitKey("DONO").name("Dono").build());
        sheet.getTraits().add(CharacterTrait.builder().sheet(sheet).traitKey("B").name("B já tinha").build());
        List<TraitDefinition> catalog = List.of(def("A", "Alfa"), def("B", "Beta"), def("C", "Ceta"));

        assertThat(TraitGrants.add(sheet, registry, catalog, TraitAcquisition.INITIAL_BUILD)).isEqualTo(1);
        assertThat(sheet.getTraits()).extracting(CharacterTrait::getName).containsExactly("Dono", "B já tinha", "Alfa");
        assertThat(sheet.getTraits().get(2).isGainsApplied()).isFalse();
        assertThat(sheet.getTraits().get(2).getBuildGains()).isNull();
        assertThat(TraitGrants.add(sheet, registry, catalog, TraitAcquisition.INITIAL_BUILD)).isZero();
    }

    @Test
    @DisplayName("tirar o dono remove os concedidos; os que a ficha já tinha por conta própria ficam")
    void removingOwnerRemovesGranted() {
        var registry = FakeTraits.registry(FakeTraits.plain("DONO", "A", "B"), FakeTraits.plain("A"), FakeTraits.plain("B"));
        var sheet = CharacterSheet.builder().traits(new ArrayList<>()).build();
        var owner = CharacterTrait.builder().sheet(sheet).traitKey("DONO").name("Dono").build();
        sheet.getTraits().add(owner);
        sheet.getTraits().add(CharacterTrait.builder().sheet(sheet).traitKey("B").name("B próprio").build());
        TraitGrants.add(sheet, registry, List.of(def("A", "Alfa"), def("B", "Beta")), TraitAcquisition.INITIAL_BUILD);
        assertThat(sheet.getTraits()).hasSize(3);

        sheet.getTraits().remove(owner);
        assertThat(TraitGrants.removeOrphans(sheet, registry)).isEqualTo(1);
        assertThat(sheet.getTraits()).extracting(CharacterTrait::getName).containsExactly("B próprio");
    }
}
