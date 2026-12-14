package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;
import java.util.Set;

@Component
public class PesFirmesTrait extends BaseTrait {
    public PesFirmesTrait() {
        super("PES_FIRMES", Coverage.AUTO, "+2 para resistir a Derrubar, Empurrar e Quebrar Base.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.RESIST_EFFECT) && q.detail() != null
                && Set.of("Derrubar", "Empurrar", "Quebrar Base").contains(q.detail())) {
            out.part("HIT", 2);
        }
    }
}
