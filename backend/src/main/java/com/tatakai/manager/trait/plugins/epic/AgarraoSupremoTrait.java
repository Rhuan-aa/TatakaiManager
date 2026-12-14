package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.roll.service.rules.RollRules;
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
public class AgarraoSupremoTrait extends BaseTrait {

    public AgarraoSupremoTrait() {
        super("AGARRAO_SUPREMO", Coverage.AUTO,
                "Quem foge do seu agarre testa Força antes; Espremer causa 1d6 + FOR.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.kind() == Query.Kind.ESCAPE && q.role() == Query.Role.TARGET) {
            out.flag("PRE_TEST_STR_" + (14 + RollRules.modOrZero(q.owner().sheet().getStr())));
        }
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("ESPREMER", "Espremer").cost(2, 0).target(TraitAction.Target.ENEMY));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        if (!c.target().conditions().contains("AGARRADO") && !c.target().conditions().contains("IMOBILIZADO")) {
            throw new IllegalArgumentException("O alvo precisa estar Agarrado ou Imobilizado");
        }
        c.port().hp(c.target(), -Math.max(1, c.port().roll("1d6", "Espremer") + RollRules.modOrZero(c.self().sheet().getStr())));
    }
}
