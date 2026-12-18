package com.tatakai.manager.progression;

import com.tatakai.manager.progression.service.rules.TrainingRules;
import com.tatakai.manager.sheet.entity.BodyType;
import com.tatakai.manager.sheet.entity.FatigueBand;
import com.tatakai.manager.progression.entity.TrainingVenue;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TrainingRulesPerfectTest {
    private static TrainingRules.Outcome kp(int idx, boolean perfect) {
        return TrainingRules.train("KP", 0, BodyType.MESOMORPH, 1, 0, idx, FatigueBand.RESTED, TrainingVenue.COMMON_GYM, false, 0, perfect);
    }

    @Test
    void pescocoVale2ParaPq() {
        assertThat(kp(2, false).gain()).isZero();
        assertThat(kp(2, true).gain()).isEqualTo(1); // 2º treino vale 4 acumulados
        assertThat(kp(1, true).gain()).isZero();
    }

    @Test
    void segundoTreinoSemSobrecarga() {
        var normal = TrainingRules.train("STR", 0, BodyType.MESOMORPH, 2, 0, 1, FatigueBand.RESTED, TrainingVenue.COMMON_GYM, false, 0, false);
        var perfect = TrainingRules.train("STR", 0, BodyType.MESOMORPH, 2, 0, 1, FatigueBand.RESTED, TrainingVenue.COMMON_GYM, false, 0, true);
        assertThat(normal.fatigue()).isEqualTo(2);
        assertThat(perfect.fatigue()).isEqualTo(1);
    }
}
