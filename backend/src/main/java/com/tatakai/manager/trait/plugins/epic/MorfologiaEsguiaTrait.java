package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.combat.entity.ReactionType;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class MorfologiaEsguiaTrait extends BaseTrait {

    public MorfologiaEsguiaTrait() {
        super("MORFOLOGIA_ESGUIA", Coverage.PARTIAL,
                "Esquiva que falha por pouco reduz o dano corpo a corpo (50% até 3, 25% até 7).");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.INCOMING_DAMAGE) || q.reaction() != ReactionType.DODGE || "RANGED".equals(q.detail())) return;
        if (q.margin() <= 3) out.damageFactor(0.5);
        else if (q.margin() <= 7) out.damageFactor(0.75);
    }
}
