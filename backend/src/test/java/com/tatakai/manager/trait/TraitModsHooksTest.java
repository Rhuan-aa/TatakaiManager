package com.tatakai.manager.trait;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.entity.DoseEntry;
import com.tatakai.manager.sheet.service.rules.DoseRules;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.service.TraitRegistry;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static com.tatakai.manager.trait.FakeTraits.registry;
import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;

public class TraitModsHooksTest {

    public static TraitRegistry with(Consumer<TraitMods.Builder> mods) {
        return registry(new FakeTraits.Fake() {
            public String key() { return "T"; }
            public void mods(TraitMods.Builder m, CharacterSheet s) { mods.accept(m); }
        });
    }

    @Test
    void cargaComFator() {
        CharacterSheet s = sheet("T");
        s.setStr(10);
        assertThat(with(m -> m.carryFactor(2)).carryKg(s)).isEqualTo(2 * SheetRules.carryKg(s));
    }

    @Test
    void faixaDeDesgasteAdiada() {
        CharacterSheet s = sheet("T");
        s.setPhysicalFatigue(4);
        s.setMentalFatigue(0);
        TraitRegistry r = with(m -> m.physicalBandShift(1).mentalBandShift(1));
        assertThat(r.fatiguePoints(s, false)).isEqualTo(3);
        assertThat(r.fatiguePoints(s, true)).isZero();
    }

    @Test
    void ambidestroPorTraco() {
        CharacterSheet s = sheet("T");
        s.setDominance(Dominance.RIGHT);
        assertThat(with(m -> {}).ambidextrous(s)).isFalse();
        assertThat(with(m -> m.ambidextrous(true)).ambidextrous(s)).isTrue();
    }

    @Test
    void colateralIgnoradoForaDeBomba() {
        List<DoseEntry> doses = List.of(new DoseEntry(DoseRules.ENERGETICO, 2, 0, false));
        assertThat(DoseRules.onRest(doses, false).collateral()).isEqualTo(3);
        assertThat(DoseRules.onRest(doses, true).collateral()).isZero();
        CharacterSheet s = sheet("T");
        DoseRules.apply(s, DoseRules.TERMOGENICO, with(m -> m.noNonBombCollateral(true)).mods(s));
        assertThat(s.getMentalFatigue()).isZero();
    }
}
