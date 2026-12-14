package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class DecisivoTrait extends BaseTrait {

    public DecisivoTrait() {
        super("DECISIVO", Coverage.PARTIAL,
                "+1 PA por turno; acertos devolvem PA (2/turno); Golpe Simultâneo.");
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.paPerTurn(1);
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("SIMULTANEO", "Golpe Simultâneo").uses(1, TraitAction.Per.TURN));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("SIM", 1);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        switch (ev) {
            case TURN_START -> {
                st.put("MEU_TURNO", 1);
                st.put("DEVOLVIDO", 0);
            }
            case TURN_END -> {
                st.put("MEU_TURNO", 0);
                st.put("SIM", 0);
            }
            case HIT -> {
                if (st.get("SIM") == 2) st.put("SIM", 0);
                if (st.get("MEU_TURNO") > 0 && st.get("DEVOLVIDO") < 2) {
                    st.add("DEVOLVIDO", 1);
                    c.port().pa(c.self(), 1);
                }
            }
            case MISS -> {
                if (st.get("SIM") == 2) st.put("SIM", 0);
            }
            default -> { }
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.PA_COST) && q.combat().get("SIM") == 1
                && (q.action() == com.tatakai.manager.combat.entity.CombatAction.MAJOR
                || q.action() == com.tatakai.manager.combat.entity.CombatAction.MINOR_OFFENSIVE)) {
            out.paOverride(0);
            q.combat().put("SIM", 2);
        }
        if (q.kind() == Query.Kind.REACTION && q.role() == Query.Role.TARGET && q.combat().get("SIM") == 2) {
            out.advantage(-1);
        }
    }
}
