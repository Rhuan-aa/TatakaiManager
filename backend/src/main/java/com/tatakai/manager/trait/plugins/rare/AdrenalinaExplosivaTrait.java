package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class AdrenalinaExplosivaTrait extends BaseTrait {
    public AdrenalinaExplosivaTrait() {
        super("ADRENALINA_EXPLOSIVA", Coverage.AUTO, "+1 de Adrenalina no início de cada turno.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.ADRENALINE_GAIN)) out.part("ADRENALINE", 1);
    }
}
