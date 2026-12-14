package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class PresencaImponenteTrait extends BaseTrait {

    public PresencaImponenteTrait() {
        super("PRESENCA_IMPONENTE", Coverage.PARTIAL,
                "No início do combate, quem falhar na Vontade não ganha Adrenalina no 1º turno. Intimidar fora de combate fica com o Mestre.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev != TraitEvent.COMBAT_START) return;
        int nd = 10 + RollRules.modOrZero(c.self().sheet().getCha());
        for (Actor foe : c.port().enemies()) {
            if (!c.port().willTest(foe, nd, "Presença Imponente")) c.combat().put("SEM_ADR." + foe.id(), 1);
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.kind() == Query.Kind.ADRENALINE_GAIN && q.role() == Query.Role.ENEMY && q.round() == 1
                && q.combat().get("SEM_ADR." + q.self().id()) > 0) {
            out.part("ADRENALINE", -2);
        }
    }
}
