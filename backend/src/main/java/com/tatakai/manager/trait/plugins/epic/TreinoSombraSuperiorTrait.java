package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class TreinoSombraSuperiorTrait extends BaseTrait {

    public TreinoSombraSuperiorTrait() {
        super("TREINO_SOMBRA_SUPERIOR", Coverage.PARTIAL,
                "Estudo do Rival: +1 de Leitura, uma vez entre lutas. A sombra em si fica com o Mestre.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        // "@RIVALS": a tela troca pela lista de Rivais da ficha
        return List.of(TraitAction.button("SOMBRA_RIVAL", "Estudo do Rival").outOfCombat()
                .options(List.of(new TraitAction.Option("@RIVALS", "Rivais")), 0));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        if (c.option() == null || c.sheet().get("R." + c.option()) > 0) {
            throw new IllegalArgumentException("Esse rival já foi estudado desde a última luta");
        }
        c.port().rivalRead(UUID.fromString(c.option()), 1);
        c.sheet().put("R." + c.option(), 1);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.FIGHT_RECORDED) clear(c.sheet(), "R.");
    }
}
