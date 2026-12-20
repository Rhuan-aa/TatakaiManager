package com.tatakai.manager.sheet;

import com.tatakai.manager.progression.service.rules.TrainingRules.Outcome;

import com.tatakai.manager.progression.entity.TrainingVenue;
import com.tatakai.manager.progression.service.rules.TrainingRules;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.FatigueBand;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingRulesTest {

    private static Outcome train(String target, int nthToday, int fulls, FatigueBand band) {
        return TrainingRules.train(target, 25, BodyType.MESOMORPH, nthToday, fulls, 1, band, TrainingVenue.FIELD);
    }

    @Test
    @DisplayName("Didática: Educador +1, Sábio +2; Sem Aptidão +1 só com d100 acima de 40")
    void didacticsBonus() {
        assertThat(TrainingRules.didacticsBonus(com.tatakai.manager.npc.entity.Didactics.EDUCATOR, 5)).isEqualTo(1);
        assertThat(TrainingRules.didacticsBonus(com.tatakai.manager.npc.entity.Didactics.SAGE, 5)).isEqualTo(2);
        assertThat(TrainingRules.didacticsBonus(com.tatakai.manager.npc.entity.Didactics.NONE, 40)).isZero();
        assertThat(TrainingRules.didacticsBonus(com.tatakai.manager.npc.entity.Didactics.NONE, 41)).isEqualTo(1);
        assertThat(TrainingRules.didacticsBonus(null, 99)).isEqualTo(1);
    }

    @Test
    @DisplayName("Sensei: Educador 2 pontos, Sábio 3; Sem Aptidão não oferece")
    void senseiPoints() {
        assertThat(TrainingRules.senseiPoints(com.tatakai.manager.npc.entity.Didactics.EDUCATOR)).isEqualTo(2);
        assertThat(TrainingRules.senseiPoints(com.tatakai.manager.npc.entity.Didactics.SAGE)).isEqualTo(3);
        assertThat(TrainingRules.senseiPoints(com.tatakai.manager.npc.entity.Didactics.NONE)).isZero();
        assertThat(TrainingRules.senseiPoints(null)).isZero();
    }

    @Test
    @DisplayName("F4a — RN-PROG-01: base + floor(modQ(TAL)/2) + tipo corporal; CAR/HP/SP base 2; PQ a cada 4º")
    void baseGain() {
        assertThat(TrainingRules.baseGain("STR", 25, BodyType.MESOMORPH, 1)).isEqualTo(1 + 1 + 1);
        assertThat(TrainingRules.baseGain("DEX", 25, BodyType.MESOMORPH, 1)).isEqualTo(2);
        assertThat(TrainingRules.baseGain("CHA", 5, null, 1)).isEqualTo(2);
        assertThat(TrainingRules.baseGain("KP", 25, null, 3)).isZero();
        assertThat(TrainingRules.baseGain("KP", 25, null, 4)).isEqualTo(1);
    }

    @Test
    @DisplayName("F4a — RN-PROG-02: 2º treino do dia +1 Desgaste; 3º não rende")
    void overload() {
        assertThat(train("STR", 1, 0, FatigueBand.RESTED).fatigue()).isEqualTo(1);
        assertThat(train("STR", 2, 0, FatigueBand.RESTED).fatigue()).isEqualTo(2);
        assertThat(train("STR", 3, 0, FatigueBand.RESTED).gain()).isZero();
    }

    @Test
    @DisplayName("F4a — RN-PROG-03/05: Campo = 2 Plenos; excedente Parcial = metade; Esgotado tira 1 Pleno; Colapso bloqueia")
    void fullAndPartial() {
        assertThat(train("STR", 1, 1, FatigueBand.RESTED).full()).isTrue();
        Outcome partial = train("STR", 1, 2, FatigueBand.RESTED);
        assertThat(partial.full()).isFalse();
        assertThat(partial.gain()).isEqualTo(1);
        assertThat(train("STR", 1, 1, FatigueBand.DRAINED).full()).isFalse();
        assertThat(train("MEN", 1, 9, FatigueBand.DRAINED).gain()).isEqualTo(1);
        assertThat(train("STR", 1, 0, FatigueBand.EXHAUSTED).full()).isFalse();
        assertThat(train("STR", 1, 0, FatigueBand.COLLAPSE).lost()).isTrue();
    }

    @Test
    @DisplayName("F4a — RN-ATR-06: Barreiras truncam em 3, 6 e 9")
    void barriers() {
        assertThat(TrainingRules.barrierCap(2, 3)).isEqualTo(1);
        assertThat(TrainingRules.barrierCap(6, 2)).isZero();
        assertThat(TrainingRules.barrierCap(8, 3)).isEqualTo(1);
        assertThat(TrainingRules.barrierCap(10, 3)).isEqualTo(3);
    }

    @Test
    @DisplayName("Portable Kit in FIELD increases weekly full limit for STR/CON/DEX from 2 to 3")
    void portableKitField() {
        // Without portable kit, 3rd full training in FIELD is partial
        Outcome oWithout = TrainingRules.train("STR", 25, BodyType.MESOMORPH, 1, 2, 1, FatigueBand.RESTED, TrainingVenue.FIELD, false);
        assertThat(oWithout.full()).isFalse();

        // With portable kit, 3rd full training in FIELD is still full
        Outcome oWith = TrainingRules.train("STR", 25, BodyType.MESOMORPH, 1, 2, 1, FatigueBand.RESTED, TrainingVenue.FIELD, true);
        assertThat(oWith.full()).isTrue();

        // But not for mental attributes or other venues automatically unless specified (venue field rule)
        Outcome oMental = TrainingRules.train("INT", 25, BodyType.MESOMORPH, 1, 2, 1, FatigueBand.RESTED, TrainingVenue.FIELD, true);
        // Mental doesn't use weeklyFullLimit check the same way (it's always true unless exhausted)
    }

    @Test
    @DisplayName("Local sem limite (TimeSkip Especial): todo treino físico da semana é Pleno")
    void unlimitedVenue_neverCapsFulls() {
        var o = TrainingRules.train("STR", 10, null, 1, 50, 1, com.tatakai.manager.sheet.entity.FatigueBand.RESTED,
                com.tatakai.manager.progression.entity.TrainingVenue.UNLIMITED);
        assertThat(o.full()).isTrue();
        var normal = TrainingRules.train("STR", 10, null, 1, 3, 1, com.tatakai.manager.sheet.entity.FatigueBand.RESTED,
                com.tatakai.manager.progression.entity.TrainingVenue.COMMON_GYM);
        assertThat(normal.full()).isFalse();
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Físico Perfeito: o tipo corporal antigo não soma no treino")
    void perfectIgnoresOldBodyType() {
        var o = TrainingRules.train("STR", 10, com.tatakai.manager.sheet.entity.BodyType.MESOMORPH, 1, 0, 1,
                com.tatakai.manager.sheet.entity.FatigueBand.values()[0], null, false, 0, true);
        org.assertj.core.api.Assertions.assertThat(o.gain())
                .isEqualTo(TrainingRules.baseGain("STR", 10, null, 1));
    }
}
