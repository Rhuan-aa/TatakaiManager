package com.tatakai.manager.progression.entity;

import com.tatakai.manager.timeskip.entity.TimeSkip;

/** Local de treino do TimeSkip (RN-PROG-03): Campo, Academia Comum, Academia de Luta, Centro de Alto Rendimento. */
public enum TrainingVenue {
    FIELD, COMMON_GYM, FIGHT_GYM, HIGH_PERFORMANCE,
    /** Só no TimeSkip Especial (IDLE_PERIOD com mais de 1 dia): sem teto semanal de Treinos Plenos. */
    UNLIMITED
}
