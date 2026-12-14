package com.tatakai.manager.trait.plugins.epic;

import java.util.UUID;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class MemoriaMuscularProfundaTrait extends BaseTrait {

    public MemoriaMuscularProfundaTrait() {
        super("MEMORIA_MUSCULAR_PROFUNDA", Coverage.PARTIAL,
                "Repetir o mesmo golpe acertando dá bônus; errar tira. Em luta séria o Mestre recebe o aviso da maestria.");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TRAINING_GAIN) {
            repeated(c);
            return;
        }
        if (ev == TraitEvent.COMBAT_END) {
            if ("REAL".equals(c.detail()) || "LETHAL".equals(c.detail())) {
                c.combat().view().entrySet().stream()
                        .filter(m -> m.getKey().startsWith("MARCAS.") && m.getKey().length() == 43 && m.getValue() >= 3)
                        .limit(2).forEach(m -> c.port().masteryPoints(UUID.fromString(m.getKey().substring(7)), 1));
            }
            return;
        }
        if (c.detail() == null || (ev != TraitEvent.HIT && ev != TraitEvent.MISS)) return;
        String k = "MARCAS." + c.detail();
        int now = c.combat().get(k);
        c.combat().put(k, ev == TraitEvent.HIT ? Math.min(3, now + 1) : Math.max(0, now - 1));
    }

    /** O mesmo alvo em 3 dias seguidos: +1 a partir do terceiro (o dia vem em round). */
    private static void repeated(EventCtx c) {
        var st = c.sheet();
        String seq = "SEQ." + c.detail(), last = "DIA." + c.detail();
        if (st.get(last) != c.round()) st.put(seq, st.get(last) == c.round() - 1 ? st.get(seq) + 1 : 1);
        st.put(last, c.round());
        if (st.get(seq) >= 3) c.amount(c.amount() + 1);
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.role() != Query.Role.SELF) return;
        String move = q.technique() ? String.valueOf(q.sourceId()) : String.valueOf(q.basic());
        int marks = q.combat().get("MARCAS." + move);
        if (marks == 0) return;
        switch (q.kind()) {
            case ATTACK_HIT -> out.part("HIT", marks);
            case SP_COST -> out.spDelta(-(marks - 1));
            case ATTACK_DAMAGE -> {
                if (marks == 3) out.part("DAMAGE", 2);
            }
            default -> { }
        }
    }
}
