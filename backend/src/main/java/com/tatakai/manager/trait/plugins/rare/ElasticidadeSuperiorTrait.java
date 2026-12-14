package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ElasticidadeSuperiorTrait extends BaseTrait {

    public ElasticidadeSuperiorTrait() {
        super("ELASTICIDADE_SUPERIOR", Coverage.PARTIAL,
                "Vantagem contra chave e torção quando o efeito se chama assim; o resto fica com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.RESIST_EFFECT) && !mine(q, Query.Kind.ESCAPE)) return;
        String d = q.detail() == null ? "" : q.detail().toLowerCase();
        if (d.contains("chave") || d.contains("torção")) out.advantage(1);
    }
}
