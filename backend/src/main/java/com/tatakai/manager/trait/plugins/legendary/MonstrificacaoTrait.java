package com.tatakai.manager.trait.plugins.legendary;

import com.tatakai.manager.combat.entity.BasicAttack;
import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.service.rules.SheetRules;
import com.tatakai.manager.trait.plugin.ActionCtx;
import com.tatakai.manager.trait.plugin.Contribution;
import com.tatakai.manager.trait.plugin.Coverage;
import com.tatakai.manager.trait.plugin.EventCtx;
import com.tatakai.manager.trait.plugin.Query;
import com.tatakai.manager.trait.plugin.TraitAction;
import com.tatakai.manager.trait.plugin.TraitCounter;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.trait.plugin.TraitState;
import com.tatakai.manager.trait.plugin.UseCtx;
import com.tatakai.manager.trait.plugins.BaseTrait;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MonstrificacaoTrait extends BaseTrait {

    public MonstrificacaoTrait() {
        super("MONSTRIFICACAO", Coverage.PARTIAL,
                "Forma Monstro, Marcas, Estágios e a maioria das mutações. Sangue Ácido, Anatomia Deslocada e as desvantagens de Estágio ficam com o Mestre.");
    }

    private static final List<TraitAction.Option> MUTATIONS = List.of(o("CARAPACA", "Carapaça Óssea"),
            o("ESPINHOS", "Espinhos Dérmicos"), o("ORGAOS", "Órgãos Duplicados"), o("CRANIO", "Crânio de Aríete"),
            o("PULMAO", "Pulmão de Fera"), o("SANGUE_ACIDO", "Sangue Ácido"), o("ARTICULACOES", "Articulações Reversas"),
            o("GARGANTA", "Garganta Couraçada"), o("ANATOMIA", "Anatomia Deslocada"), o("COURO", "Couro Curtido"));
    private static final List<TraitAction.Option> VT = List.of(o("STR", "+2 Força"), o("CON", "+2 Constituição"),
            o("HP", "+6 HP máximo"), o("SP", "+6 SP máximo"));

    private static TraitAction.Option o(String id, String label) {
        return new TraitAction.Option(id, label);
    }

    @Override
    public List<TraitAction> actions(ActionCtx c) {
        var s = c.self().sheet();
        TraitAction form = TraitAction.button("FORMA", "Forma Monstro").cost(1, 0).uses(1, TraitAction.Per.COMBAT);
        if (c.combat().get("FORMA") > 0) form = form.unavailable("Já transformado");
        else if (!SheetRules.criticalState(s.getCurrentHp(), s.getHpMax())) form = form.unavailable("Só em Estado Crítico");
        TraitAction mutation = TraitAction.button("MUTACAO", "Mutação (1º Repouso)").outOfCombat().forMaster()
                .options(MUTATIONS.stream().filter(m -> c.sheet().get("MUT." + m.id()) < 3).toList(), 0);
        TraitAction vt = TraitAction.button("VT", "Pontos de Estágio").outOfCombat().options(VT, 0);
        if (c.sheet().get("VT") <= 0) vt = vt.unavailable("Nenhum ponto pendente");
        return List.of(form, mutation, vt);
    }

    @Override
    public void use(String actionId, UseCtx c) {
        var st = c.sheet();
        switch (actionId) {
            case "FORMA" -> {
                c.combat().put("FORMA", 2 + st.get("ESTAGIO"));
                c.port().tempHp(c.self(), c.self().sheet().getHpMax() / 4);
            }
            case "MUTACAO" -> {
                st.add("MUT." + c.option(), 1);
                mark(st);
            }
            case "VT" -> {
                st.add("VT", -1);
                switch (c.option()) {
                    case "STR" -> c.port().attribute(Attribute.STR, 2);
                    case "CON" -> c.port().attribute(Attribute.CON, 2);
                    default -> c.port().maxResource(c.option(), 6);
                }
            }
            default -> throw new IllegalArgumentException("Ação desconhecida");
        }
    }

    /** +1 Marca; a cada 3, um Estágio (até 4) com um ponto para distribuir. */
    private static void mark(TraitState st) {
        st.add("MARCAS", 1);
        if (st.get("MARCAS") % 3 == 0 && st.get("ESTAGIO") < 4) {
            st.add("ESTAGIO", 1);
            st.add("VT", 1);
        }
    }

    private static int grade(TraitState sheet, TraitState combat, String mutation) {
        int g = sheet == null ? 0 : sheet.get("MUT." + mutation);
        if (g == 0) return 0;
        return combat != null && combat.get("FORMA") > 0 ? Math.min(4, g + 1) : g;
    }

    @Override
    public void on(TraitEvent ev, EventCtx c) {
        var st = c.combat();
        boolean formed = st.get("FORMA") > 0;
        switch (ev) {
            case TURN_START -> {
                if (st.get("FORMA") == 1) {
                    end(c);
                } else if (formed) {
                    st.add("FORMA", -1);
                    int heal = c.port().roll("1d6", "Carne Viva") + RollRules.modOrZero(c.self().sheet().getCon())
                            + 2 * c.sheet().get("ESTAGIO");
                    if (heal > 0) c.port().hp(c.self(), heal);
                    c.port().closeWound(c.self());
                }
                int organs = grade(c.sheet(), st, "ORGAOS");
                if (organs > 0 && c.self().sheet().getCurrentHp() < c.self().sheet().getHpMax()) {
                    c.port().hp(c.self(), 2 * organs);
                }
                int lung = grade(c.sheet(), st, "PULMAO");
                if (lung > 0) c.port().sp(c.self(), 2 * lung);
            }
            case HIT -> {
                if (formed && BasicAttack.SOCO.name().equals(c.detail()) && c.other() != null) {
                    c.port().openWounds(c.other(), 1);
                }
            }
            case GOT_HIT -> {
                // golpe contundente conta como desarmado
                int spikes = grade(c.sheet(), st, "ESPINHOS");
                if (spikes > 0 && "BLUNT".equals(c.detail()) && c.other() != null) {
                    int damage = 0;
                    for (int i = 0; i < spikes; i++) damage += c.port().roll("1d4", "Espinhos Dérmicos");
                    c.port().hp(c.other(), -damage);
                    c.port().openWounds(c.other(), 1);
                }
            }
            case COMBAT_END -> {
                if (formed) end(c);
            }
            default -> { }
        }
    }

    private void end(EventCtx c) {
        c.combat().put("FORMA", 0);
        c.port().tempHp(c.self(), 0);
        c.port().physicalFatigue(2);
        mark(c.sheet());
    }

    @Override
    public void modify(Query q, Contribution out) {
        if (q.role() != Query.Role.SELF || q.combat() == null) return;
        boolean formed = q.combat().get("FORMA") > 0;
        int stage = q.sheet() == null ? 0 : q.sheet().get("ESTAGIO");
        var s = q.self().sheet();
        int fury = 6 + 2 * stage;
        switch (q.kind()) {
            case ATTACK_HIT -> {
                if (formed && q.attribute() == Attribute.STR) out.part("HIT", gain(s.getStr(), fury));
            }
            case ATTACK_DAMAGE -> {
                if (formed && !q.armed()) out.part("DAMAGE", gain(s.getStr(), fury));
                if (formed && q.basic() == BasicAttack.SOCO) out.die(1, 6);
                int skull = grade(q.sheet(), q.combat(), "CRANIO");
                if (skull > 0 && q.basic() == BasicAttack.CABECADA) out.die(skull, 6);
            }
            case ATTRIBUTE_TEST -> {
                if (formed && (q.attribute() == Attribute.STR || q.attribute() == Attribute.CON)) {
                    out.part("HIT", gain(q.attribute() == Attribute.STR ? s.getStr() : s.getCon(), fury));
                }
            }
            case INCOMING_DAMAGE -> incoming(q, out, formed, stage);
            case ESCAPE -> {
                int joints = grade(q.sheet(), q.combat(), "ARTICULACOES");
                if (joints > 0 && ("AGARRADO".equals(q.detail()) || "IMOBILIZADO".equals(q.detail()))) {
                    out.part("HIT", 2 * joints);
                }
                int throat = grade(q.sheet(), q.combat(), "GARGANTA");
                if (throat > 0 && "ESTRANGULADO".equals(q.detail())) out.part("HIT", 2 * throat);
            }
            default -> { }
        }
    }

    private void incoming(Query q, Contribution out, boolean formed, int stage) {
        String detail = q.detail();
        if (detail != null && detail.startsWith("PQ:")) {
            int skull = grade(q.sheet(), q.combat(), "CRANIO");
            if (skull > 0) out.reduction(skull, "Crânio de Aríete");
            return;
        }
        String type = q.damageType();
        if ("ENV".equals(type)) {
            if (grade(q.sheet(), q.combat(), "COURO") > 0) out.damageFactor(0.5);
            return;
        }
        if (type == null) return;
        if (formed) out.reduction(1 + stage, "Garras e Couro " + (1 + stage));
        int shell = grade(q.sheet(), q.combat(), "CARAPACA");
        if (shell > 0 && "BLUNT".equals(type)) out.reduction(2 * shell, "Carapaça Óssea " + 2 * shell);
    }

    private static int gain(int attribute, int bonus) {
        return RollRules.modOrZero(attribute + bonus) - RollRules.modOrZero(attribute);
    }

    @Override
    public List<TraitCounter> counters(ActionCtx c) {
        return List.of(new TraitCounter("MARCAS", "Marcas", c.sheet().get("MARCAS"), 12),
                new TraitCounter("ESTAGIO", "Estágio", c.sheet().get("ESTAGIO"), 4));
    }
}
