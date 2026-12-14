package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;

@Component
public class LutadorSonambuloTrait extends BaseTrait {

    public LutadorSonambuloTrait() {
        super("LUTADOR_SONAMBULO", Coverage.PARTIAL,
                "O transe segura as quedas sozinho. A Arte do Sonho e a fala ficam com o Mestre.");
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.BEFORE_KNOCKOUT) || q.combat() == null || q.combat().get("FIM") > 0) return;
        if (q.combat().get("TRANSE") > 0) { // queda em transe é definitiva
            q.combat().put("TRANSE", 0);
            return;
        }
        q.combat().add("QUEDAS", 1);
        int n = q.combat().get("QUEDAS");
        if (n > 1) out.flag("WILL_TO_STAY_" + (16 + 2 * (n - 2)));
        out.cancel("o outro lutador assume");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        if (ev == TraitEvent.KNOCKOUT_AVERTED) {
            boolean first = st.get("QUEDAS") <= 1;
            int frac = first ? 2 : 4;
            var s = c.self().sheet();
            st.put("TRANSE", first ? 4 : 2);
            int kp = Math.max(first ? 2 : 1, s.getKpMax() / frac) - s.getCurrentKp();
            if (kp > 0) c.port().kp(c.self(), kp);
            int sp = Math.max(1, s.getSpMax() / frac) - s.getCurrentSp();
            if (sp > 0) c.port().sp(c.self(), sp);
            if ("HP".equals(c.detail())) c.port().hp(c.self(), Math.max(1, s.getHpMax() / 4));
        }
        if (ev == TraitEvent.TURN_START && st.get("TRANSE") > 0) {
            st.add("TRANSE", -1);
            if (st.get("TRANSE") == 0) {
                st.put("FIM", 1);
                c.port().addCondition(c.self(), "INCONSCIENTE", ConditionExpiry.MANUAL, null, null);
                st.put("FIM", 0);
            }
        }
        if (ev == TraitEvent.COMBAT_END) {
            st.remove("TRANSE");
            st.remove("QUEDAS");
        }
    }
}
