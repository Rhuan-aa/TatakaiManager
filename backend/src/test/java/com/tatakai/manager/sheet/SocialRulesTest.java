package com.tatakai.manager.sheet;

import com.tatakai.manager.sheet.entity.FameLevel;
import com.tatakai.manager.sheet.service.rules.SocialRules;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SocialRulesTest {

    @Test
    @DisplayName("Fama: modificador do livro (+0, +1, +2, +3, +5) somado ao ajuste")
    void fameModifier() {
        assertThat(FameLevel.UNKNOWN.modifier()).isZero();
        assertThat(FameLevel.LOCAL.modifier()).isEqualTo(1);
        assertThat(FameLevel.REGIONAL.modifier()).isEqualTo(2);
        assertThat(FameLevel.NATIONAL.modifier()).isEqualTo(3);
        assertThat(FameLevel.WORLD.modifier()).isEqualTo(5);
        assertThat(SocialRules.fame(FameLevel.REGIONAL, -1).modifier()).isEqualTo(1);
    }

    @Test
    @DisplayName("Calor: situação por faixa e modificador +2 de Visado em diante")
    void heat() {
        assertThat(SocialRules.heatStatus(2)).isEqualTo("FRIO");
        assertThat(SocialRules.heatStatus(3)).isEqualTo("VISADO");
        assertThat(SocialRules.heatStatus(5)).isEqualTo("VISADO");
        assertThat(SocialRules.heatStatus(6)).isEqualTo("PROCURADO");
        assertThat(SocialRules.heatStatus(8)).isEqualTo("PROCURADO");
        assertThat(SocialRules.heatStatus(9)).isEqualTo("CACADO");
        assertThat(SocialRules.heatStatus(20)).isEqualTo("CACADO");
        assertThat(SocialRules.heatModifier(2)).isZero();
        assertThat(SocialRules.heatModifier(3)).isEqualTo(2);
    }
}
