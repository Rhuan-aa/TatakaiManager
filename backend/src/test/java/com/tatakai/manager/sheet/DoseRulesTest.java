package com.tatakai.manager.sheet;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.DoseEntry;
import com.tatakai.manager.sheet.service.rules.DoseRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DoseRulesTest {

    @Test
    @DisplayName("§54 Dose repetida no dia dobra o Colateral; Analgésico devolve o Desgaste escondido no Repouso")
    void analgesicCollateral() {
        List<DoseEntry> d = DoseRules.take(List.of(), DoseRules.ANALGESICO, 2);
        assertThat(DoseRules.factor(d, DoseRules.ANALGESICO)).isEqualTo(2);
        assertThat(DoseRules.onRest(d)).isEqualTo(new DoseRules.RestEffect(2, 1, 0, 0, 0));
        d = DoseRules.take(d, DoseRules.ANALGESICO, 1);
        assertThat(d).hasSize(1);
        assertThat(DoseRules.onRest(d)).isEqualTo(new DoseRules.RestEffect(3, 3, 0, 0, 0));
    }

    @Test
    @DisplayName("§54 Calmante/Termogênico dão desvantagem na Iniciativa; Energético vale num combate só")
    void initiative() {
        assertThat(DoseRules.initiativeDisadvantage(List.of())).isFalse();
        assertThat(DoseRules.initiativeDisadvantage(DoseRules.take(null, DoseRules.TERMOGENICO, 0))).isTrue();
        List<DoseEntry> e = DoseRules.take(DoseRules.take(null, DoseRules.CALMANTE, 0), DoseRules.ENERGETICO, 0);
        assertThat(DoseRules.onRest(e)).isEqualTo(new DoseRules.RestEffect(0, 1, 1, 0, 0));
        assertThat(DoseRules.initiativeBonus(e)).isEqualTo(1);
        assertThat(DoseRules.initiativeBonus(DoseRules.spendEnergy(e))).isZero();
    }

    private static CharacterSheet sheet() {
        return CharacterSheet.builder().name("Aiko").physicalFatigue(3).build();
    }

    @Test
    @DisplayName("§55: item de Treino não funciona duas vezes no mesmo dia")
    void trainingItemOncePerDay() {
        for (String key : List.of(DoseRules.POMADA, DoseRules.TERMOGENICO)) {
            CharacterSheet s = sheet();
            DoseRules.apply(s, key);
            assertThatThrownBy(() -> DoseRules.apply(s, key)).hasMessageContaining("duas vezes");
            assertThat(DoseRules.count(s.getDoses(), key)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("§55: Anfetamina +2 Iniciativa e Adrenalina (soma com o Energético)")
    void amphetamine() {
        List<DoseEntry> d = DoseRules.take(null, DoseRules.ANFETAMINA, 0);
        assertThat(DoseRules.initiativeBonus(d)).isEqualTo(2);
        assertThat(DoseRules.startAdrenaline(d)).isEqualTo(2);
        assertThat(DoseRules.initiativeBonus(DoseRules.take(d, DoseRules.ENERGETICO, 0))).isEqualTo(3);
    }

    @Test
    @DisplayName("§55: Pré-Treino repetido piora o Repouso em 3 graus e cobra 3 de Desgaste Mental")
    void preWorkoutRest() {
        CharacterSheet s = sheet();
        DoseRules.apply(s, DoseRules.PRE_TREINO);
        String again = DoseRules.apply(s, DoseRules.PRE_TREINO);
        assertThat(again).contains("Colateral dobrado");
        assertThat(DoseRules.onRest(s.getDoses())).isEqualTo(new DoseRules.RestEffect(0, 0, 0, 3, 3));
    }
}
