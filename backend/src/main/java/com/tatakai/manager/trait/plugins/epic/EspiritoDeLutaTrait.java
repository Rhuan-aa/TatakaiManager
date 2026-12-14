package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import org.springframework.stereotype.Component;

@Component
public class EspiritoDeLutaTrait extends BaseTrait {
    public EspiritoDeLutaTrait() {
        super("ESPIRITO_DE_LUTA", Coverage.PARTIAL, "Mais dano quanto menos HP; ao cair a 1/2, 1/4 e 1/8, inimigos que falharem na Vontade erram mais.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev != TraitEvent.HP_THRESHOLD) return;
        int step = switch (c.detail()) {
            case "1/2" -> 1;
            case "1/4" -> 2;
            default -> 3;
        };
        for (Actor foe : c.port().enemies()) {
            if (!c.port().willTest(foe, 10 + 2 * step, "Espírito de Luta")) {
                String k = "PENA." + foe.id();
                c.combat().put(k, Math.max(c.combat().get(k), step));
            }
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.kind() == Query.Kind.ATTACK_HIT && q.role() == Query.Role.TARGET) {
            out.part("HIT", -q.combat().get("PENA." + q.self().id()));
        }
        if (!mine(q, Query.Kind.ATTACK_DAMAGE)) return;
        CharacterSheet s = q.self().sheet();
        if (s.getHpMax() <= 0) return;
        double hp = (double) s.getCurrentHp() / s.getHpMax();
        out.part("DAMAGE", hp <= 0.125 ? 6 : hp <= 0.25 ? 4 : hp <= 0.5 ? 2 : hp <= 0.75 ? 1 : 0);
    }
}
