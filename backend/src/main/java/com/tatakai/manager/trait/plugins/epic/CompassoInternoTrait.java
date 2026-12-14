package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class CompassoInternoTrait extends BaseTrait {

    public CompassoInternoTrait() {
        super("COMPASSO_INTERNO", Coverage.PARTIAL,
                "Após acertar uma técnica, outra técnica custa 2 PA com +2, 1×/turno. O 2º acerto integral de Sequência própria fica com o Mestre.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        if (ev == TraitEvent.HIT || ev == TraitEvent.MISS) st.put("ATIVO", 0);
        if (ev == TraitEvent.HIT && c.detail() != null && c.detail().length() == 36) st.put("HIT." + c.detail(), 1);
        if (ev == TraitEvent.TURN_START || ev == TraitEvent.TURN_END) {
            clear(st, "HIT.");
            st.put("USOU", 0);
            st.put("ATIVO", 0);
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.PA_COST) && q.technique() && q.combat().get("USOU") == 0 && second(q)) {
            out.paOverride(2);
            q.combat().put("USOU", 1);
            q.combat().put("ATIVO", 1);
        }
        if (mine(q, Query.Kind.ATTACK_HIT) && q.technique() && q.combat().get("ATIVO") > 0) out.part("HIT", 2);
    }

    private static boolean second(Query q) {
        var hits = q.combat().view().keySet().stream().filter(k -> k.startsWith("HIT.")).toList();
        return !hits.isEmpty() && !hits.contains("HIT." + q.sourceId());
    }
}
