package com.tatakai.manager.sheet.service.rules;

import com.tatakai.manager.trait.plugin.TraitMods;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.DoseEntry;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Regra de Dose e Colaterais adiados (Consumíveis, §54). O "dia" da Dose vai até o próximo Repouso.
 * Repetir o mesmo consumível de Dose no dia dobra o Colateral daquela dose.
 */
public final class DoseRules {

    public static final String ANALGESICO = "ANALGESICO";
    public static final String CALMANTE = "CALMANTE";
    public static final String POMADA = "POMADA";
    public static final String TERMOGENICO = "TERMOGENICO";
    public static final String ENERGETICO = "ENERGETICO";
    public static final String KIT_CUTMAN = "KIT_CUTMAN";
    public static final String PRE_TREINO = "PRE_TREINO";
    public static final String ANFETAMINA = "ANFETAMINA";
    public static final String ESTIMULANTE = "ESTIMULANTE";
    public static final String ADRENALINA_SINTETICA = "ADRENALINA_SINTETICA";

    /** Consumíveis com uso pela ficha (fora de combate). */
    public static final Set<String> SHEET_USE = Set.of(ANALGESICO, CALMANTE, POMADA, TERMOGENICO, ENERGETICO, KIT_CUTMAN,
            "CREATINA", "ANFETAMINA", "CICLO_LEVE", "CICLO_PESADO", "HORMONIO", "SANGUE_TURBINADO", "QUEIMADOR",
            "BOMBA_VETERINARIO");
    public static final Set<String> DOSES = Set.of(ANALGESICO, CALMANTE, POMADA, TERMOGENICO, ENERGETICO,
            PRE_TREINO, ANFETAMINA, ESTIMULANTE, ADRENALINA_SINTETICA);
    /** Consumíveis de Treino: não funcionam duas vezes no mesmo dia. */
    public static final Set<String> TRAINING = Set.of(POMADA, TERMOGENICO);

    private DoseRules() {
    }

    public static int count(List<DoseEntry> doses, String key) {
        return doses == null ? 0 : doses.stream().filter(d -> d.key().equals(key)).mapToInt(DoseEntry::count).sum();
    }

    /** Multiplicador do Colateral da dose que vai ser tomada agora (2 se já houve dose igual no dia). */
    public static int factor(List<DoseEntry> doses, String key) {
        return count(doses, key) > 0 ? 2 : 1;
    }

    /** Registra mais uma dose; `masked` soma ao que o Analgésico já escondia. */
    public static List<DoseEntry> take(List<DoseEntry> doses, String key, int masked) {
        List<DoseEntry> out = new ArrayList<>();
        boolean found = false;
        for (DoseEntry d : doses == null ? List.<DoseEntry>of() : doses) {
            if (d.key().equals(key)) {
                out.add(new DoseEntry(key, d.count() + 1, d.masked() + masked, d.spent()));
                found = true;
            } else {
                out.add(d);
            }
        }
        if (!found) out.add(new DoseEntry(key, 1, masked, false));
        return out;
    }

    /**
     * Toma uma Dose: muta o Desgaste e as `doses` da ficha de quem recebeu e devolve o texto do resultado. Efeitos
     * de combate (Adrenalina, condições) são do chamador.
     */
    public static String apply(CharacterSheet s, String key) {
        return apply(s, key, TraitMods.NONE);
    }

    /** `mods` de traço: sem Colateral e/ou Dose repetida com efeito integral. */
    public static String apply(CharacterSheet s, String key, TraitMods mods) {
        List<DoseEntry> doses = s.getDoses() == null ? List.of() : s.getDoses();
        int factor = factor(doses, key);
        if (TRAINING.contains(key) && factor > 1 && !mods.fullRepeatDose()) {
            throw new InvalidCharacterSheetException("Consumível de Treino não funciona duas vezes no mesmo dia");
        }
        int masked = 0;
        String result = switch (key) {
            case ANALGESICO -> {
                masked = Math.min(2, s.getPhysicalFatigue());
                s.setPhysicalFatigue(s.getPhysicalFatigue() - masked);
                yield "ignora " + masked + " de Desgaste Físico até o Repouso";
            }
            case POMADA -> {
                if (s.getPhysicalFatigue() <= 0) throw new InvalidCharacterSheetException("Sem Desgaste Físico para tratar");
                s.setPhysicalFatigue(s.getPhysicalFatigue() - 1);
                boolean hurt = s.getInjuries() != null && s.getInjuries().stream().anyMatch(SheetRules::injuryActive);
                yield "−1 Desgaste Físico" + (hurt
                        ? " (Mestre: não vale em membro com ferimento que prejudique o treino)" : "");
            }
            case TERMOGENICO -> {
                if (mods.noNonBombCollateral()) yield "sem Colateral";
                s.setMentalFatigue(s.getMentalFatigue() + 1);
                yield "+1 Desgaste Mental; desvantagem em Iniciativa até o Repouso";
            }
            case CALMANTE -> "o próximo Repouso remove +1 Desgaste Mental";
            case ENERGETICO -> "+1 Iniciativa e +1 Adrenalina no próximo combate";
            case ANFETAMINA -> "+2 Adrenalina e +2 Iniciativa; próximo Repouso um grau pior";
            case PRE_TREINO -> "próximo Repouso um grau pior e +1 Desgaste Mental";
            case ESTIMULANTE -> "+2 Desgaste Físico ao fim do efeito";
            case ADRENALINA_SINTETICA -> "+1 Desgaste Físico e +1 Mental ao fim do combate";
            default -> throw new InvalidCharacterSheetException("Consumível sem Dose: " + key);
        };
        s.setDoses(new ArrayList<>(take(doses, key, masked)));
        return factor > 1 && !mods.noNonBombCollateral() ? result + " (dose repetida: Colateral dobrado)" : result;
    }

    /**
     * O que o Repouso cobra/devolve: `masked` (Desgaste Físico escondido, volta antes da recuperação), `collateral`
     * (Desgaste Físico somado depois dela), `mentalRecovery` (Mental removido a mais), `restDegrees` (graus que o
     * Repouso piora) e `mentalCollateral` (Mental somado).
     */
    public record RestEffect(int masked, int collateral, int mentalRecovery, int restDegrees, int mentalCollateral) {
    }

    public static RestEffect onRest(List<DoseEntry> doses, boolean noCollateral) {
        RestEffect e = onRest(doses);
        return noCollateral ? new RestEffect(e.masked(), 0, e.mentalRecovery(), 0, 0) : e;
    }

    public static RestEffect onRest(List<DoseEntry> doses) {
        if (doses == null) return new RestEffect(0, 0, 0, 0, 0);
        int masked = 0;
        int collateral = 0;
        for (DoseEntry d : doses) {
            masked += d.masked();
            if (ANALGESICO.equals(d.key()) || ENERGETICO.equals(d.key())) collateral += collateral(d.count());
        }
        int preWorkout = collateral(count(doses, PRE_TREINO));
        return new RestEffect(masked, collateral, count(doses, CALMANTE) > 0 ? 1 : 0,
                preWorkout + collateral(count(doses, ANFETAMINA)), preWorkout);
    }

    /** Colateral de 1 por dose, dobrado a partir da 2ª no dia: 1, 3, 5... */
    static int collateral(int count) {
        return count <= 0 ? 0 : 2 * count - 1;
    }

    /** Calmante e Termogênico: desvantagem em Iniciativa até o fim do dia. */
    public static boolean initiativeDisadvantage(List<DoseEntry> doses) {
        return count(doses, CALMANTE) > 0 || count(doses, TERMOGENICO) > 0;
    }

    private static boolean pending(List<DoseEntry> doses, String key) {
        return doses != null && doses.stream().anyMatch(d -> key.equals(d.key()) && !d.spent());
    }

    /** Energético (+1) e Anfetamina (+2) ainda não usados num combate do dia. */
    public static int initiativeBonus(List<DoseEntry> doses) {
        return (pending(doses, ENERGETICO) ? 1 : 0) + (pending(doses, ANFETAMINA) ? 2 : 0);
    }

    public static int startAdrenaline(List<DoseEntry> doses) {
        return initiativeBonus(doses);
    }

    /** Marca como já usadas num combate as doses dadas. */
    public static List<DoseEntry> spend(List<DoseEntry> doses, Set<String> keys) {
        return doses.stream().map(d -> keys.contains(d.key())
                ? new DoseEntry(d.key(), d.count(), d.masked(), true) : d).toList();
    }

    public static List<DoseEntry> spendEnergy(List<DoseEntry> doses) {
        return spend(doses, Set.of(ENERGETICO, ANFETAMINA));
    }
}
