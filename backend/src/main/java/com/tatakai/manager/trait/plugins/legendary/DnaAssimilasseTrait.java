package com.tatakai.manager.trait.plugins.legendary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tatakai.manager.combat.service.rules.CombatRules;
import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.CatalogTrait;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class DnaAssimilasseTrait extends BaseTrait {

    public DnaAssimilasseTrait() {
        super("DNA_ASSIMILASSE", Coverage.PARTIAL,
                "Genoteca, Expressão e Maturação. Crítico na coleta, corpo já tentado e conflitos entre genes ficam com o Mestre.");
    }

    private record Gene(String name, int nd, int sp, int rounds, int recharge) {}

    /** Traços Físicos até Épicos do catálogo base, com os números da tabela de raridade. */
    private static final Map<String, Gene> GENES = load();

    private static Map<String, Gene> load() {
        try (var in = new ClassPathResource("catalog/traits.json").getInputStream()) {
            JsonNode root = new ObjectMapper().readTree(in);
            Map<String, Gene> out = new LinkedHashMap<>();
            for (JsonNode n : root.isArray() ? root : root.path("traits")) {
                if (!"PHYSICAL".equals(n.path("category").asText())) continue;
                String name = n.path("name").asText();
                Gene g = switch (n.path("rarity").asText()) {
                    case "COMMON" -> new Gene(name, 12, 2, 4, 2);
                    case "RARE" -> new Gene(name, 15, 4, 3, 3);
                    case "EPIC" -> new Gene(name, 18, 6, 2, 4);
                    default -> null;
                };
                if (g != null) out.put(n.path("key").asText(), g);
            }
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Gene gene(CatalogTrait t) {
        if (!"PHYSICAL".equals(t.category())) return null;
        return switch (t.rarity()) {
            case "COMMON" -> new Gene(t.name(), 12, 2, 4, 2);
            case "RARE" -> new Gene(t.name(), 15, 4, 3, 3);
            case "EPIC" -> new Gene(t.name(), 18, 6, 2, 4);
            default -> null;
        };
    }

    /** Genes do livro mais os Traços Físicos Comuns a Épicos criados na campanha. */
    private static Map<String, Gene> genes(Supplier<List<CatalogTrait>> campaign) {
        Map<String, Gene> all = new LinkedHashMap<>(GENES);
        for (CatalogTrait t : campaign.get()) {
            Gene g = gene(t);
            if (g != null) all.put(t.key(), g);
        }
        return all;
    }

    private static final List<String> FRESH = List.of("QUENTE", "HORA", "DIA");
    private static final List<String> FRESH_LABEL = List.of("quente (vantagem)", "até 1 hora", "até 1 dia (desvantagem)");

    private static List<String> stored(Map<String, Integer> view) {
        return view.keySet().stream().filter(k -> k.startsWith("GENE.")).map(k -> k.substring(5)).sorted().toList();
    }

    private static String label(Map<String, Gene> genes, String key) {
        Gene g = genes.get(key);
        return g == null ? key : g.name();
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        Map<String, Gene> genes = genes(c.campaignTraits());
        List<String> mine = stored(c.sheet().view());
        List<TraitAction.Option> owned = mine.stream().map(k -> new TraitAction.Option(k, label(genes, k))).toList();
        List<TraitAction.Option> prey = new ArrayList<>();
        genes.forEach((k, g) -> {
            if (mine.contains(k)) return;
            for (int i = 0; i < FRESH.size(); i++) {
                prey.add(new TraitAction.Option(k + "." + FRESH.get(i), g.name() + " — " + FRESH_LABEL.get(i)));
            }
        });
        TraitAction collect = TraitAction.button("COLETAR", "Coletar gene").outOfCombat().forMaster().options(prey, 0);
        if (mine.size() >= Math.max(3, 2 + RollRules.modOrZero(c.self().sheet().getCon()))) {
            collect = collect.unavailable("Genoteca cheia");
        }
        TraitAction express = TraitAction.button("EXPRESSAR", "Expressar gene").cost(1, 0).options(owned, 0);
        TraitAction drop = TraitAction.button("DESCARTAR", "Descartar gene").outOfCombat().options(owned, 0);
        if (owned.isEmpty()) {
            express = express.unavailable("Genoteca vazia");
            drop = drop.unavailable("Genoteca vazia");
        }
        return List.of(express, collect, drop);
    }

    @Override
    public void use(String actionId, UseCtx c) {
        switch (actionId) {
            case "COLETAR" -> collect(c);
            case "EXPRESSAR" -> express(c);
            case "DESCARTAR" -> c.sheet().remove("GENE." + c.option());
            default -> throw new IllegalArgumentException("Ação desconhecida");
        }
    }

    private void collect(UseCtx c) {
        Map<String, Gene> genes = genes(c.campaignTraits());
        String[] parts = c.option() == null ? new String[0] : c.option().split("\\.");
        if (parts.length != 2 || !genes.containsKey(parts[0]) || !FRESH.contains(parts[1])) {
            throw new IllegalArgumentException("Opção inválida");
        }
        Gene g = genes.get(parts[0]);
        var s = c.self().sheet();
        int die = c.port().roll("1d20", "Compatibilidade: " + g.name());
        if (!"HORA".equals(parts[1])) {
            int other = c.port().roll("1d20", "Compatibilidade: " + g.name());
            die = "QUENTE".equals(parts[1]) ? Math.max(die, other) : Math.min(die, other);
        }
        int total = die + RollRules.modOrZero(s.getCon()) - CombatRules.fatiguePenalty(s.getPhysicalFatigue());
        if (total >= g.nd()) c.sheet().put("GENE." + parts[0], 1);
        else c.port().physicalFatigue(1);
    }

    private void express(UseCtx c) {
        String key = c.option();
        Gene g = key == null ? null : genes(c.campaignTraits()).get(key);
        int level = key == null ? 0 : c.sheet().get("GENE." + key); // maturação + 1
        if (g == null || level == 0) throw new IllegalArgumentException("Gene fora da Genoteca");
        var st = c.combat();
        int round = Math.max(1, st.get("RODADA"));
        if (st.get("RECARGA." + key) >= round) throw new IllegalArgumentException("Gene em Recarga");
        if (st.view().entrySet().stream().filter(e -> e.getKey().startsWith("GRANT.") && e.getValue() >= round).count() >= 2) {
            throw new IllegalArgumentException("Já há 2 genes expressos");
        }
        int maturity = level - 1;
        int sp = maturity >= 3 ? g.sp() / 2 : g.sp();
        if (c.self().sheet().getCurrentSp() < sp) throw new IllegalArgumentException("SP insuficiente");
        c.port().sp(c.self(), -sp);
        int end = round + g.rounds() + (maturity >= 1 ? 1 : 0);
        st.put("GRANT." + key, end);
        st.put("RECARGA." + key, end + Math.max(1, g.recharge() - (maturity >= 2 ? 1 : 0)));
        st.put("USADO." + key, 1);
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        if (ev == TraitEvent.COMBAT_START || ev == TraitEvent.TURN_START) c.combat().put("RODADA", c.round());
        if (ev != TraitEvent.COMBAT_END) return;
        if ("REAL".equals(c.detail()) || "LETHAL".equals(c.detail())) {
            c.combat().view().keySet().stream().filter(k -> k.startsWith("USADO.")).map(k -> k.substring(6)).toList()
                    .forEach(k -> {
                        int level = c.sheet().get("GENE." + k);
                        if (level > 0 && level < 4) c.sheet().put("GENE." + k, level + 1);
                    });
        }
        clear(c.combat(), "USADO.");
        clear(c.combat(), "GRANT.");
        clear(c.combat(), "RECARGA.");
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        Map<String, Gene> genes = genes(c.campaignTraits());
        return stored(c.sheet().view()).stream()
                .map(k -> new TraitCounter(k, "Gene " + label(genes, k) + " (maturação)", c.sheet().get("GENE." + k) - 1, 3))
                .toList();
    }
}
