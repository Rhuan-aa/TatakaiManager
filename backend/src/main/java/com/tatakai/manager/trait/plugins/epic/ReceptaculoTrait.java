package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.TraitState;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ReceptaculoTrait extends BaseTrait {

    public ReceptaculoTrait() {
        super("RECEPTACULO", Coverage.PARTIAL,
                "Cada Ciclo concluído dá uma Mutação. Algumas são automáticas; as outras ficam com o Mestre.");
    }

    private static final List<TraitAction.Option> MUTATIONS = List.of(
            o("FIGADO_ADAPTADO", "Fígado Adaptado"), o("CICLO_LIMPO", "Ciclo Limpo"), o("TOLERANCIA", "Tolerância"),
            o("MUSCULO_HORMONAL.STR", "Músculo Hormonal (Força)"), o("MUSCULO_HORMONAL.CON", "Músculo Hormonal (Constituição)"),
            o("MUSCULO_HORMONAL.HP", "Músculo Hormonal (HP)"), o("TECIDO_INTEGRADO", "Tecido Integrado"),
            o("SANGUE_ACELERADO", "Sangue Acelerado"), o("PLAQUETAS_ATIVAS", "Plaquetas Ativas"),
            o("RECEPTORES_CEGOS", "Receptores Cegos"), o("PULSO_ESTAVEL", "Pulso Estável"),
            o("ANABOLISMO_NATURAL", "Anabolismo Natural"), o("MUCOSAS_CURTIDAS", "Mucosas Curtidas"),
            o("METABOLISMO_VELOZ", "Metabolismo Veloz"), o("FALHA_SEGURA", "Falha Segura"),
            o("PRESSAO_UTIL", "Pressão Útil"), o("ESTOMAGO_DE_FERRO", "Estômago de Ferro"),
            o("RESPOSTA_PLENA", "Resposta Plena"), o("METABOLISMO_PROLONGADO", "Metabolismo Prolongado"),
            o("CORACAO_REDUNDANTE", "Coração Redundante"), o("TENDAO_REFORCADO", "Tendão Reforçado"));

    private static TraitAction.Option o(String id, String label) {
        return new TraitAction.Option(id, label);
    }

    private static String base(String id) {
        int dot = id.indexOf('.');
        return dot < 0 ? id : id.substring(0, dot);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.BOMB_CYCLE_DONE) c.sheet().add("PENDENTE", 1);
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        long taken = c.sheet().view().keySet().stream().filter(k -> k.startsWith("MUT.")).count();
        int limit = Math.max(2, RollRules.modOrZero(c.self().sheet().getCon()) + 1) + c.mutationsBonus();
        var open = MUTATIONS.stream().filter(m -> c.sheet().get("MUT." + base(m.id())) == 0).toList();
        TraitAction a = TraitAction.button("MUTACAO", "Escolher Mutação").outOfCombat().options(open, 0);
        if (c.sheet().get("PENDENTE") <= 0) return List.of(a.unavailable("Nenhuma Mutação pendente"));
        return List.of(taken >= limit ? a.unavailable("Limite de Mutações atingido") : a);
    }

    @Override
    public void use(String actionId, UseCtx c) {
        String id = c.option();
        c.sheet().put("MUT." + base(id), 1);
        c.sheet().add("PENDENTE", -1);
        if (id.startsWith("MUSCULO_HORMONAL.")) c.port().adjustLimiter(id.substring(id.indexOf('.') + 1), 5);
    }

    private boolean has(CharacterSheet s, String mutation) {
        return s.getTraits().stream().anyMatch(t -> TraitState.ofTrait(t, key() + ".").get("MUT." + mutation) > 0);
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        if (has(s, "TOLERANCIA")) m.pressureAdvantage(true);
        if (has(s, "PLAQUETAS_ATIVAS")) m.doubleMedicalHeal(true);
        if (has(s, "CORACAO_REDUNDANTE")) m.breatheBonusSp(1);
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.ATTACK_DAMAGE) || q.sheet() == null || q.sheet().get("MUT.PRESSAO_UTIL") == 0) return;
        var bombs = q.self().sheet().getBombs();
        if (bombs != null) out.part("DAMAGE", Math.min(3, bombs.getPressure() / 5));
    }
}
