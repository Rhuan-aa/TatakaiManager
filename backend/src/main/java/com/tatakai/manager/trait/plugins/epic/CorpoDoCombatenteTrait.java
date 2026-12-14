package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class CorpoDoCombatenteTrait extends BaseTrait {

    public CorpoDoCombatenteTrait() {
        super("CORPO_DO_COMBATENTE", Coverage.AUTO,
                "Da 3ª rodada, cada acerto sofrido dá RD 1 contra o tipo (máx. 5). Estado Crítico prolongado rende PS.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        if (ev == TraitEvent.GOT_HIT && c.round() >= 3 && c.detail() != null) {
            String k = "RD." + c.detail();
            if (st.get(k) >= 5) return;
            st.add(k, 1);
            if (st.get(k) == 5) c.port().pendingOvercome(1);
        }
        if (ev == TraitEvent.ROUND_END && critical(c.self().sheet())) {
            st.add("CRITICO", 1);
            if (st.get("CRITICO") % 2 == 0) c.port().pendingOvercome(1);
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.INCOMING_DAMAGE) || q.damageType() == null) return;
        int rd = q.combat().get("RD." + q.damageType());
        if (rd > 0) out.reduction(rd, "RD " + rd);
    }

    private static boolean critical(CharacterSheet s) {
        return SheetRules.criticalState(s.getCurrentHp(), s.getHpMax(), s.getStr(), s.getDex(), s.getCon(), s.getIntl(),
                s.getCha(), s.getMen());
    }
}
