package com.tatakai.manager.trait.plugin;

import com.tatakai.manager.combat.entity.ConditionExpiry;
import com.tatakai.manager.sheet.entity.Attribute;

import java.util.List;
import java.util.UUID;

/** Efeitos que um plugin pode pedir. Implementado por combate e ficha; o plugin nunca chama o núcleo direto. */
public interface TraitPort {
    int roll(String expr, String label);
    boolean willTest(Actor who, int nd, String label);
    boolean attributeTest(Actor who, Attribute a, int nd, String label);
    void hp(Actor who, int delta);
    void sp(Actor who, int delta);
    void kp(Actor who, int delta);
    /** Define o HP temporário (0 descarta); não acumula. */
    void tempHp(Actor who, int value);
    void closeWound(Actor who);
    void openWounds(Actor who, int n);
    void addCondition(Actor who, String key, ConditionExpiry expiry, Integer turns, String note);
    void removeCondition(Actor who, String key);
    void adrenaline(Actor who, int delta);
    void paNext(Actor who, int delta);
    void pa(Actor who, int delta);
    void physicalFatigue(int delta);
    void mentalFatigue(int delta);
    void pendingOvercome(int ps);
    void adjustLimiter(String field, int delta);
    void masteryPoints(UUID techniqueId, int n);
    void weightKg(double delta);
    void attribute(Attribute a, int delta);
    void maxResource(String hpSpKp, int delta);
    List<Actor> allies();
    List<Actor> enemies();
    void log(String text);
    /** +delta na Leitura de um Rival da ficha (só fora de combate). */
    default void rivalRead(UUID rivalId, int delta) {
        throw new IllegalStateException("Efeito de traço indisponível aqui");
    }
}
