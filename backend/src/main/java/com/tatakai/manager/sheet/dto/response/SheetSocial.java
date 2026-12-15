package com.tatakai.manager.sheet.dto.response;

import com.tatakai.manager.sheet.entity.FameLevel;

/** Fama (legal e do submundo) e Calor, com os modificadores derivados já somados aos ajustes. */
public record SheetSocial(Fame fame, Fame underworldFame, int heat, String heatStatus, int heatAdjustment,
                          int heatModifier) {

    public record Fame(FameLevel level, int adjustment, int modifier) {}
}
