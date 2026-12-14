package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class ResistenciaAmbientalTrait extends BaseTrait {

    public ResistenciaAmbientalTrait() {
        super("RESISTENCIA_AMBIENTAL", Coverage.PARTIAL,
                "Metade do dano de ambiente. Temperatura e duração de drogas ficam com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (mine(q, Query.Kind.INCOMING_DAMAGE) && "ENV".equals(q.damageType())) out.damageFactor(0.5);
    }
}
