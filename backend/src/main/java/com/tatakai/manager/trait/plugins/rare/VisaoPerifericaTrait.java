package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class VisaoPerifericaTrait extends BaseTrait {

    public VisaoPerifericaTrait() {
        super("VISAO_PERIFERICA", Coverage.PARTIAL,
                "Atacante Furtivo não leva vantagem sobre você. Desvio Cruzado fica com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.kind() == Query.Kind.ATTACK_HIT && q.role() == Query.Role.TARGET && q.self().conditions().contains("FURTIVO")) {
            out.advantage(-1);
        }
        if (mine(q, Query.Kind.REACTION) && q.other() != null && q.other().conditions().contains("FURTIVO")) {
            out.advantage(1);
        }
    }
}
