package com.tatakai.manager.progression;

import com.tatakai.manager.npc.entity.Didactics;
import com.tatakai.manager.progression.service.rules.KnowledgeRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Estudo de Conhecimento (capítulo Conhecimento)")
class KnowledgeStudyRulesTest {

    @Test
    void fontesRendemOQueOLivroDiz() {
        assertThat(KnowledgeRules.teacherPoints(Didactics.EDUCATOR, 0)).isEqualTo(2);
        assertThat(KnowledgeRules.teacherPoints(Didactics.SAGE, 0)).isEqualTo(3);
        assertThat(KnowledgeRules.teacherPoints(Didactics.NONE, 40)).isZero();
        assertThat(KnowledgeRules.teacherPoints(Didactics.NONE, 41)).isEqualTo(1);
        assertThat(KnowledgeRules.materialPoints(2, 2)).isEqualTo(1);
        assertThat(KnowledgeRules.materialPoints(1, 2)).isZero();
        assertThat(KnowledgeRules.teacherCanTeach(1, 2)).isFalse();
    }

    @Test
    void subeDeNivelAoJuntarOsPontosEZeraOContador() {
        var r = KnowledgeRules.apply(0, 3, false, 2, 10); // 3 + 2 = 5 = custo do Básico
        assertThat(r.leveled()).isTrue();
        assertThat(r.level()).isEqualTo(1);
        assertThat(r.points()).isZero();
        assertThat(KnowledgeRules.apply(0, 1, false, 1, 10).points()).isEqualTo(2);
    }

    @Test
    void inteligenciaMinimaBloqueiaOAvancadoMasOsPontosAcumulam() {
        var r = KnowledgeRules.apply(2, 14, false, 3, 15); // Avançado custa 15, exige INT 20
        assertThat(r.leveled()).isFalse();
        assertThat(r.blockedByInt()).isTrue();
        assertThat(r.points()).isEqualTo(17);
        assertThat(KnowledgeRules.apply(2, 14, false, 3, 20).level()).isEqualTo(3);
    }

    @Test
    void restritoCustaMais() {
        assertThat(KnowledgeRules.apply(0, 5, true, 1, 10).leveled()).isFalse(); // Restrito Básico = 8
    }
}
