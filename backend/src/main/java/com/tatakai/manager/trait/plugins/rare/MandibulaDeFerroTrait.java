package com.tatakai.manager.trait.plugins.rare;

import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class MandibulaDeFerroTrait extends BaseTrait {

    public MandibulaDeFerroTrait() {
        super("MANDIBULA_DE_FERRO", Coverage.PARTIAL,
                "1×/rodada −1 PQ em Queixo, Têmpora ou Nuca. Atordoamento por crítico fica com o Mestre.");
    }

    private static final java.util.Set<String> POINTS = java.util.Set.of("PQ:queixo", "PQ:tempora", "PQ:nuca");

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.INCOMING_DAMAGE) || q.detail() == null || !POINTS.contains(q.detail())) return;
        if (q.combat().get("RODADA") == q.round()) return;
        q.combat().put("RODADA", q.round());
        out.reduction(1, "−1 PQ");
    }
}
