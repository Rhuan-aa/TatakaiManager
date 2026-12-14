package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class VinculoPsicomuscularTrait extends BaseTrait {

    public VinculoPsicomuscularTrait() {
        super("VINCULO_PSICOMUSCULAR", Coverage.PARTIAL,
                "Desinibição por nível e Corpo Comandado. Membro Inútil, dor e tendão ficam com o Mestre.");
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        int level = c.combat().get("NIVEL");
        return List.of(
                TraitAction.button("NIVEL", "Desinibição (nível " + level + ")").uses(1, TraitAction.Per.TURN)
                        .options(List.of(new TraitAction.Option("0", "0"), new TraitAction.Option("1", "1"),
                                new TraitAction.Option("2", "2"), new TraitAction.Option("3", "3")), 0),
                TraitAction.button("ORDEM", "Corpo Comandado").cost(0, level >= 2 ? 1 : 3).uses(1, TraitAction.Per.ROUND)
                        .options(List.of(new TraitAction.Option("FIQUE_DE_PE", "Fique de pé"),
                                new TraitAction.Option("NAO_CAIA", "Não caia")), 0));
    }

    @Override
    public void use(String actionId, UseCtx c) {
        if (actionId.equals("NIVEL")) c.combat().put("NIVEL", Integer.parseInt(c.option()));
        else c.combat().put(c.option(), 1);
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.role() != Query.Role.SELF) return;
        int level = q.combat().get("NIVEL");
        int men = RollRules.modOrZero(q.self().sheet().getMen());
        switch (q.kind()) {
            case ATTACK_HIT -> out.part("HIT", level == 3 ? men : 0);
            case ATTACK_DAMAGE -> {
                out.part("DAMAGE", level >= 2 ? 2 * men : level == 1 ? men : 0);
                if (level == 3) out.flag("DIE_UP");
            }
            case CONDITION_BLOCK -> {
                if (q.combat().get("FIQUE_DE_PE") > 0
                        && ("DESORIENTADO".equals(q.detail()) || "ATORDOADO".equals(q.detail()))) {
                    out.cancel("Fique de pé");
                }
            }
            case WILL -> {
                if (q.combat().get("NAO_CAIA") > 0 && q.detail() != null
                        && (q.detail().startsWith("SP") || q.detail().startsWith("PQ"))) {
                    out.part("HIT", men);
                    out.advantage(1);
                }
            }
            default -> { }
        }
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        if (ev == TraitEvent.TURN_START) {
            st.put("FIQUE_DE_PE", 0);
            st.put("NAO_CAIA", 0);
        }
        if (ev == TraitEvent.TURN_END && st.get("NIVEL") > 0) {
            int level = st.get("NIVEL");
            int sp = 2 * level;
            c.port().sp(c.self(), -(critical(c.self().sheet()) ? sp / 2 : sp));
            if (level > 1) c.port().openWounds(c.self(), level - 1);
            if (level == 3) st.put("USOU3", 1);
        }
        if (ev == TraitEvent.COMBAT_END && st.get("USOU3") > 0) c.port().physicalFatigue(1);
    }

    private static boolean critical(CharacterSheet s) {
        return SheetRules.criticalState(s.getCurrentHp(), s.getHpMax(), s.getStr(), s.getDex(), s.getCon(), s.getIntl(),
                s.getCha(), s.getMen());
    }
}
