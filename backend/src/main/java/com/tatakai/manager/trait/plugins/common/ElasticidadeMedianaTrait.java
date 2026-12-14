package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.combat.service.rules.GrappleRules;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ElasticidadeMedianaTrait extends BaseTrait {
    public ElasticidadeMedianaTrait() {
        super("ELASTICIDADE_MEDIANA", Coverage.AUTO, "+2 para escapar de Agarrado ou Imobilizado.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.ESCAPE)
                && (GrappleRules.GRABBED.equals(q.detail()) || GrappleRules.RESTRAINED.equals(q.detail()))) {
            out.part("HIT", 2);
        }
    }
}
