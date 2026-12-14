package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class GlutaoTrait extends BaseTrait {

    public GlutaoTrait() {
        super("GLUTAO", Coverage.PARTIAL,
                "Reserva no acerto: +3 dano e +1 SP (2/turno). Alimentação e Fome ficam com o Mestre.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        switch (ev) {
            case COMBAT_START -> {
                int max = Math.max(1, SheetRules.weightMod(c.self().sheet().getWeightKg()));
                st.put("RESERVA", max);
                st.put("MAX", max);
                st.put("GASTO", 0);
            }
            case TURN_START -> st.put("NO_TURNO", 0);
            case MISS -> st.put("ATIVO", 0);
            case HIT -> {
                if (st.get("ATIVO") == 0) return;
                st.put("ATIVO", 0);
                st.add("RESERVA", -1);
                st.add("GASTO", 1);
                st.add("NO_TURNO", 1);
                c.port().sp(c.self(), 1);
            }
            case COMBAT_END -> {
                if (st.get("GASTO") > 0) c.port().weightKg(-0.2 * st.get("GASTO"));
            }
            default -> { }
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.ATTACK_DAMAGE) || option(q, "RESERVA") == null) return;
        if (q.combat().get("RESERVA") <= 0 || q.combat().get("NO_TURNO") >= 2) return;
        out.part("DAMAGE", 3);
        if (!q.preview()) q.combat().put("ATIVO", 1);
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        return List.of(new TraitCounter("RESERVA", "Reserva", c.combat().get("RESERVA"), c.combat().get("MAX")));
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        TraitAction a = TraitAction.attackOption("RESERVA", "Gastar Reserva");
        return List.of(c.combat().get("RESERVA") > 0 && c.combat().get("NO_TURNO") < 2 ? a
                : a.unavailable("Sem Reserva neste turno"));
    }
}
