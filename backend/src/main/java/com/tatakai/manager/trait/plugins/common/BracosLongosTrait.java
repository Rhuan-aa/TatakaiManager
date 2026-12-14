package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class BracosLongosTrait extends BaseTrait {

    public BracosLongosTrait() {
        super("BRACOS_LONGOS", Coverage.PARTIAL,
                "Grandes Braços fica registrado; o alcance +1 é do Mestre.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("GRANDES_BRACOS", "Grandes Braços").cost(1, 0).uses(1, TraitAction.Per.TURN));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.port().log("Grandes Braços: alcance +1 até o fim do turno");
    }
}
