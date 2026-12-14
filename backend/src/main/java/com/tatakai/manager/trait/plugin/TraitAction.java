package com.tatakai.manager.trait.plugin;

import java.util.List;

/** Botão (BUTTON) ou opção de ataque (ATTACK_OPTION). maxUses 0 = sem limite. */
public record TraitAction(String id, String label, Kind kind, int pa, int sp, int maxUses, Per per, Target target,
                          List<Option> options, int maxQuantity, boolean masterOnly, boolean combat, boolean available,
                          String reason, int usesLeft) {
    public enum Kind { BUTTON, ATTACK_OPTION }
    public enum Per { TURN, ROUND, COMBAT, REST, ONCE }
    public enum Target { NONE, ALLY, ENEMY, ANY }
    public record Option(String id, String label) {}

    public static TraitAction button(String id, String label) {
        return new TraitAction(id, label, Kind.BUTTON, 0, 0, 0, null, Target.NONE, List.of(), 0, false, true, true,
                null, 0);
    }
    public static TraitAction attackOption(String id, String label) {
        return button(id, label).withKind(Kind.ATTACK_OPTION);
    }
    public TraitAction withId(String newId) {
        return new TraitAction(newId, label, kind, pa, sp, maxUses, per, target, options, maxQuantity, masterOnly,
                combat, available, reason, usesLeft);
    }
    private TraitAction withKind(Kind k) {
        return new TraitAction(id, label, k, pa, sp, maxUses, per, target, options, maxQuantity, masterOnly, combat,
                available, reason, usesLeft);
    }
    public TraitAction cost(int pa, int sp) {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, target, options, maxQuantity, masterOnly,
                combat, available, reason, usesLeft);
    }
    public TraitAction uses(int max, Per per) {
        return new TraitAction(id, label, kind, pa, sp, max, per, target, options, maxQuantity, masterOnly, combat,
                available, reason, usesLeft);
    }
    public TraitAction target(Target t) {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, t, options, maxQuantity, masterOnly, combat,
                available, reason, usesLeft);
    }
    public TraitAction options(List<Option> o, int maxQuantity) {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, target, o, maxQuantity, masterOnly, combat,
                available, reason, usesLeft);
    }
    /** Só o Mestre. */
    public TraitAction forMaster() {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, target, options, maxQuantity, true, combat,
                available, reason, usesLeft);
    }
    /** Usada fora de combate (endpoint da ficha). */
    public TraitAction outOfCombat() {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, target, options, maxQuantity, masterOnly, false,
                available, reason, usesLeft);
    }
    public TraitAction unavailable(String why) {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, target, options, maxQuantity, masterOnly,
                combat, false, why, usesLeft);
    }
    public TraitAction withUsesLeft(int left) {
        return new TraitAction(id, label, kind, pa, sp, maxUses, per, target, options, maxQuantity, masterOnly,
                combat, available, reason, left);
    }
}
