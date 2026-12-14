package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class SangueEspessoTrait extends BaseTrait {

    public SangueEspessoTrait() {
        super("SANGUE_ESPESSO", Coverage.AUTO,
                "Fecha 1 Ferida no início do turno, antes do sangramento.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TURN_START && c.self().sheet().getOpenWounds() > 0) c.port().closeWound(c.self());
    }
}
