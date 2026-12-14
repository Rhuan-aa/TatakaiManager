package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ReflexosDeAutodefesaTrait extends BaseTrait {
    public ReflexosDeAutodefesaTrait() {
        super("REFLEXOS_DE_AUTODEFESA", Coverage.PARTIAL, "Vantagem em Contra-ataques. Ataque de Oportunidade com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.REACTION) && q.reaction() == ReactionType.COUNTER) out.advantage(1);
    }
}
