package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import org.springframework.stereotype.Component;
import java.util.Set;

@Component
public class EquilibrioSuperiorTrait extends BaseTrait {
    public EquilibrioSuperiorTrait() {
        super("EQUILIBRIO_SUPERIOR", Coverage.PARTIAL, "Vantagem para resistir a Derrubar e na Vontade por PQ; 1º acerto do turno soma o mod. de Peso.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.RESIST_EFFECT) && q.detail() != null
                && Set.of("Derrubar", "Empurrar", "Quebrar Base", "Projeção").contains(q.detail())) {
            out.advantage(1);
        }
        if (mine(q, Query.Kind.WILL) && "PQ 0".equals(q.detail())) out.advantage(1);
        if (mine(q, Query.Kind.ATTACK_DAMAGE) && q.combat().get("ACERTOU") == 0) {
            out.part("DAMAGE", Math.max(1, SheetRules.weightMod(q.self().sheet().getWeightKg())));
        }
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.HIT) c.combat().put("ACERTOU", 1);
        if (ev == TraitEvent.TURN_START) c.combat().put("ACERTOU", 0);
    }
}
