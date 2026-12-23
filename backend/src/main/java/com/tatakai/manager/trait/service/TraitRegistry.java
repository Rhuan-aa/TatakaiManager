package com.tatakai.manager.trait.service;

import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.service.SheetTraitPort;
import com.tatakai.manager.sheet.entity.Dominance;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.CharacterTrait;
import com.tatakai.manager.trait.dto.TraitView;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.trait.plugin.TraitPlugin;
import com.tatakai.manager.trait.plugin.TraitPort;
import com.tatakai.manager.trait.plugin.TraitState;
import com.tatakai.manager.trait.plugin.UseCtx;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.tatakai.manager.catalog.repository.TraitDefinitionRepository;
import com.tatakai.manager.trait.plugin.CatalogTrait;
import java.util.function.Supplier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Junta os plugins de uma ficha e os consulta. Um plugin com erro é ignorado, nunca derruba a ação. */
@Component
public class TraitRegistry {

    private static final Logger log = LoggerFactory.getLogger(TraitRegistry.class);

    private static final String GRANT = ".GRANT.";

    private final Map<String, TraitPlugin> plugins = new HashMap<>();

    /** Plugin da ficha + o traço que o trouxe (próprio ou quem o concede). */
    private record Owned(TraitPlugin plugin, CharacterTrait row) {}

    private TraitDefinitionRepository traitDefinitions;

    @Autowired
    public TraitRegistry(List<TraitPlugin> all, TraitDefinitionRepository traitDefinitions) {
        this(all);
        this.traitDefinitions = traitDefinitions;
    }

    public TraitRegistry(List<TraitPlugin> all) {
        for (TraitPlugin p : all) {
            if (plugins.put(p.key(), p) != null) throw new IllegalStateException("Chave de traço duplicada: " + p.key());
        }
    }

    public Optional<TraitPlugin> find(String key) {
        return key == null ? Optional.empty() : Optional.ofNullable(plugins.get(key));
    }

    public Set<String> keys() {
        return plugins.keySet();
    }

    public List<TraitPlugin> of(CharacterSheet s) {
        return owned(s).stream().map(Owned::plugin).toList();
    }

    /** Os da ficha mais os concedidos por tempo neste combate ("<PLUGIN>.GRANT.<CHAVE>" no participante). */
    public List<TraitPlugin> of(CharacterSheet s, EncounterParticipant p) {
        return owned(s, p).stream().map(Owned::plugin).toList();
    }

    private List<Owned> owned(Actor a) {
        return owned(a.sheet(), a.participant());
    }

    private List<Owned> owned(CharacterSheet s, EncounterParticipant p) {
        List<Owned> base = owned(s);
        if (p == null || p.getTraitState() == null || base.isEmpty()) return base;
        Map<String, Owned> out = new TreeMap<>();
        base.forEach(o -> out.put(o.plugin().key(), o));
        p.getTraitState().forEach((k, v) -> {
            int at = k.indexOf(GRANT);
            if (at < 0 || v <= 0) return;
            Owned by = out.get(k.substring(0, at));
            if (by != null) {
                find(k.substring(at + GRANT.length()))
                        .ifPresent(g -> out.putIfAbsent(g.key(), new Owned(g, by.row())));
            }
        });
        return new ArrayList<>(out.values());
    }

    /** Fim da rodada: some o que valia até ela. */
    public void expireGrants(EncounterParticipant p, int endedRound) {
        Map<String, Integer> state = p.getTraitState();
        if (state == null) return;
        Map<String, Integer> kept = new java.util.HashMap<>(state);
        if (kept.entrySet().removeIf(e -> e.getKey().contains(GRANT) && e.getValue() <= endedRound)) {
            p.setTraitState(kept);
        }
    }

    private boolean grants(Actor self, String key, String granted) {
        return find(key).map(p -> p.grants().contains(granted)).orElse(false)
                || (self.participant() != null && self.participant().getTraitState() != null
                && self.participant().getTraitState().getOrDefault(key + GRANT + granted, 0) > 0);
    }

    private List<Owned> owned(CharacterSheet s) {
        if (s == null || s.getTraits() == null) return List.of();
        Map<String, Owned> out = new TreeMap<>();
        for (CharacterTrait t : s.getTraits()) {
            find(t.getTraitKey()).ifPresent(p -> out.put(p.key(), new Owned(p, t)));
        }
        for (Owned o : new ArrayList<>(out.values())) {
            for (String granted : o.plugin().grants()) {
                find(granted).ifPresent(p -> out.putIfAbsent(p.key(), new Owned(p, o.row())));
            }
        }
        return new ArrayList<>(out.values());
    }

    private static TraitState combatState(Actor a, Owned o) {
        return a.participant() == null ? TraitState.detached()
                : TraitState.ofParticipant(a.participant(), o.plugin().key() + ".");
    }

    private static TraitState sheetState(Owned o) {
        return TraitState.ofTrait(o.row(), o.plugin().key() + ".");
    }

    private static void safely(Owned o, Consumer<TraitPlugin> call) {
        try {
            call.accept(o.plugin());
        } catch (RuntimeException e) {
            log.error("Traço {} falhou", o.plugin().key(), e);
        }
    }

    public TraitMods mods(CharacterSheet s) {
        TraitMods.Builder m = new TraitMods.Builder();
        for (Owned o : owned(s)) safely(o, p -> p.mods(m, s));
        return m.build();
    }

    /** q.self age, q.other é o alvo; bystanders são os demais participantes (auras). */
    public Contribution modify(Query q, List<Actor> bystanders) {
        Contribution total = new Contribution();
        ask(q, q.self(), Query.Role.SELF, total);
        if (q.other() != null) ask(q, q.other(), Query.Role.TARGET, total);
        for (Actor a : bystanders) {
            if (same(a, q.self()) || same(a, q.other())) continue;
            Query.Role role = q.self() != null && a.team() != null && a.team().equals(q.self().team())
                    ? Query.Role.ALLY : Query.Role.ENEMY;
            ask(q, a, role, total);
        }
        return total;
    }

    private static boolean same(Actor a, Actor b) {
        return b != null && a.id() != null && a.id().equals(b.id());
    }

    private void ask(Query q, Actor owner, Query.Role role, Contribution total) {
        if (owner == null) return;
        for (Owned o : owned(owner)) {
            safely(o, p -> {
                Contribution one = new Contribution();
                one.source(o.row().getName());
                p.modify(q.toBuilder().owner(owner).role(role).combat(combatState(owner, o)).sheet(sheetState(o))
                        .build(), one);
                total.merge(one);
            });
        }
    }

    /** Evento fora de combate; devolve `amount`, que o plugin pode ter mudado. `day` vai em round. */
    public int sheetEvent(TraitEvent ev, CharacterSheet s, int day, String detail, int amount) {
        if (owned(s).isEmpty()) return amount;
        EventCtx c = new EventCtx(new Actor(null, s, Set.of()), null, day, detail, amount, new SheetTraitPort(s));
        fire(ev, c);
        return c.amount();
    }

    public void fire(TraitEvent ev, EventCtx c) {
        if (c.self() == null) return;
        for (Owned o : owned(c.self())) {
            c.scope(combatState(c.self(), o), sheetState(o));
            safely(o, p -> p.on(ev, c));
        }
    }

    public List<TraitCounter> counters(ActionCtx c, String key) {
        for (Owned o : owned(c.self())) {
            if (!o.plugin().key().equals(key)) continue;
            List<TraitCounter> out = new ArrayList<>();
            safely(o, p -> out.addAll(p.counters(scoped(c, o))));
            return out;
        }
        return List.of();
    }

    public List<TraitAction> actions(ActionCtx c, String key) {
        for (Owned o : owned(c.self())) {
            if (!o.plugin().key().equals(key)) continue;
            List<TraitAction> out = new ArrayList<>();
            safely(o, p -> {
                for (TraitAction a : p.actions(scoped(c, o))) {
                    if (a.combat() != c.inCombat() || (a.masterOnly() && !c.master())) continue;
                    out.add(withUses(a, usesState(c, o, a.per())));
                }
            });
            return out;
        }
        return List.of();
    }

    private ActionCtx scoped(ActionCtx c, Owned o) {
        return new ActionCtx(c.self(), combatState(c.self(), o), sheetState(o), c.inCombat(), c.master(), c.round(),
                mods(c.self().sheet()).mutationsBonus(), campaignTraits(c.self().sheet()));
    }

    /** Traços criados pela campanha da ficha (lido só se um plugin pedir). Chave "c-<id>". */
    private Supplier<List<CatalogTrait>> campaignTraits(CharacterSheet s) {
        return () -> {
            if (traitDefinitions == null || s.getCampaignMember() == null) return List.of();
            return traitDefinitions.findByCampaignId(s.getCampaignMember().getCampaign().getId()).stream()
                    .filter(t -> t.getCategory() != null && t.getRarity() != null && !t.isRetired())
                    .map(t -> new CatalogTrait("c-" + t.getId(), t.getName(), t.getCategory().name(), t.getRarity().name()))
                    .toList();
        };
    }

    /** Usos por combate/turno morrem com o encontro; por Repouso ou únicos ficam na ficha. */
    private static TraitState usesState(ActionCtx c, Owned o, TraitAction.Per per) {
        return per == TraitAction.Per.REST || per == TraitAction.Per.ONCE ? sheetState(o) : combatState(c.self(), o);
    }

    /** Gasta um uso de uma ação limitada (opção de ataque; botões gastam em `use`). */
    public void spendUse(ActionCtx c, String key, TraitAction a) {
        if (a.maxUses() <= 0) return;
        owned(c.self()).stream().filter(o -> o.plugin().key().equals(key)).findFirst()
                .ifPresent(o -> usesState(c, o, a.per()).add(usesKey(a.id(), a.per()), 1));
    }

    private static String usesKey(String actionId, TraitAction.Per per) {
        return "USES." + (per == null ? "" : per.name()) + "." + actionId;
    }

    private static TraitAction withUses(TraitAction a, TraitState st) {
        if (a.maxUses() <= 0) return a;
        int left = Math.max(0, a.maxUses() - st.get(usesKey(a.id(), a.per())));
        TraitAction out = a.withUsesLeft(left);
        return left == 0 && out.available() ? out.unavailable("Usos esgotados") : out;
    }

    /**
     * Os traços da ficha para o front, um por linha da ficha. Botões de um traço concedido vêm como "CHAVE/id".
     * Sem privilégio (outro jogador) não há contadores nem botões.
     */
    public List<TraitView> views(Actor self, boolean inCombat, boolean privileged, int round) {
        CharacterSheet s = self.sheet();
        if (s == null || s.getTraits() == null) return List.of();
        List<Owned> owned = owned(self);
        ActionCtx ctx = ActionCtx.of(self, inCombat, true, round);
        return s.getTraits().stream().map(t -> {
            TraitPlugin own = find(t.getTraitKey()).orElse(null);
            List<TraitCounter> counters = new ArrayList<>();
            List<TraitAction> actions = new ArrayList<>();
            if (privileged) {
                for (Owned o : owned) {
                    if (o.row() != t) continue;
                    String key = o.plugin().key();
                    counters.addAll(counters(ctx, key));
                    boolean granted = !key.equals(t.getTraitKey());
                    actions(ctx, key).forEach(a -> actions.add(granted ? a.withId(key + "/" + a.id()) : a));
                }
            }
            return new TraitView(t.getId(), t.getTraitKey(), t.getName(), t.getRarity(),
                    own == null ? Coverage.TEXT : own.coverage(), own == null ? null : own.note(), counters, actions);
        }).toList();
    }

    // ---------- atalhos de mods usados em várias regras ----------

    public int carryKg(CharacterSheet s) {
        return SheetRules.carryKg(s, mods(s).carryFactor());
    }

    public boolean overloaded(CharacterSheet s) {
        return SheetRules.overloaded(s, mods(s).carryFactor());
    }

    /** Pontos de Desgaste que valem para a faixa (o traço adia as faixas). */
    public int fatiguePoints(CharacterSheet s, boolean mental) {
        TraitMods m = mods(s);
        return mental ? Math.max(0, s.getMentalFatigue() - m.mentalBandShift())
                : Math.max(0, s.getPhysicalFatigue() - m.physicalBandShift());
    }

    public int weightMod(CharacterSheet s) {
        return SheetRules.weightMod(s.getWeightKg()) + mods(s).weightModBonus();
    }

    /** SP que dá para gastar: com piso negativo de traço, vai além do zero. */
    public int spendableSp(CharacterSheet s) {
        return s.getCurrentSp() + mods(s).spFloor();
    }

    public boolean ambidextrous(CharacterSheet s) {
        return s.getDominance() == Dominance.AMBIDEXTROUS || mods(s).ambidextrous();
    }

    /** O botão (inclusive "CHAVE/id" de traço concedido), com a chave que o executa. */
    public Optional<Map.Entry<String, TraitAction>> action(ActionCtx c, String key, String actionId) {
        int slash = actionId.indexOf('/');
        if (slash >= 0) {
            String granted = actionId.substring(0, slash);
            if (!grants(c.self(), key, granted)) return Optional.empty();
            return action(c, granted, actionId.substring(slash + 1));
        }
        return actions(c, key).stream().filter(a -> a.id().equals(actionId)).findFirst().map(a -> Map.entry(key, a));
    }

    /**
     * Valida contra a lista do servidor, conta o uso e chama o plugin. Devolve a ação (com os custos oficiais) para
     * o chamador cobrar PA/SP.
     */
    public TraitAction use(ActionCtx c, String key, String actionId, Actor target, String option, int quantity,
                           TraitPort port) {
        int slash = actionId.indexOf('/');
        if (slash >= 0) {
            // botão de traço concedido: só vale se quem concede for o traço informado
            String granted = actionId.substring(0, slash);
            if (!grants(c.self(), key, granted)) {
                throw new IllegalArgumentException("Ação de traço indisponível");
            }
            return use(c, granted, actionId.substring(slash + 1), target, option, quantity, port);
        }
        TraitAction a = actions(c, key).stream().filter(x -> x.id().equals(actionId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Ação de traço indisponível"));
        if (!a.available()) throw new IllegalArgumentException(a.reason());
        if (!a.options().isEmpty() && a.options().stream().noneMatch(o -> o.id().equals(option) || o.id().startsWith("@"))) {
            throw new IllegalArgumentException("Opção inválida");
        }
        if (quantity < 0 || quantity > a.maxQuantity()) throw new IllegalArgumentException("Quantidade inválida");
        if (a.target() != TraitAction.Target.NONE) {
            if (target == null) throw new IllegalArgumentException("Escolha um alvo");
            boolean ally = target.team() != null && target.team().equals(c.self().team());
            if ((a.target() == TraitAction.Target.ALLY && !ally) || (a.target() == TraitAction.Target.ENEMY && ally)) {
                throw new IllegalArgumentException("Alvo inválido");
            }
        }
        Owned o = owned(c.self()).stream().filter(x -> x.plugin().key().equals(key)).findFirst().orElseThrow();
        if (a.maxUses() > 0) usesState(c, o, a.per()).add(usesKey(a.id(), a.per()), 1);
        o.plugin().use(actionId, new UseCtx(c.self(), target, option, quantity, combatState(c.self(), o),
                sheetState(o), port, campaignTraits(c.self().sheet())));
        return a;
    }

    /** Zera os contadores de uso daquele período (TURN/ROUND no combate, REST na ficha). */
    public void resetUses(Actor a, TraitAction.Per per) {
        String mark = "USES." + per.name() + ".";
        for (Owned o : owned(a)) {
            TraitState st = per == TraitAction.Per.REST ? sheetState(o) : combatState(a, o);
            st.view().keySet().stream().filter(k -> k.startsWith(mark)).toList().forEach(st::remove);
        }
    }
}
