package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class EstiloBasicoTrait extends BaseTrait {

    public EstiloBasicoTrait() {
        super("ESTILO_BASICO", Coverage.PARTIAL,
                "+1 no treino de técnica. O treino de graduação fica com o Mestre.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TRAINING_GAIN && c.detail() != null && c.detail().startsWith("TECHNIQUE:")) {
            c.amount(c.amount() + 1);
        }
    }
}
