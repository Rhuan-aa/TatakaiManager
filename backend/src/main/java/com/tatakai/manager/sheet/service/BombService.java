package com.tatakai.manager.sheet.service;

import com.tatakai.manager.trait.service.TraitRegistry;
import com.tatakai.manager.trait.plugin.TraitEvent;
import com.tatakai.manager.campaign.entity.OptionalRule;
import com.tatakai.manager.campaign.service.CampaignRuleService;
import com.tatakai.manager.catalog.service.ConsumableCatalog;
import com.tatakai.manager.roll.entity.RollChannel;
import com.tatakai.manager.roll.service.RollService;
import com.tatakai.manager.sheet.entity.ActivityCategory;
import com.tatakai.manager.sheet.entity.ActorRole;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.BodyPart;
import com.tatakai.manager.sheet.entity.BombState;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.sheet.entity.FatigueBand;
import com.tatakai.manager.sheet.entity.InjurySeverity;
import com.tatakai.manager.sheet.entity.InjuryType;
import com.tatakai.manager.sheet.entity.PermanentInjury;
import com.tatakai.manager.sheet.exception.InvalidCharacterSheetException;
import com.tatakai.manager.sheet.exception.SheetEntryNotFoundException;
import com.tatakai.manager.sheet.service.rules.BombRules;
import com.tatakai.manager.sheet.service.rules.SheetRules;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Bombas (§55): Ciclos, Bombas de Luta, Pressão, Consequências e o relógio por dia processado. Não persiste a ficha. */
@Service
public class BombService {

    private static final String TENDON = "Tendão Rompido (bomba)";
    private static final String LIVER = "Fígado Sobrecarregado (bomba)";
    private static final Set<String> PHYSICAL = Set.of("STR", "DEX", "CON");

    private final ConsumableCatalog catalog = new ConsumableCatalog();
    private final RollService rolls;
    private final SheetActivityLogService activityLog;
    private final CampaignRuleService ruleService;
    private final TraitRegistry traits;

    public BombService(RollService rolls, SheetActivityLogService activityLog, CampaignRuleService ruleService,
                       TraitRegistry traits) {
        this.traits = traits;
        this.rolls = rolls;
        this.activityLog = activityLog;
        this.ruleService = ruleService;
    }

    // ---------- Bombas de Ciclo e Creatina ----------

    public String startCycle(CharacterSheet s, String key, String option, UUID actorId, ActorRole role) {
        BombState b = BombRules.of(s);
        String name = name(key);
        if (b.getCycles().stream().anyMatch(c -> key.equals(c.getKey()))) {
            throw new InvalidCharacterSheetException(name + " já está em uso");
        }
        Set<String> choices = switch (key) {
            case "CICLO_LEVE" -> Set.of("STR", "DEX");
            case "HORMONIO" -> PHYSICAL;
            default -> Set.of();
        };
        if (!choices.isEmpty() && (option == null || !choices.contains(option))) {
            throw new InvalidCharacterSheetException("Escolha o atributo do Ciclo: " + String.join(", ", choices));
        }
        if ("HORMONIO".equals(key) && BombRules.growthGain(b.getGrowthLimiter()) == 0) {
            throw new InvalidCharacterSheetException("O Hormônio já deu o máximo de +9 de Limitador");
        }
        boolean adulterated = "BOMBA_VETERINARIO".equals(key) && roll(s, "1d6", name + ": produto adulterado?", 0, actorId, role) <= 2;
        boolean stacked = !b.getCycles().isEmpty();
        b.getCycles().forEach(c -> c.setStacked(true));
        b.getCycles().add(BombState.Cycle.builder().id(UUID.randomUUID()).key(key)
                .choice(choices.isEmpty() ? null : option).daysLeft(BombRules.CYCLE_DAYS).adulterated(adulterated)
                .stacked(stacked).strained(strained(s)).build());
        resetClean(b);
        s.setBombs(b);
        return name + ": Ciclo de " + BombRules.CYCLE_DAYS + " dias" + (adulterated ? " (produto adulterado: sem ganho)" : "")
                + ". Exige treinar no Ciclo e Padrão de Vida Simples";
    }

    /** Pote de 1 semana: o gatilho em combate fica no VitalService. */
    public String openCreatine(CharacterSheet s) {
        BombState b = BombRules.of(s);
        var active = b.getEffects().stream().filter(e -> "CREATINA".equals(e.getKind())).findFirst();
        if (active.isPresent() && Objects.equals(active.get().getDaysLeft(), BombRules.CYCLE_DAYS)) {
            throw new InvalidCharacterSheetException("Consumível de Treino não funciona duas vezes no mesmo dia");
        }
        if (active.isEmpty()) s.setWeightKg(Math.round((s.getWeightKg() + 0.2) * 10) / 10.0);
        renew(b, "CREATINA", BombRules.CYCLE_DAYS);
        s.setBombs(b);
        return "Creatina por " + BombRules.CYCLE_DAYS + " dias" + (active.isEmpty() ? " (+0,2 kg)" : "");
    }

    // ---------- Bombas de Luta ----------

    public void takeFight(CharacterSheet s, String key, UUID encounterId, int factor) {
        BombState b = BombRules.of(s);
        b.getFight().add(BombState.FightBomb.builder().key(key).encounterId(encounterId).strained(strained(s))
                .factor(factor).build());
        resetClean(b);
        s.setBombs(b);
    }

    public void onCombatStart(CharacterSheet s, UUID encounterId) {
        if (s.getBombs() == null) return;
        s.getBombs().getFight().stream().filter(f -> f.getEncounterId() == null).forEach(f -> f.setEncounterId(encounterId));
    }

    public void onCombatEnd(CharacterSheet s, UUID encounterId, UUID actorId) {
        if (s.getBombs() == null) return;
        resolveFight(s, s.getBombs().getFight().stream()
                .filter(f -> encounterId.equals(f.getEncounterId())).toList(), actorId);
    }

    /** O que sobrou no Repouso (tomada sem luta, ou participante removido do combate) acerta as contas aqui. */
    public void onRest(CharacterSheet s, UUID actorId) {
        if (s.getBombs() != null) resolveFight(s, List.copyOf(s.getBombs().getFight()), actorId);
    }

    private void resolveFight(CharacterSheet s, List<BombState.FightBomb> due, UUID actorId) {
        if (due.isEmpty()) return;
        BombState b = s.getBombs();
        b.getFight().removeAll(due);
        int risk = 0;
        for (BombState.FightBomb f : due) {
            if ("ADRENALINA_SINTETICA".equals(f.getKey())) {
                s.setPhysicalFatigue(s.getPhysicalFatigue() + f.getFactor());
                s.setMentalFatigue(s.getMentalFatigue() + f.getFactor());
            }
            if ("ESTIMULANTE".equals(f.getKey()) && !f.isPaid()) { // condição removida à mão: o Colateral acontece
                s.setPhysicalFatigue(s.getPhysicalFatigue() + 2 * f.getFactor());
            }
            risk += risk(s, f.getKey(), actorId);
        }
        pressureTest(s, risk, BombRules.disadvantage(due.size(), false,
                due.stream().anyMatch(BombState.FightBomb::isStrained)), actorId);
    }

    // ---------- fim de Ciclo, teste e Consequências ----------

    /** Ciclos que terminam juntos: soma os Dados de Risco, um só d20, e os ganhos de fim de Ciclo. */
    public void resolveCycles(CharacterSheet s, List<BombState.Cycle> group, UUID actorId) {
        BombState b = BombRules.of(s);
        boolean disadvantage = BombRules.disadvantage(group.size(),
                group.stream().anyMatch(BombState.Cycle::isStacked), group.stream().anyMatch(BombState.Cycle::isStrained));
        int risk = 0;
        for (BombState.Cycle c : group) {
            risk += risk(s, c.getKey(), actorId);
            if ("HORMONIO".equals(c.getKey()) && c.isTrained() && !c.isAdulterated()) {
                int gain = BombRules.growthGain(b.getGrowthLimiter());
                b.setGrowthLimiter(b.getGrowthLimiter() + gain);
                adjustLimiter(s, c.getChoice(), gain);
            }
        }
        b.getCycles().removeAll(group);
        pressureTest(s, risk, disadvantage, actorId);
        group.forEach(c -> traits.sheetEvent(TraitEvent.BOMB_CYCLE_DONE, s, 0, c.getKey(), 0));
    }

    private void pressureTest(CharacterSheet s, int added, boolean disadvantage, UUID actorId) {
        int traitAdv = traits.mods(s).pressureAdvantage() ? 1 : 0;
        BombState b = BombRules.of(s);
        int before = b.getPressure();
        b.setPressure(before + added);
        resetClean(b);
        record(s, actorId, "pressure", before, b.getPressure(), "Dado de Risco +" + added);
        int d20 = roll(s, "1d20", "Pressão " + b.getPressure() + ": teste", (disadvantage ? -1 : 0) + traitAdv, actorId);
        if (d20 <= b.getPressure()) consequence(s, actorId);
        s.setBombs(b);
    }

    public void consequence(CharacterSheet s, UUID actorId) {
        BombState b = BombRules.of(s);
        String kind = BombRules.consequence(roll(s, "1d6", "Consequência da Pressão", 0, actorId));
        switch (kind) {
            case "PAVIO_CURTO" -> {
                s.setMentalFatigue(s.getMentalFatigue() + 2);
                renew(b, kind, 7);
            }
            case "INSONIA" -> renew(b, kind, 7);
            case "DISTENSAO" -> b.getPending().add(new BombState.Pending(UUID.randomUUID(), kind));
            case "CORACAO_FORCADO" -> {
                int cut = BombRules.forcedHeart(s.getSpMax());
                s.setSpMax(s.getSpMax() - cut);
                s.setCurrentSp(Math.min(s.getCurrentSp(), s.getSpMax()));
                b.getEffects().add(BombState.Effect.builder().id(UUID.randomUUID()).kind(kind).amount(cut).build());
            }
            case "DEPENDENCIA" -> b.setDependence(true);
            default -> sequel(s, b, actorId);
        }
        record(s, actorId, "consequence", null, kind, null);
        s.setBombs(b);
    }

    private void sequel(CharacterSheet s, BombState b, UUID actorId) {
        String kind = BombRules.sequel(roll(s, "1d6", "Sequela", 0, actorId));
        switch (kind) {
            case "TENDAO" -> b.getPending().add(new BombState.Pending(UUID.randomUUID(), kind));
            case "FIGADO" -> {
                addInjury(s, LIVER, null, Attribute.CON, 10);
                b.getEffects().add(BombState.Effect.builder().id(UUID.randomUUID()).kind(kind).target("CON").ok(true).build());
            }
            default -> adjustLimiter(s, "SP", -10);
        }
        record(s, actorId, "sequel", null, kind, null);
    }

    // ---------- Mestre ----------

    public void setPressure(CharacterSheet s, int value) {
        BombState b = BombRules.of(s);
        b.setPressure(Math.max(0, value));
        if (b.getPressure() == 0) {
            b.setDependence(false);
            b.setWithdrawalDays(0);
            List.copyOf(b.getEffects()).stream()
                    .filter(e -> "CORACAO_FORCADO".equals(e.getKind()) || "FIGADO".equals(e.getKind()) && e.isOk())
                    .forEach(e -> expire(s, b, e));
        }
        s.setBombs(b);
    }

    /** Encerra agora um Ciclo (com risco, d20 e ganhos) ou um efeito: cobre o tempo fora de TimeSkip. */
    public void endEntry(CharacterSheet s, UUID id, UUID actorId) {
        BombState b = BombRules.of(s);
        var cycle = b.getCycles().stream().filter(c -> c.getId().equals(id)).findFirst();
        if (cycle.isPresent()) {
            resolveCycles(s, List.of(cycle.get()), actorId);
            return;
        }
        expire(s, b, b.getEffects().stream().filter(e -> e.getId().equals(id)).findFirst()
                .orElseThrow(SheetEntryNotFoundException::new));
        s.setBombs(b);
    }

    /** Escolha do narrador: Distensão (STR/DEX/CON) ou Tendão Rompido (braço ou perna). */
    public void resolvePending(CharacterSheet s, UUID id, String choice) {
        BombState b = BombRules.of(s);
        BombState.Pending p = b.getPending().stream().filter(x -> x.getId().equals(id)).findFirst()
                .orElseThrow(SheetEntryNotFoundException::new);
        if ("DISTENSAO".equals(p.getKind())) {
            if (choice == null || !PHYSICAL.contains(choice)) {
                throw new InvalidCharacterSheetException("Escolha STR, DEX ou CON");
            }
            b.getEffects().add(BombState.Effect.builder().id(UUID.randomUUID()).kind(p.getKind()).target(choice)
                    .daysLeft(14).build());
        } else {
            BodyPart part = limb(choice);
            Attribute attribute = choice.endsWith("ARM") ? Attribute.STR : Attribute.DEX;
            addInjury(s, TENDON, part, attribute, 5);
            b.getEffects().add(BombState.Effect.builder().id(UUID.randomUUID()).kind(p.getKind())
                    .target(attribute.name()).daysLeft(56).build());
        }
        b.getPending().remove(p);
        s.setBombs(b);
    }

    private static BodyPart limb(String choice) {
        if (choice == null || !Set.of("LEFT_ARM", "RIGHT_ARM", "LEFT_LEG", "RIGHT_LEG").contains(choice)) {
            throw new InvalidCharacterSheetException("Escolha o braço ou a perna: LEFT_ARM, RIGHT_ARM, LEFT_LEG ou RIGHT_LEG");
        }
        return BodyPart.valueOf(choice);
    }

    // ---------- relógio ----------

    /** Um dia processado do TimeSkip: prazos, fim de Ciclo, queda semanal da Pressão e Abstinência. */
    public void onDay(CharacterSheet s, boolean treatedRest, UUID actorId) {
        if (s.getBombs() == null) return;
        BombState b = s.getBombs();
        boolean cleanDay = b.getCycles().isEmpty();
        for (BombState.Effect e : List.copyOf(b.getEffects())) {
            if (e.getDaysLeft() == null) continue;
            e.setDaysLeft(e.getDaysLeft() - 1);
            if (e.getDaysLeft() <= 0) expire(s, b, e);
        }
        b.getCycles().forEach(c -> c.setDaysLeft(c.getDaysLeft() - 1));
        List<BombState.Cycle> finished = b.getCycles().stream().filter(c -> c.getDaysLeft() <= 0).toList();
        if (!finished.isEmpty()) resolveCycles(s, finished, actorId);

        if (cleanDay && b.getPressure() > 0) {
            b.setCleanDays(b.getCleanDays() + 1);
            if (treatedRest) b.setTreatedDays(b.getTreatedDays() + 1);
            if (b.getCleanDays() >= 7) {
                int decay = BombRules.decay(b.getTreatedDays());
                if (b.getTreatedDays() < 7) {
                    b.getEffects().stream().filter(e -> "FIGADO".equals(e.getKind())).forEach(e -> e.setOk(false));
                }
                resetClean(b);
                int before = b.getPressure();
                setPressure(s, before - decay);
                record(s, actorId, "pressure", before, b.getPressure(), "Semana sem bomba");
            }
        }
        if (BombRules.withdrawal(b)) {
            b.setWithdrawalDays(b.getWithdrawalDays() + 1);
            if (b.getWithdrawalDays() >= 7) {
                b.setWithdrawalDays(0);
                s.setMentalFatigue(s.getMentalFatigue() + 1);
            }
        } else {
            b.setWithdrawalDays(0);
        }
        s.setBombs(b);
    }

    private void expire(CharacterSheet s, BombState b, BombState.Effect e) {
        b.getEffects().remove(e);
        switch (e.getKind()) {
            case "CORACAO_FORCADO" -> s.setSpMax(s.getSpMax() + e.getAmount());
            case "TENDAO" -> removeInjury(s, TENDON, e.getTarget());
            case "FIGADO" -> removeInjury(s, LIVER, e.getTarget());
            default -> { }
        }
    }

    // ---------- apoio ----------

    // Lesões de bomba são achadas pela região + atributo: o id só existe depois do flush e duas iguais são equivalentes.
    private static void removeInjury(CharacterSheet s, String region, String attribute) {
        s.getInjuries().stream()
                .filter(i -> region.equals(i.getRegion()) && i.getAffectedAttribute() != null
                        && i.getAffectedAttribute().name().equals(attribute))
                .findFirst().ifPresent(s.getInjuries()::remove);
    }

    private static void addInjury(CharacterSheet s, String region, BodyPart part, Attribute attribute, int reduction) {
        s.getInjuries().add(PermanentInjury.builder().sheet(s).type(InjuryType.BLUNT).severity(InjurySeverity.MODERATE)
                .region(region).bodyPart(part).affectedAttribute(attribute).limiterReduction(reduction)
                .createdAt(Instant.now()).build());
    }

    private static void adjustLimiter(CharacterSheet s, String key, int delta) {
        Map<String, Integer> m = s.getLimiterAdjustments() == null
                ? new HashMap<>() : new HashMap<>(s.getLimiterAdjustments());
        m.merge(key, delta, Integer::sum);
        s.setLimiterAdjustments(m);
    }

    private static void renew(BombState b, String kind, int days) {
        List<BombState.Effect> keep = new ArrayList<>(b.getEffects().stream().filter(e -> !kind.equals(e.getKind())).toList());
        keep.add(BombState.Effect.builder().id(UUID.randomUUID()).kind(kind).daysLeft(days).build());
        b.setEffects(keep);
    }

    private static void resetClean(BombState b) {
        b.setCleanDays(0);
        b.setTreatedDays(0);
    }

    private static boolean strained(CharacterSheet s) {
        FatigueBand band = SheetRules.fatigueBand(s.getPhysicalFatigue());
        return band == FatigueBand.EXHAUSTED || band == FatigueBand.COLLAPSE;
    }

    private String name(String key) {
        return catalog.find(key).map(ConsumableCatalog.Def::name).orElse(key);
    }

    private int risk(CharacterSheet s, String key, UUID actorId) {
        String die = catalog.find(key).map(ConsumableCatalog.Def::risk).orElseThrow(
                () -> new InvalidCharacterSheetException("Bomba sem Dado de Risco: " + key));
        return roll(s, "1" + die, name(key) + ": Dado de Risco", 0, actorId);
    }

    private int roll(CharacterSheet s, String expression, String purpose, int advantage, UUID actorId) {
        return roll(s, expression, purpose, advantage, actorId, actorId == null ? ActorRole.SYSTEM : ActorRole.MASTER);
    }

    private int roll(CharacterSheet s, String expression, String purpose, int advantage, UUID actorId, ActorRole role) {
        boolean secret = s.getCampaignMember() != null
                && ruleService.isEnabled(s.getCampaignMember().getCampaign().getId(), OptionalRule.PRIVATE_PRESSURE);
        return rolls.rollInternal(s, expression, purpose, actorId, role,
                advantage, secret ? RollChannel.GM_PRIVATE : RollChannel.PUBLIC).getTotal();
    }

    private void record(CharacterSheet s, UUID actorId, String field, Object before, Object after, String reason) {
        activityLog.record(s, actorId, actorId == null ? ActorRole.SYSTEM : ActorRole.MASTER, ActivityCategory.RESOURCE,
                "BOMB", field, before, after, null, reason);
    }
}
