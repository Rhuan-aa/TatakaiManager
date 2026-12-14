package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class MusculosDensosTrait extends BaseTrait {

    public MusculosDensosTrait() {
        super("MUSCULOS_DENSOS", Coverage.AUTO,
                "A Força vinda dos traços também sobe o Limitador de Força.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.BUILD_SUBMITTED && c.amount() > 0) c.port().adjustLimiter("STR", c.amount());
    }
}
