package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class GeneticaUnicaTrait extends BaseTrait {

    public GeneticaUnicaTrait() {
        super("GENETICA_UNICA", Coverage.AUTO,
                "+1 no treino de Força, Destreza e Constituição.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TRAINING_GAIN && c.detail() != null && Set.of("STR", "DEX", "CON").contains(c.detail())) {
            c.amount(c.amount() + 1);
        }
    }
}
