package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ProvocadorTrait extends BaseTrait {

    public ProvocadorTrait() {
        super("PROVOCADOR", Coverage.AUTO,
                "Provocar: quem falhar na Vontade ataca os outros com −2.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("PROVOCAR", "Provocar").cost(1, 0).target(TraitAction.Target.ENEMY));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        if (!c.port().willTest(c.target(), 10 + RollRules.modOrZero(c.self().sheet().getCha()), "Provocação")) {
            c.combat().put("PROV." + c.target().id(), 1);
        }
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        // ponytail: expira no próximo turno de quem provocou (uma volta = um turno do alvo)
        if (ev == TraitEvent.TURN_START) clear(c.combat(), "PROV.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.kind() == Query.Kind.ATTACK_HIT && q.role() == Query.Role.ENEMY && q.combat().get("PROV." + q.self().id()) > 0) {
            out.part("HIT", -2);
        }
    }
}
