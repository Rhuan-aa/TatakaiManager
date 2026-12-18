package com.tatakai.manager.progression;

import com.tatakai.manager.progression.service.rules.KnowledgeRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KnowledgeRulesTest {

    @Test
    @DisplayName("Custo em pontos de estudo: 5/10/15/20; Restrito 8/15/23/30; nível 5 não existe")
    void custo() {
        assertThat(new int[]{KnowledgeRules.cost(1, false), KnowledgeRules.cost(2, false),
                KnowledgeRules.cost(3, false), KnowledgeRules.cost(4, false)}).containsExactly(5, 10, 15, 20);
        assertThat(new int[]{KnowledgeRules.cost(1, true), KnowledgeRules.cost(2, true),
                KnowledgeRules.cost(3, true), KnowledgeRules.cost(4, true)}).containsExactly(8, 15, 23, 30);
        assertThat(KnowledgeRules.cost(5, false)).isNull();
        assertThat(KnowledgeRules.cost(0, false)).isEqualTo(5);
    }

    @Test
    @DisplayName("Inteligência mínima: Avançado 20, Especialista 30; bônus = nível")
    void inteligenciaEBonus() {
        assertThat(KnowledgeRules.minInt(1)).isZero();
        assertThat(KnowledgeRules.minInt(2)).isZero();
        assertThat(KnowledgeRules.minInt(3)).isEqualTo(20);
        assertThat(KnowledgeRules.minInt(4)).isEqualTo(30);
        assertThat(KnowledgeRules.bonus(3)).isEqualTo(3);
        assertThat(KnowledgeRules.bonus(0)).isZero();
    }

    @Test
    @DisplayName("Conhecimento inicial: 1 Básico + 1 por Modificador de Inteligência (mínimo 1)")
    void inicial() {
        assertThat(KnowledgeRules.initialCount(0)).isEqualTo(1);
        assertThat(KnowledgeRules.initialCount(3)).isEqualTo(4);
        assertThat(KnowledgeRules.initialCount(-2)).isEqualTo(1);
    }
}
