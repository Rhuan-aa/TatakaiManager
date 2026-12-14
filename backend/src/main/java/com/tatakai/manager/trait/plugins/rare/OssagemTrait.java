package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class OssagemTrait extends BaseTrait {
    public OssagemTrait() {
        super("OSSAGEM", Coverage.PARTIAL, "RD 1 contundente; defender golpe desarmado machuca o atacante.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.DEFEND_SUCCESS && !"ARMA".equals(c.detail())) {
            c.port().hp(c.other(), -Math.max(1, RollRules.modOrZero(c.self().sheet().getCon())));
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.INCOMING_DAMAGE) && "BLUNT".equals(q.damageType())) out.reduction(1, "RD 1 contundente");
    }
}
