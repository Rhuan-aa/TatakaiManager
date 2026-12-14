package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ExtensaoDoCorpoTrait extends BaseTrait {

    public ExtensaoDoCorpoTrait() {
        super("EXTENSAO_DO_CORPO", Coverage.PARTIAL,
                "Golpe armado custa 2 SP a menos (mín. 1). Desarmar fica com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.SP_COST) && q.armed()) out.spDelta(-2);
    }
}
