package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.combat.entity.CombatAction;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class MaosRapidasTrait extends BaseTrait {

    public MaosRapidasTrait() {
        super("MAOS_RAPIDAS", Coverage.PARTIAL,
                "1×/turno sacar, recarregar ou engatilhar sem PA. Pegar objetos fica com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.PA_COST) || q.combat().get("USOU") > 0) return;
        if (q.action() == CombatAction.DRAW || q.action() == CombatAction.RELOAD || q.action() == CombatAction.COCK) {
            out.paOverride(0);
            q.combat().put("USOU", 1);
        }
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TURN_START) c.combat().put("USOU", 0);
    }
}
