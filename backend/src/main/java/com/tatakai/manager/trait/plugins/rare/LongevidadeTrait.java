package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class LongevidadeTrait extends BaseTrait {

    public LongevidadeTrait() {
        super("LONGEVIDADE", Coverage.PARTIAL,
                "Fim do mês: +5 em um Limitador (até +15 em cada). O resto do envelhecimento é do Mestre.");
    }

    private static final List<TraitAction.Option> FIELDS = List.of(new TraitAction.Option("STR", "Força"),
            new TraitAction.Option("DEX", "Destreza"), new TraitAction.Option("CON", "Constituição"),
            new TraitAction.Option("HP", "HP"), new TraitAction.Option("SP", "SP"));

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        var open = FIELDS.stream().filter(f -> c.sheet().get("LIM." + f.id()) < 15).toList();
        TraitAction a = TraitAction.button("FIM_DO_MES", "Fim do mês").outOfCombat().forMaster().options(open, 0);
        return List.of(open.isEmpty() ? a.unavailable("Todos no máximo") : a);
    }

    @Override
    public void use(String actionId, UseCtx c) {
        if (c.option() == null || c.sheet().get("LIM." + c.option()) >= 15) {
            throw new IllegalArgumentException("Limitador já no máximo");
        }
        c.sheet().add("LIM." + c.option(), 5);
        c.port().adjustLimiter(c.option(), 5);
    }
}
