package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class PeleEspessaTrait extends BaseTrait {

    public PeleEspessaTrait() {
        super("PELE_ESPESSA", Coverage.PARTIAL,
                "RD 3 + mod. CON contra cortante; golpe fraco não abre Ferida.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.role() != Query.Role.SELF) return;
        int skin = 3 + RollRules.modOrZero(q.self().sheet().getCon());
        if (q.kind() == Query.Kind.INCOMING_DAMAGE && "SLASH".equals(q.damageType())) out.reduction(skin, "RD " + skin);
        if (q.kind() == Query.Kind.OPENS_WOUND && !q.critical() && q.raw() <= skin) out.cancel("pele espessa");
    }
}
