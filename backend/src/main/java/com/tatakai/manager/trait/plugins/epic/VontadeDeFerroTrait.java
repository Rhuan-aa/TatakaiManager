package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class VontadeDeFerroTrait extends BaseTrait {

    public VontadeDeFerroTrait() {
        super("VONTADE_DE_FERRO", Coverage.AUTO,
                "Luta Real ou Letal rende PS pendentes extras, mais quanto menor o Talento.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev != TraitEvent.FIGHT_RECORDED || !("REAL".equals(c.detail()) || "LETHAL".equals(c.detail()))) return;
        int tal = c.self().sheet().getTal();
        int extra = tal >= 30 ? 0 : tal >= 10 ? 1 : tal >= 7 ? 2 : tal >= 4 ? 3 : 4;
        c.port().pendingOvercome(1 + extra);
    }
}
