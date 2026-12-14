package com.tatakai.manager.sheet;

import com.tatakai.manager.progression.entity.RestQuality;
import com.tatakai.manager.progression.entity.TrainingVenue;
import com.tatakai.manager.progression.service.rules.TrainingRules;
import com.tatakai.manager.sheet.entity.BombState;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.FatigueBand;
import com.tatakai.manager.sheet.service.rules.BombRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BombRulesTest {

    @Test
    @DisplayName("§55: ficha antiga sem bombas vira estado vazio, sem NPE")
    void ofNullCreatesEmpty() {
        CharacterSheet s = CharacterSheet.builder().name("Aiko").build();
        assertThat(BombRules.of(s).getPressure()).isZero();
        assertThat(BombRules.of(s).getCycles()).isEmpty();
        assertThat(s.getBombs()).isNotNull();
    }

    @Test
    @DisplayName("§55: desvantagem, queda semanal, Hormônio e Coração Forçado")
    void numbers() {
        assertThat(BombRules.disadvantage(2, false, false)).isTrue();
        assertThat(BombRules.disadvantage(1, true, false)).isTrue();
        assertThat(BombRules.disadvantage(1, false, true)).isTrue();
        assertThat(BombRules.disadvantage(1, false, false)).isFalse();
        assertThat(BombRules.decay(7)).isEqualTo(4);
        assertThat(BombRules.decay(6)).isEqualTo(2);
        assertThat(BombRules.growthGain(0)).isEqualTo(3);
        assertThat(BombRules.growthGain(8)).isEqualTo(1);
        assertThat(BombRules.growthGain(9)).isZero();
        assertThat(BombRules.forcedHeart(8)).isEqualTo(7);
        assertThat(BombRules.forcedHeart(40)).isEqualTo(10);
    }

    @Test
    @DisplayName("§55: Repouso piora por grau (mín. Precário) e a Insônia limita a Simples")
    void restQuality() {
        assertThat(BombRules.restQuality(RestQuality.TREATED, 1, false)).isEqualTo(RestQuality.COMFORTABLE);
        assertThat(BombRules.restQuality(RestQuality.TREATED, 5, false)).isEqualTo(RestQuality.PRECARIOUS);
        assertThat(BombRules.restQuality(RestQuality.TREATED, 0, true)).isEqualTo(RestQuality.SIMPLE);
        assertThat(BombRules.restQuality(RestQuality.PRECARIOUS, 0, true)).isEqualTo(RestQuality.PRECARIOUS);
    }

    @Test
    @DisplayName("§55: tabelas de Consequência e Sequela; alvos de cada Ciclo")
    void tables() {
        assertThat(java.util.stream.IntStream.rangeClosed(1, 6).mapToObj(BombRules::consequence)).containsExactly(
                "PAVIO_CURTO", "INSONIA", "DISTENSAO", "CORACAO_FORCADO", "DEPENDENCIA", "SEQUELA");
        assertThat(java.util.stream.IntStream.rangeClosed(1, 6).mapToObj(BombRules::sequel)).containsExactly(
                "TENDAO", "TENDAO", "FIGADO", "FIGADO", "CORACAO_ESPESSO", "CORACAO_ESPESSO");
        assertThat(BombRules.cycleTargets(cycle("CICLO_LEVE", "DEX"))).containsExactly("DEX");
        assertThat(BombRules.cycleTargets(cycle("CICLO_PESADO", null))).isEqualTo(Set.of("STR", "CON", "HP"));
        assertThat(BombRules.cycleTargets(cycle("BOMBA_VETERINARIO", null))).isEqualTo(Set.of("STR", "CON", "HP"));
        assertThat(BombRules.cycleTargets(cycle("SANGUE_TURBINADO", null))).containsExactly("SP");
        assertThat(BombRules.cycleTargets(cycle("QUEIMADOR", null))).containsExactly("DEX");
        assertThat(BombRules.cycleTargets(cycle("HORMONIO", "STR"))).isEmpty();
    }

    @Test
    @DisplayName("§55: Teto Semanal de 4 Plenos por alvo, com Ciclo e Abstinência (mín. 1)")
    void weeklyCap() {
        assertThat(TrainingRules.fullLimit(TrainingVenue.COMMON_GYM, false, FatigueBand.RESTED, 1)).isEqualTo(4);
        assertThat(TrainingRules.fullLimit(TrainingVenue.HIGH_PERFORMANCE, false, FatigueBand.RESTED, 1)).isEqualTo(4);
        assertThat(TrainingRules.fullLimit(TrainingVenue.FIELD, false, FatigueBand.RESTED, -1)).isEqualTo(1);
    }

    private static BombState.Cycle cycle(String key, String choice) {
        return BombState.Cycle.builder().key(key).choice(choice).build();
    }
}
