package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class IntuicaoDeFraquezasTrait extends BaseTrait {

    public IntuicaoDeFraquezasTrait() {
        super("INTUICAO_DE_FRAQUEZAS", Coverage.PARTIAL,
                "Leitura Profunda: vantagem no acerto e nas reações contra o alvo. O bônus em Analisar fica com o Mestre.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("LEITURA", "Leitura Profunda").cost(2, 0).uses(1, TraitAction.Per.COMBAT)
                .target(TraitAction.Target.ENEMY));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        if (c.port().attributeTest(c.self(), Attribute.INT, 18, "Leitura Profunda")) {
            c.combat().put("LEU." + c.target().id(), 1);
        }
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.ATTACK_HIT) && !mine(q, Query.Kind.REACTION)) return;
        if (q.other() != null && q.combat().get("LEU." + q.other().id()) > 0) out.advantage(1);
    }
}
