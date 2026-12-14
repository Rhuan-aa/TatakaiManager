package com.tatakai.manager.combat.service;

import com.tatakai.manager.combat.entity.CombatEventType;
import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.combat.entity.Encounter;
import com.tatakai.manager.combat.entity.EncounterParticipant;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.TraitPort;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Efeitos de traço dentro de um encontro. `self` é quem tem o traço. */
class CombatTraitPort implements TraitPort {
    private final VitalService vital;
    private final Encounter e;
    private final EncounterParticipant p;
    private final CharacterSheet s;
    private final VitalService.Ctx ctx;

    CombatTraitPort(VitalService vital, Encounter e, EncounterParticipant p, CharacterSheet s, VitalService.Ctx ctx) {
        this.vital = vital;
        this.e = e;
        this.p = p;
        this.s = s;
        this.ctx = ctx;
    }

    @Override public int roll(String expr, String label) {
        return vital.rollFor(s, expr, label, ctx);
    }
    @Override public boolean willTest(Actor who, int nd, String label) {
        return vital.willTest(e, who.participant(), who.sheet(), nd, label, ctx);
    }
    @Override public boolean attributeTest(Actor who, Attribute a, int nd, String label) {
        return vital.attributeTest(e, who.participant(), who.sheet(), a, nd, label,
                vital.conditionAdvantage(who.participant(), who.sheet(), a), ctx);
    }
    @Override public void hp(Actor who, int delta) { vital.applyHp(e, who.participant(), who.sheet(), delta, ctx); }
    @Override public void sp(Actor who, int delta) { vital.applySp(e, who.participant(), who.sheet(), delta, ctx); }
    @Override public void kp(Actor who, int delta) { vital.applyKp(e, who.participant(), who.sheet(), delta, ctx); }
    @Override public void closeWound(Actor who) {
        CharacterSheet w = who.sheet();
        if (w.getOpenWounds() <= 0) return;
        w.setOpenWounds(w.getOpenWounds() - 1);
        log(who.participant().getName() + ": 1 Ferida fecha");
    }
    @Override public void openWounds(Actor who, int n) { vital.openWounds(e, who.participant(), who.sheet(), n, ctx); }
    @Override public void addCondition(Actor who, String key, ConditionExpiry expiry, Integer turns, String note) {
        vital.addCondition(e, who.participant(), key, expiry, turns, note);
    }
    @Override public void removeCondition(Actor who, String key) { vital.removeCondition(e, who.participant(), key); }
    @Override public void tempHp(Actor who, int value) {
        who.participant().setTempHp(Math.max(0, value));
    }
    @Override public void adrenaline(Actor who, int delta) {
        vital.setAdrenaline(who.participant(), who.participant().getAdrenaline() + delta);
    }
    @Override public void paNext(Actor who, int delta) {
        EncounterParticipant x = who.participant();
        if (delta > 0) x.setPaBonusNext(x.getPaBonusNext() + delta);
        else x.setPaLossNext(x.getPaLossNext() - delta);
    }
    @Override public void pa(Actor who, int delta) {
        who.participant().setPaCurrent(Math.max(0, who.participant().getPaCurrent() + delta));
    }
    @Override public void physicalFatigue(int delta) { s.setPhysicalFatigue(Math.max(0, s.getPhysicalFatigue() + delta)); }
    @Override public void mentalFatigue(int delta) { s.setMentalFatigue(Math.max(0, s.getMentalFatigue() + delta)); }
    @Override public void pendingOvercome(int ps) {
        s.setPendingOvercomePoints(s.getPendingOvercomePoints() + ps);
        log(p.getName() + ": +" + ps + " PS pendente (traço)");
    }
    @Override public void adjustLimiter(String field, int delta) {
        Map<String, Integer> adj = s.getLimiterAdjustments() == null ? new HashMap<>() : new HashMap<>(s.getLimiterAdjustments());
        adj.merge(field, delta, Integer::sum);
        s.setLimiterAdjustments(adj);
    }
    @Override public void masteryPoints(UUID techniqueId, int n) {
        // ponytail: o encontro não acessa as técnicas da ficha; o Mestre lança a maestria
        vital.logGm(e, p.getId(), p.getName() + ": lançar +" + n + " ponto(s) de maestria (traço)");
    }
    @Override public void weightKg(double delta) { s.setWeightKg(Math.max(0, s.getWeightKg() + delta)); }
    @Override public void attribute(Attribute a, int delta) { s.setAttribute(a, s.getAttribute(a) + delta); }
    @Override public void maxResource(String key, int delta) {
        switch (key) {
            case "HP" -> s.setHpMax(s.getHpMax() + delta);
            case "SP" -> s.setSpMax(s.getSpMax() + delta);
            case "KP" -> s.setKpMax(s.getKpMax() + delta);
            default -> throw new IllegalArgumentException("Recurso desconhecido: " + key);
        }
    }
    @Override public List<Actor> allies() { return vital.others(e, p, true); }
    @Override public List<Actor> enemies() { return vital.others(e, p, false); }
    @Override public void log(String text) { vital.logAction(e, p.getId(), text); }
}
