package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ForcaDeVontadeTrait extends BaseTrait {
    public ForcaDeVontadeTrait() {
        super("FORCA_DE_VONTADE", Coverage.AUTO, "Vantagem em Testes de Vontade.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.WILL)) out.advantage(1);
    }
}
