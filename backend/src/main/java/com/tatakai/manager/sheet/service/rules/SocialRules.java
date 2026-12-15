package com.tatakai.manager.sheet.service.rules;

import com.tatakai.manager.sheet.dto.response.SheetSocial;
import com.tatakai.manager.sheet.entity.FameLevel;

/** Regras puras de Fama e Calor (livro, Ganhando Grana). */
public final class SocialRules {

    private SocialRules() {
    }

    /** Fama: modificador do nível somado ao ajuste manual. */
    public static SheetSocial.Fame fame(FameLevel level, int adjustment) {
        FameLevel l = level == null ? FameLevel.UNKNOWN : level;
        return new SheetSocial.Fame(l, adjustment, l.modifier() + adjustment);
    }

    /** Frio 0–2, Visado 3–5, Procurado 6–8, Caçado 9+. */
    public static String heatStatus(int heat) {
        if (heat >= 9) return "CACADO";
        if (heat >= 6) return "PROCURADO";
        if (heat >= 3) return "VISADO";
        return "FRIO";
    }

    /** Visado em diante sobe os NDs de crime em +2 (o livro só dá número ao Visado). */
    public static int heatModifier(int heat) {
        return heat >= 3 ? 2 : 0;
    }

    public static SheetSocial of(FameLevel fame, int fameAdj, FameLevel underworld, int underworldAdj, int heat, int heatAdj) {
        return new SheetSocial(fame(fame, fameAdj), fame(underworld, underworldAdj), heat, heatStatus(heat), heatAdj,
                heatModifier(heat) + heatAdj);
    }
}
