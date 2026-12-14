package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.combat.service.rules.VitalRules;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class InstintoSelvagemTrait extends BaseTrait {
    public InstintoSelvagemTrait() {
        super("INSTINTO_SELVAGEM", Coverage.AUTO, "+1 nas Esquivas; vantagem nelas do Fluxo para cima.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.REACTION) && q.reaction() == ReactionType.DODGE) {
            out.part("HIT", 1);
            var p = q.self().participant();
            if (p != null && VitalRules.tier(p.getAdrenaline()) != VitalRules.Tier.NONE) out.advantage(1);
        }
    }
}
