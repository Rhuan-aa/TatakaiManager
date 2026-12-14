package com.tatakai.manager.trait.plugins.epic;

import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RegenteInternoTrait extends BaseTrait {

    public RegenteInternoTrait() {
        super("REGENTE_INTERNO", Coverage.PARTIAL,
                "Marcha escolhida por turno; técnicas −1 SP. Deslocamento, Analisar e Fintar ficam com o Mestre.");
    }

    private static final List<String> GEARS = List.of("CRUZEIRO", "POUPAR", "GUARDA", "ATENCAO", "INVESTIDA", "FORCAR");

    @Override
    public void mods(TraitMods.Builder m, CharacterSheet s) {
        m.techniqueSpDiscount(1);
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        return List.of(TraitAction.button("MARCHA", "Marcha: " + gear(c.combat().get("M"))).uses(1, TraitAction.Per.TURN)
                .options(GEARS.stream().map(g -> new TraitAction.Option(g, name(g))).toList(), 0));
    }

    private static String gear(int i) {
        return name(GEARS.get(i));
    }

    private static String name(String g) {
        return switch (g) {
            case "POUPAR" -> "Poupar";
            case "GUARDA" -> "Guarda";
            case "ATENCAO" -> "Atenção";
            case "INVESTIDA" -> "Investida";
            case "FORCAR" -> "Forçar";
            default -> "Cruzeiro";
        };
    }

    @Override
    public void use(String actionId, UseCtx c) {
        c.combat().put("M", GEARS.indexOf(c.option()));
        if ("INVESTIDA".equals(c.option())) c.port().log("Marcha Investida: +3 m e +2 ao fechar distância");
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.TURN_START && "POUPAR".equals(GEARS.get(c.combat().get("M")))) c.port().sp(c.self(), 3);
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.role() != Query.Role.SELF) return;
        String g = GEARS.get(q.combat().get("M"));
        switch (q.kind()) {
            case ATTACK_HIT -> out.part("HIT", g.equals("FORCAR") ? 2 : g.equals("POUPAR") || g.equals("ATENCAO") ? -3 : 0);
            case ATTACK_DAMAGE -> out.part("DAMAGE", g.equals("FORCAR") ? 4 : g.equals("GUARDA") ? -3 : 0);
            case REACTION -> out.part("HIT", g.equals("GUARDA") ? 3 : g.equals("INVESTIDA") ? -3 : 0);
            case WILL -> out.part("HIT", g.equals("ATENCAO") ? 3 : 0);
            case SP_COST -> {
                if (g.equals("FORCAR")) out.spDelta(3);
            }
            default -> { }
        }
    }
}
