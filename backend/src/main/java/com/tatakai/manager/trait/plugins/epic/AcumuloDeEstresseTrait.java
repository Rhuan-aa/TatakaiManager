package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AcumuloDeEstresseTrait extends BaseTrait {

    public AcumuloDeEstresseTrait() {
        super("ACUMULO_DE_ESTRESSE", Coverage.AUTO,
                "Estresse soma no dano (máx. 6). Romper dobra os dados do 1º acerto do próximo turno.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        switch (ev) {
            case GOT_HIT -> st.put("TOMOU", 1);
            case ROUND_END -> {
                st.put("ESTRESSE", Math.min(6, st.get("ESTRESSE") + (st.get("TOMOU") > 0 ? 2 : 1)));
                st.put("TOMOU", 0);
            }
            // ROMPER: 1 = declarado, 2 = turno do rompimento, 3 = já acertou
            case TURN_START -> {
                if (st.get("ROMPER") == 1) st.put("ROMPER", 2);
            }
            case HIT -> {
                if (st.get("ROMPER") == 2) st.put("ROMPER", 3);
            }
            case TURN_END -> {
                if (st.get("ROMPER") >= 2) {
                    st.put("ROMPER", 0);
                    st.put("ESTRESSE", 0);
                    c.port().addCondition(c.self(), "DESORIENTADO", ConditionExpiry.END_OF_TARGET_TURN, null, "Romper");
                }
            }
            default -> { }
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.ATTACK_DAMAGE)) return;
        out.part("DAMAGE", q.combat().get("ESTRESSE"));
        if (q.combat().get("ROMPER") == 2) out.diceFactor(2);
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        return List.of(new TraitCounter("ESTRESSE", "Estresse", c.combat().get("ESTRESSE"), 6));
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        TraitAction a = TraitAction.button("ROMPER", "Romper");
        return List.of(c.combat().get("ESTRESSE") >= 6 && c.combat().get("ROMPER") == 0 ? a
                : a.unavailable("Precisa de Estresse 6"));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("ROMPER", 1);
        c.port().log("Romper: o 1º acerto do próximo turno dobra os dados");
    }
}
