package com.tatakai.manager.roll.service.rules;

import com.tatakai.manager.roll.entity.RollVariable;
import com.tatakai.manager.sheet.entity.FatigueBand;
import com.tatakai.manager.sheet.service.rules.SheetRules;

import java.util.List;

/** Regras puras de rolagem (F5, PLANO §20.1). Sem Spring, sem aleatoriedade. */
public final class RollRules {

    private RollRules() {
    }

    /** Dados de dano: termo principal (`count`d`sides`) e termos extras somados (ex.: 1d12+1d4, 2d10+1d4). */
    public record Dice(int count, int sides, List<Dice> plus) {
        public Dice(int count, int sides) {
            this(count, sides, List.of());
        }

        public Dice {
            plus = plus == null ? List.of() : List.copyOf(plus);
        }

        /** Todos os termos simples, o principal primeiro. */
        public List<Dice> terms() {
            List<Dice> out = new java.util.ArrayList<>();
            out.add(new Dice(count, sides));
            out.addAll(plus);
            return out;
        }

        /** Escala de Dano: multiplica a quantidade de cada termo. */
        public Dice scaled(int factor) {
            return new Dice(count * factor, sides, plus.stream().map(d -> d.scaled(factor)).toList());
        }

        /** Soma outro termo (ex.: Dado Adicional de técnica armada). */
        public Dice with(Dice extra) {
            List<Dice> l = new java.util.ArrayList<>(plus);
            l.addAll(extra.terms());
            return new Dice(count, sides, l);
        }

        public String text() {
            StringBuilder b = new StringBuilder(count + "d" + sides);
            for (Dice d : plus) b.append('+').append(d.count()).append('d').append(d.sides());
            return b.toString();
        }

        /** "2d10 + 1d4" → Dice; null/vazio → null. */
        public static Dice parse(String text) {
            if (text == null || text.isBlank()) return null;
            List<Dice> terms = new java.util.ArrayList<>();
            for (String t : text.replace(" ", "").toLowerCase().split("[+-]")) {
                if (!t.matches("\\d+d\\d+")) continue; // número e atributo: ver damageExtras
                String[] p = t.split("d");
                terms.add(new Dice(Integer.parseInt(p[0]), Integer.parseInt(p[1])));
            }
            if (terms.isEmpty()) return null;
            return new Dice(terms.get(0).count(), terms.get(0).sides(), terms.subList(1, terms.size()));
        }
    }

    /** Parcela fixa da equação de dano: número (variable nulo) ou variável da ficha (value = +1/−1). */
    public record Extra(RollVariable variable, int value) {}

    private static final java.util.Map<String, RollVariable> DAMAGE_VARIABLES = java.util.Map.of("FOR", RollVariable.STR,
            "DES", RollVariable.DEX, "CON", RollVariable.CON, "INT", RollVariable.INT, "CAR", RollVariable.CHA,
            "MEN", RollVariable.MEN, "TAL", RollVariable.TAL, "PESO", RollVariable.WEIGHT);
    private static final java.util.regex.Pattern EXTRA =
            java.util.regex.Pattern.compile("([+-])(\\d+(?![\\ddD])|[A-Za-z]{2,})");

    /** Tudo que não é dado numa equação como "2d6+3+FOR". */
    public static List<Extra> damageExtras(String text) {
        List<Extra> out = new java.util.ArrayList<>();
        if (text == null) return out;
        var m = EXTRA.matcher(text.replace(" ", ""));
        while (m.find()) {
            int sign = m.group(1).equals("-") ? -1 : 1;
            RollVariable v = DAMAGE_VARIABLES.get(m.group(2).toUpperCase());
            if (v != null) out.add(new Extra(v, sign));
            else if (m.group(2).matches("\\d+")) out.add(new Extra(null, sign * Integer.parseInt(m.group(2))));
        }
        return out;
    }

    /** Degraus de Dado da Criação Marcial: 1d4 … 1d12, 1d12+1d4, 1d12+1d6, 1d12+1d8, 2d12. */
    private static final Dice[] SCALE = {
            new Dice(1, 4), new Dice(1, 6), new Dice(1, 8), new Dice(1, 10), new Dice(1, 12),
            new Dice(1, 12, List.of(new Dice(1, 4))), new Dice(1, 12, List.of(new Dice(1, 6))),
            new Dice(1, 12, List.of(new Dice(1, 8))), new Dice(2, 12)};

    public static final int CRIT_MARGIN = 20;

    public static int clampAdvantage(int n) {
        return Math.max(-3, Math.min(3, n));
    }

    /** Quantidade de d20 rolados: 2 com vantagem/desvantagem líquida, senão 1. */
    public static int d20Count(int net) {
        return net == 0 ? 1 : 2;
    }

    /** Maior de 2d20 com vantagem, menor com desvantagem, único d20 sem. */
    public static int pickNatural(int net, List<Integer> d20s) {
        if (net > 0) return Math.max(d20s.get(0), d20s.get(1));
        if (net < 0) return Math.min(d20s.get(0), d20s.get(1));
        return d20s.get(0);
    }

    /** Bônus somado ao total: +min(n−1,2) com vantagem, −min(|n|−1,2) com desvantagem. */
    public static int advantageBonus(int net) {
        if (net >= 1) return Math.min(net - 1, 2);
        if (net <= -1) return -Math.min(-net - 1, 2);
        return 0;
    }

    public static boolean critical(int natural, int critMargin) {
        return natural >= critMargin && !fumble(natural); // 1 natural é sempre falha, mesmo com Crítico Garantido
    }

    public static boolean fumble(int natural) {
        return natural == 1;
    }

    /** Escala de dado da técnica pelo degrau (qtd. de "Dado Maior"), limitado a 0..8. */
    public static Dice diceScale(int degree) {
        return SCALE[Math.max(0, Math.min(8, degree))];
    }

    /** Um degrau acima na escala; fora dela (ou no topo) fica como está. */
    public static Dice stepUp(Dice d) {
        for (int i = 0; i < SCALE.length - 1; i++) {
            if (SCALE[i].equals(d)) return SCALE[i + 1];
        }
        return d;
    }

    /** Penalidade de acerto/teste pelo Desgaste da trilha: Cansado −1, Esgotado −2, Exaurido/Colapso −3. */
    public static int fatiguePenalty(FatigueBand band) {
        return switch (band) {
            case RESTED -> 0;
            case TIRED -> -1;
            case DRAINED -> -2;
            case EXHAUSTED, COLLAPSE -> -3;
        };
    }

    /** Gasto de SP exibido: base − 2 por COST (mín. 0) + 2/4/6 do Desgaste Físico. */
    public static int spCost(Integer base, int costBonuses, FatigueBand physical) {
        int c = Math.max(0, (base == null ? 0 : base) - 2 * costBonuses);
        return c - 2 * fatiguePenalty(physical);
    }

    /** E do dano: floor(FOR/30) + 1 se a técnica tem APEX. */
    public static int strengthExtra(int str, boolean apex) {
        return Math.max(0, str) / 30 + (apex ? 1 : 0);
    }

    /** Modificador de atributo tratando atributo 0 (mod nulo) como 0. */
    public static int modOrZero(int attr) {
        Integer m = SheetRules.mod(attr);
        return m == null ? 0 : m;
    }

    /** Precisão de base em Esboço vale metade (floor). */
    public static int sketchHalf(int qty, boolean sketch) {
        return sketch ? qty / 2 : qty;
    }

    public static String signed(int v) {
        return v >= 0 ? "+" + v : String.valueOf(v);
    }

    /** Resultado dos ajustes de equação: parcelas finais e dados extras de dano. */
    public record Adjusted(List<com.tatakai.manager.roll.entity.RollPart> hit,
                           List<com.tatakai.manager.roll.entity.RollPart> damage, List<Dice> extraDamageDice) {}

    private static final java.util.Set<Integer> DIE_SIDES = java.util.Set.of(2, 3, 4, 6, 8, 10, 12, 20);

    /**
     * Aplica os ajustes do jogador/Mestre à equação (RN: tudo entra antes da % da reação). Variáveis vêm resolvidas do
     * servidor; números e dados ficam marcados como editados.
     */
    public static Adjusted applyAdjustments(List<com.tatakai.manager.roll.entity.RollPart> hit,
                                            List<com.tatakai.manager.roll.entity.RollPart> damage,
                                            List<com.tatakai.manager.roll.dto.request.RollAdjustment> adjustments,
                                            java.util.Map<com.tatakai.manager.roll.entity.RollVariable, Integer> vars,
                                            java.util.function.IntUnaryOperator die) {
        var h = new java.util.ArrayList<>(hit);
        var d = new java.util.ArrayList<>(damage);
        var extra = new java.util.ArrayList<Dice>();
        for (var a : adjustments == null ? List.<com.tatakai.manager.roll.dto.request.RollAdjustment>of() : adjustments) {
            boolean isHit = "HIT".equals(a.part());
            var list = isHit ? h : d;
            switch (a.kind()) {
                case VALUE -> {
                    if (a.label() == null || a.label().isBlank() || a.value() == null) {
                        throw new com.tatakai.manager.roll.exception.InvalidRollException("Ajuste com número exige rótulo e valor");
                    }
                    list.add(new com.tatakai.manager.roll.entity.RollPart(a.part(), a.label().strip(), a.value(), null, true));
                }
                case VARIABLE -> {
                    int mult = a.value() == null ? 1 : a.value();
                    if (a.variable() == null || mult == 0 || Math.abs(mult) > 3) {
                        throw new com.tatakai.manager.roll.exception.InvalidRollException("Variável ou multiplicador inválido");
                    }
                    String name = a.variable().label();
                    list.add(new com.tatakai.manager.roll.entity.RollPart(a.part(),
                            mult == 1 ? name : mult + "×" + name, vars.getOrDefault(a.variable(), 0) * mult, null, true));
                }
                case DICE -> {
                    int n = a.value() == null ? 0 : a.value();
                    if (a.sides() == null || !DIE_SIDES.contains(a.sides()) || n == 0 || Math.abs(n) > 10) {
                        throw new com.tatakai.manager.roll.exception.InvalidRollException("Dado do ajuste inválido");
                    }
                    if (!isHit) {
                        if (n < 0) throw new com.tatakai.manager.roll.exception.InvalidRollException("Dado de dano não pode ser negativo");
                        extra.add(new Dice(n, a.sides()));
                    } else {
                        List<Integer> faces = new java.util.ArrayList<>();
                        for (int i = 0; i < Math.abs(n); i++) faces.add(die.applyAsInt(a.sides()));
                        int sum = faces.stream().mapToInt(Integer::intValue).sum() * Integer.signum(n);
                        list.add(new com.tatakai.manager.roll.entity.RollPart("HIT",
                                (n < 0 ? "-" : "") + Math.abs(n) + "d" + a.sides(), sum, faces, true));
                    }
                }
                case REMOVE -> {
                    int at = -1;
                    for (int i = 0; i < list.size(); i++) {
                        if (list.get(i).source().equals(a.label()) && list.get(i).dice() == null) { at = i; break; }
                    }
                    if (at < 0) throw new com.tatakai.manager.roll.exception.InvalidRollException(
                            "Parcela \"" + a.label() + "\" não existe nesta equação");
                    list.set(at, list.get(at).withValue(0));
                }
            }
        }
        return new Adjusted(h, d, extra);
    }
}
