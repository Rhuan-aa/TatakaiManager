package com.tatakai.manager.trait.plugins.rare;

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
public class LiderNatoTrait extends BaseTrait {

    public LiderNatoTrait() {
        super("LIDER_NATO", Coverage.AUTO,
                "Comando: a próxima rolagem do aliado ganha seu mod. de CAR (1 a 4).");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("COMANDO", "Comando").cost(1, 0).uses(1, TraitAction.Per.ROUND)
                .target(TraitAction.Target.ALLY));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("CMD." + c.target().id(), 1);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TURN_START) clear(c.combat(), "CMD.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        boolean roll = switch (q.kind()) {
            case INITIATIVE, ATTACK_HIT, REACTION, WILL, ATTRIBUTE_TEST, ESCAPE, RESIST_EFFECT -> true;
            default -> false;
        };
        if (!roll || q.role() != Query.Role.ALLY || q.combat().get("CMD." + q.self().id()) <= 0) return;
        out.part("HIT", Math.max(1, Math.min(4, RollRules.modOrZero(q.owner().sheet().getCha()))));
        if (!q.preview()) q.combat().remove("CMD." + q.self().id());
    }
}
