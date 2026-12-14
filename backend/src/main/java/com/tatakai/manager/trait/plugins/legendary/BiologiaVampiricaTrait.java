package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class BiologiaVampiricaTrait extends BaseTrait {

    public BiologiaVampiricaTrait() {
        super("BIOLOGIA_VAMPIRICA", Coverage.PARTIAL,
                "Beber (HP ou Força) e Absorver. Fixar e Hemofagia ficam com o Mestre.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        int max = Math.max(2, RollRules.modOrZero(c.self().sheet().getCon()) + 1);
        return List.of(TraitAction.button("BEBER", "Beber").cost(2, 0).uses(max, TraitAction.Per.COMBAT)
                .target(TraitAction.Target.ENEMY)
                .options(List.of(new TraitAction.Option("HP", "Curar HP"), new TraitAction.Option("FOR", "+2 Força")), 0));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        var target = c.target();
        if (target.sheet().getOpenWounds() <= 0
                || (!target.conditions().contains("AGARRADO") && !target.conditions().contains("IMOBILIZADO"))) {
            throw new IllegalArgumentException("O alvo precisa estar agarrado e com Ferida aberta");
        }
        if ("FOR".equals(c.option())) c.combat().put("FOR", Math.min(10, c.combat().get("FOR") + 2));
        else c.port().hp(c.self(), c.port().roll("1d8", "Beber") + Math.max(0, RollRules.modOrZero(c.self().sheet().getCon())));
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TURN_START) c.combat().put("ABSORVEU", 0);
        if (ev == TraitEvent.WOUND_OPENED && c.combat().get("ABSORVEU") == 0) {
            c.combat().put("ABSORVEU", 1);
            c.port().hp(c.self(), 2);
        }
    }

    /** A Força bebida entra como a diferença de modificador nas rolagens de Força. */
    @Override
    public void modify(Query q, Contribution out) {
        int bonus = q.combat() == null ? 0 : q.combat().get("FOR");
        if (bonus == 0 || q.role() != Query.Role.SELF || q.attribute() != Attribute.STR) return;
        int str = q.self().sheet().getStr();
        int diff = RollRules.modOrZero(str + bonus) - RollRules.modOrZero(str);
        out.part(q.kind() == Query.Kind.ATTACK_DAMAGE ? "DAMAGE" : "HIT", diff);
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        return List.of(new TraitCounter("FOR", "Força bebida", c.combat().get("FOR"), 10));
    }
}
