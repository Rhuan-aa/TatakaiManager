package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.combat.entity.CombatAction;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class FibraRapidaTrait extends BaseTrait {

    public FibraRapidaTrait() {
        super("FIBRA_RAPIDA", Coverage.AUTO,
                "1×/turno a Ação Menor ofensiva custa 1 PA.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.PA_COST) || q.action() != CombatAction.MINOR_OFFENSIVE || q.combat().get("USOU") > 0) return;
        out.paOverride(1);
        q.combat().put("USOU", 1);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TURN_START) c.combat().put("USOU", 0);
    }
}
