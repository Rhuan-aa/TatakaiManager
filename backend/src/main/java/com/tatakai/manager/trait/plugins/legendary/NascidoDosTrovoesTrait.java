package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.sheet.entity.Attribute;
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
public class NascidoDosTrovoesTrait extends BaseTrait {

    public NascidoDosTrovoesTrait() {
        super("NASCIDO_DOS_TROVOES", Coverage.PARTIAL,
                "Carregar e Descarregar. Dano elétrico recebido e alvo agarrado ficam com o Mestre.");
    }

    private static int max(com.tatakai.manager.sheet.entity.CharacterSheet s) {
        return Math.max(1, 2 + RollRules.modOrZero(s.getCon()));
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        int charges = c.combat().get("CARGAS");
        TraitAction load = TraitAction.button("CARREGAR", "Carregar").cost(1, 2).uses(1, TraitAction.Per.TURN);
        TraitAction release = TraitAction.attackOption("DESCARREGAR", "Descarregar (cargas)").options(List.of(), charges);
        return List.of(charges < max(c.self().sheet()) ? load : load.unavailable("Cargas no máximo"),
                charges > 0 ? release : release.unavailable("Sem cargas"));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("CARGAS", Math.min(max(c.self().sheet()), c.combat().get("CARGAS") + 1));
    }

    @Override
    public void modify(Query q, Contribution out) {
        String v = option(q, "DESCARREGAR");
        if (!mine(q, Query.Kind.ATTACK_DAMAGE) || v == null || q.armed()) return;
        int n = Math.min(q.combat().get("CARGAS"), v.matches("\\d{1,3}") ? Integer.parseInt(v) : 0);
        if (n <= 0) return;
        out.die(n, 6);
        if (!q.preview()) {
            q.combat().add("CARGAS", -n); // gastas no golpe, acertando ou não
            q.combat().put("PEND", n);
        }
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        if (ev == TraitEvent.HIT && st.get("PEND") >= 3
                && !c.port().attributeTest(c.other(), Attribute.CON, 12 + st.get("PEND"), "Descarga")) {
            c.port().addCondition(c.other(), "DESORIENTADO", ConditionExpiry.END_OF_TARGET_TURN, null, "Descarga");
        }
        if (ev == TraitEvent.HIT || ev == TraitEvent.MISS) st.put("PEND", 0);
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        return List.of(new TraitCounter("CARGAS", "Cargas", c.combat().get("CARGAS"), max(c.self().sheet())));
    }
}
