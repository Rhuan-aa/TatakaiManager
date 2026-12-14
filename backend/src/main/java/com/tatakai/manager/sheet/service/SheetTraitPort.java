package com.tatakai.manager.sheet.service;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.sheet.entity.Attribute;
import com.tatakai.manager.sheet.entity.CharacterSheet;
import com.tatakai.manager.trait.plugin.Actor;
import com.tatakai.manager.trait.plugin.TraitPort;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Efeitos de traço fora de combate: só mexe na própria ficha (quem chama persiste). */
public class SheetTraitPort implements TraitPort {
    private final CharacterSheet s;

    public SheetTraitPort(CharacterSheet s) {
        this.s = s;
    }

    private static IllegalStateException combatOnly() {
        return new IllegalStateException("Efeito de traço que só existe em combate");
    }

    @Override public int roll(String expr, String label) { throw combatOnly(); }
    @Override public boolean willTest(Actor who, int nd, String label) { throw combatOnly(); }
    @Override public boolean attributeTest(Actor who, Attribute a, int nd, String label) { throw combatOnly(); }
    @Override public void hp(Actor who, int delta) { throw combatOnly(); }
    @Override public void sp(Actor who, int delta) { throw combatOnly(); }
    @Override public void kp(Actor who, int delta) { throw combatOnly(); }
    @Override public void tempHp(Actor who, int value) { throw combatOnly(); }
    @Override public void closeWound(Actor who) { throw combatOnly(); }
    @Override public void openWounds(Actor who, int n) { throw combatOnly(); }
    @Override public void addCondition(Actor who, String key, ConditionExpiry expiry, Integer turns, String note) {
        throw combatOnly();
    }
    @Override public void removeCondition(Actor who, String key) { throw combatOnly(); }
    @Override public void adrenaline(Actor who, int delta) { throw combatOnly(); }
    @Override public void paNext(Actor who, int delta) { throw combatOnly(); }
    @Override public void pa(Actor who, int delta) { throw combatOnly(); }
    @Override public void physicalFatigue(int delta) { s.setPhysicalFatigue(Math.max(0, s.getPhysicalFatigue() + delta)); }
    @Override public void mentalFatigue(int delta) { s.setMentalFatigue(Math.max(0, s.getMentalFatigue() + delta)); }
    @Override public void pendingOvercome(int ps) { s.setPendingOvercomePoints(s.getPendingOvercomePoints() + ps); }
    @Override public void adjustLimiter(String field, int delta) {
        Map<String, Integer> adj = s.getLimiterAdjustments() == null ? new HashMap<>() : new HashMap<>(s.getLimiterAdjustments());
        adj.merge(field, delta, Integer::sum);
        s.setLimiterAdjustments(adj);
    }
    @Override public void masteryPoints(UUID techniqueId, int n) { throw combatOnly(); }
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
    @Override public List<Actor> allies() { return List.of(); }
    @Override public List<Actor> enemies() { return List.of(); }
    @Override public void log(String text) { }
}
