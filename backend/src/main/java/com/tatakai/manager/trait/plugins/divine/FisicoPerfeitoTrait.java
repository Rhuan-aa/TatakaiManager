package com.tatakai.manager.trait.plugins.divine;

import java.util.List;
import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugins.BaseTrait;
import org.springframework.stereotype.Component;
import java.util.Set;

@Component
public class FisicoPerfeitoTrait extends BaseTrait {
    public FisicoPerfeitoTrait() {
        super("FISICO_PERFEITO", Coverage.PARTIAL, "Efeitos de 31 traços, sem Limitador físico, Repouso Tratado, sem Adrenalina, Tipo Perfeito (peso inicial, treino de pescoço, sem Sobrecarga); ganho de peso e requisitos como os 3 tipos ficam à mão.");
    }

    private static final Set<String> GRANTS = Set.of("ALTA_ESTAMINA", "ACROBATA", "ALTURA_SUPERIOR", "ELASTICIDADE_MEDIANA", "PERNAS_LONGAS", "BRACOS_LONGOS", "RESISTENCIA_CORPORAL", "OLFATO_MELHORADO", "AUDICAO_MELHORADA", "VISAO_MELHORADA", "MAOS_RAPIDAS", "ARRANCADA_EXPLOSIVA", "PES_FIRMES", "SONO_PROFUNDO", "TOLERANCIA_A_DOR", "TALENTOSO", "ELASTICIDADE_SUPERIOR", "FOLEGO_SUPERIOR", "FORCA_ANORMAL", "GENETICA_UNICA", "LONGEVIDADE", "OSSAGEM", "RECUPERACAO_RAPIDA", "REFLEXOS_DE_AUTODEFESA", "RESISTENCIA_A_FOME", "RESISTENCIA_AMBIENTAL", "SANGUE_ESPESSO", "MANDIBULA_DE_FERRO", "PASSO_LEVE", "FIBRA_RAPIDA", "VISAO_PERIFERICA");

    @Override
    public Set<String> grants() {
        return GRANTS;
    }

    private static final List<String> ADJUSTS = List.of("POTENCIA", "FLUIDEZ", "DESEQUILIBRIO");

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.attackOption("AJUSTE", "Primeiro Ajuste").options(List.of(
                new TraitAction.Option("POTENCIA", "Potência"), new TraitAction.Option("FLUIDEZ", "Fluidez"),
                new TraitAction.Option("DESEQUILIBRIO", "Desequilíbrio")), 0));
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (!mine(q, Query.Kind.ATTACK_HIT) || q.preview()) return;
        String first = option(q, "AJUSTE");
        q.combat().put("PRIMEIRO", first == null ? 0 : Math.max(0, ADJUSTS.indexOf(first)));
    }

    /** A cada 3 de Sobra, 1 Ajuste (máx. 3), começando pelo escolhido. */
    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        if (ev == TraitEvent.TRAINING_GAIN && c.detail() != null && Set.of("STR", "DEX", "CON", "HP", "SP", "KP").contains(c.detail())) {
            c.amount(c.amount() * 2); // o +1 de STR/DEX/CON vem da Genética Única concedida
        }
        if (ev == TraitEvent.FIGHT_RECORDED && ("REAL".equals(c.detail()) || "LETHAL".equals(c.detail()))) {
            c.port().pendingOvercome(2);
        }
        if (ev == TraitEvent.TURN_START) st.put("FLUIU", 0);
        if (ev != TraitEvent.HIT) return;
        int n = Math.min(3, c.amount() / 3);
        for (int i = 0; i < n; i++) {
            switch (ADJUSTS.get((st.get("PRIMEIRO") + i) % ADJUSTS.size())) {
                case "POTENCIA" -> c.port().hp(c.other(), -c.port().roll("1d6", "Ajuste: Potência"));
                case "FLUIDEZ" -> {
                    if (st.get("FLUIU") == 0) {
                        st.put("FLUIU", 1);
                        c.port().pa(c.self(), 1);
                    }
                }
                default -> {
                    int nd = 12 + RollRules.modOrZero(c.self().sheet().getStr());
                    if (!c.port().attributeTest(c.other(), Attribute.STR, nd, "Desequilíbrio")) {
                        c.port().addCondition(c.other(), "DERRUBADO", ConditionExpiry.MANUAL, null, "Ajuste");
                    }
                }
            }
        }
    }

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.noLimiter("STR").noLimiter("DEX").noLimiter("CON").noLimiter("HP").noLimiter("SP")
                .restTreated(true).noAdrenaline(true).perfectBody(true);
    }
}
