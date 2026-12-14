package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class DeslocamentoAutoControladoTrait extends BaseTrait {

    public DeslocamentoAutoControladoTrait() {
        super("DESLOCAMENTO_AUTO_CONTROLADO", Coverage.PARTIAL,
                "Desmontar escapa de Agarrado/Imobilizado pagando SP. Chave/torção e alcance ficam com o Mestre.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        var conditions = c.self().conditions();
        TraitAction a = TraitAction.button("DESMONTAR", "Desmontar").uses(1, TraitAction.Per.TURN);
        if (conditions.contains("ESTRANGULADO")) return List.of(a.unavailable("Não vale contra estrangulamento"));
        if (conditions.contains("IMOBILIZADO")) return List.of(a.cost(1, 4));
        if (conditions.contains("AGARRADO")) return List.of(a.cost(0, 2));
        return List.of(a.unavailable("Você não está preso"));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.port().removeCondition(c.self(), c.self().conditions().contains("IMOBILIZADO") ? "IMOBILIZADO" : "AGARRADO");
    }
}
