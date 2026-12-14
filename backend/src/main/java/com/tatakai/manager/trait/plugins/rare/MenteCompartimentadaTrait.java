package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MenteCompartimentadaTrait extends BaseTrait {

    public MenteCompartimentadaTrait() {
        super("MENTE_COMPARTIMENTADA", Coverage.AUTO,
                "Guarda uma condição mental até o fim do combate (2×) e paga em Desgaste Mental.");
    }

    private static final List<String> STORABLE = List.of("VULNERAVEL", "DESORIENTADO", "ATORDOADO", "PARALISADO");

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        var active = STORABLE.stream().filter(c.self().conditions()::contains)
                .map(k -> new TraitAction.Option(k, k.charAt(0) + k.substring(1).toLowerCase())).toList();
        TraitAction a = TraitAction.button("GUARDAR", "Guardar condição").uses(2, TraitAction.Per.COMBAT).options(active, 0);
        var band = SheetRules.fatigueBand(c.self().sheet().getMentalFatigue());
        if (band.name().equals("EXHAUSTED") || band.name().equals("COLLAPSE")) {
            return List.of(a.unavailable("Mente exaurida"));
        }
        return List.of(active.isEmpty() ? a.unavailable("Sem condição para guardar") : a);
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("GUARDOU." + c.option(), 1);
        c.port().removeCondition(c.self(), c.option());
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.CONDITION_BLOCK) && q.combat().get("GUARDOU." + q.detail()) > 0) out.cancel("guardada");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev != TraitEvent.COMBAT_END) return;
        int cost = STORABLE.stream().filter(k -> c.combat().get("GUARDOU." + k) > 0)
                .mapToInt(k -> k.equals("VULNERAVEL") ? 2 : 1).sum();
        if (cost > 0) c.port().mentalFatigue(cost);
    }
}
