package com.tatakai.manager.trait;

import com.tatakai.manager.combat.service.rules.VitalRules;
import com.tatakai.manager.progression.service.rules.TrainingRules;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.progression.entity.RestQuality;

import org.junit.jupiter.api.Test;

import static com.tatakai.manager.trait.FakeTraits.sheet;
import static org.assertj.core.api.Assertions.assertThat;

class TraitCombatModsTest {

    @Test
    void adjustSpDescontoMinimo1() {
        assertThat(VitalRules.adjustSp(2, VitalRules.Tier.FLOW, false, 1)).isEqualTo(1);
        assertThat(VitalRules.adjustSp(3, VitalRules.Tier.NONE, true, 1)).isEqualTo(4);
        assertThat(VitalRules.adjustSp(1, VitalRules.Tier.FLOW, false, 0)).isZero();
    }

    @Test
    void repousoDadoEQualidade() {
        assertThat(TrainingRules.restDie(RestQuality.SIMPLE, 1)).isEqualTo(10);
        assertThat(TrainingRules.restDie(RestQuality.TREATED, 1)).isEqualTo(12);
        assertThat(TrainingRules.restQuality(RestQuality.PRECARIOUS, false, 1, false)).isEqualTo(RestQuality.SIMPLE);
        assertThat(TrainingRules.restQuality(RestQuality.COMFORTABLE, false, 1, false)).isEqualTo(RestQuality.COMFORTABLE);
        assertThat(TrainingRules.restQuality(RestQuality.SIMPLE, true, 1, false)).isEqualTo(RestQuality.TREATED);
        assertThat(TrainingRules.restQuality(RestQuality.PRECARIOUS, false, 0, true)).isEqualTo(RestQuality.TREATED);
    }

    @Test
    void pesoEPisoDeSp() {
        CharacterSheet s = sheet("T");
        s.setWeightKg(70);
        s.setCurrentSp(0);
        var neutral = TraitModsHooksTest.with(m -> {});
        var buffed = TraitModsHooksTest.with(m -> m.weightModBonus(1).spFloor(5));
        assertThat(buffed.weightMod(s)).isEqualTo(neutral.weightMod(s) + 1);
        assertThat(buffed.spendableSp(s)).isEqualTo(5);
    }
}
