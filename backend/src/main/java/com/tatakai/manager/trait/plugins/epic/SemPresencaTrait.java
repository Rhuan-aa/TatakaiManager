package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class SemPresencaTrait extends BaseTrait {

    public SemPresencaTrait() {
        super("SEM_PRESENCA", Coverage.PARTIAL,
                "2 rodadas sem atacar nem ser atacado: Furtivo. Desvantagem em CAR. Furtividade fora de combate fica com o Mestre.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        switch (ev) {
            case HIT, MISS, GOT_HIT, DEFEND_SUCCESS, DODGE_SUCCESS, DODGE_FAIL, COUNTER_SUCCESS -> st.put("AGIU", 1);
            case ROUND_END -> {
                st.put("QUIETO", st.get("AGIU") > 0 ? 0 : st.get("QUIETO") + 1);
                st.put("AGIU", 0);
            }
            case TURN_START -> {
                if (st.get("QUIETO") >= 2) {
                    c.port().addCondition(c.self(), "FURTIVO", ConditionExpiry.START_OF_TARGET_TURN, null, "Sem Presença");
                }
            }
            default -> { }
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.ATTRIBUTE_TEST) && q.attribute() == Attribute.CHA) out.advantage(-1);
    }
}
