package com.tatakai.manager.trait.plugins.common;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ToleranciaADorTrait extends BaseTrait {
    public ToleranciaADorTrait() {
        super("TOLERANCIA_A_DOR", Coverage.PARTIAL,
                "Ignora o Teste de Vontade e o Vulnerável do golpe nos Genitais (a perda de SP fica). Localizados improvisados pela dor com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.RESIST_EFFECT) && "Genitais".equals(q.detail())) out.cancel("Tolerância a Dor");
    }
}
