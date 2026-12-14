package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ArrancadaExplosivaTrait extends BaseTrait {
    public ArrancadaExplosivaTrait() {
        super("ARRANCADA_EXPLOSIVA", Coverage.AUTO, "+2 em Iniciativa e conta como treinado.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.INITIATIVE)) {
            out.part("HIT", 2);
            out.flag("TRAINED");
        }
    }
}
