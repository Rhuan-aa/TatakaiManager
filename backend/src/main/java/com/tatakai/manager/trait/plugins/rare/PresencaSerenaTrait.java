package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class PresencaSerenaTrait extends BaseTrait {

    public PresencaSerenaTrait() {
        super("PRESENCA_SERENA", Coverage.PARTIAL,
                "Aliados somam na Vontade e 1×/combate repetem a Vontade de queda. O alcance fica com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.role() != Query.Role.ALLY) return;
        if (q.kind() == Query.Kind.WILL) {
            int diff = RollRules.modOrZero(q.owner().sheet().getCha()) - RollRules.modOrZero(q.self().sheet().getMen());
            out.part("HIT", Math.max(0, diff) + 2);
        }
        // queda por HP não tem Vontade
        if (q.kind() == Query.Kind.BEFORE_KNOCKOUT && ("SP".equals(q.detail()) || "PQ".equals(q.detail()))
                && q.combat().get("REROLOU") == 0) {
            q.combat().put("REROLOU", 1);
            out.flag("REWILL");
        }
    }
}
