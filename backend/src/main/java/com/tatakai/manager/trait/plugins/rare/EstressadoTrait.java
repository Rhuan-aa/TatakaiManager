package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class EstressadoTrait extends BaseTrait {

    public EstressadoTrait() {
        super("ESTRESSADO", Coverage.AUTO,
                "Estresse sobe a cada rodada (máx. 6); +1 por 2 pontos em acerto de DES, reações e iniciativa.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.ROUND_END) c.combat().put("ESTRESSE", Math.min(6, c.combat().get("ESTRESSE") + 1));
    }

    @Override
    public void modify(Query q, Contribution out) {
        boolean dex = mine(q, Query.Kind.INITIATIVE) || mine(q, Query.Kind.REACTION)
                || (mine(q, Query.Kind.ATTACK_HIT) && q.attribute() == Attribute.DEX);
        if (dex) out.part("HIT", q.combat().get("ESTRESSE") / 2);
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        return List.of(new TraitCounter("ESTRESSE", "Estresse", c.combat().get("ESTRESSE"), 6));
    }
}
