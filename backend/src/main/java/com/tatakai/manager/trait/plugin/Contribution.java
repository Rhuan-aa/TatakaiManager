package com.tatakai.manager.trait.plugin;

import com.tatakai.manager.roll.service.rules.RollRules;
import com.tatakai.manager.roll.entity.RollPart;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Soma do que os traços respondem a uma Query. Só o núcleo aplica. Categorias de parcela por Kind: "HIT" (rolagem de
 * quem é self: Iniciativa, acerto, reação, Vontade, teste, resistência, escape), "DAMAGE" (ATTACK_DAMAGE),
 * "OTHER" (ESCAPE: rolagem de quem agarra) e "ADRENALINE" (ADRENALINE_GAIN). Flags: "TRAINED" (INITIATIVE).
 */
public final class Contribution {
    private final List<RollPart> parts = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private final Set<String> flags = new HashSet<>();
    private String source = "Traço";
    private int advantage;
    private int diceFactor = 1;
    private double damageFactor = 1;
    private int reduction;
    private int spDelta;
    private Integer paOverride;
    private boolean cancelled;

    private final List<RollRules.Dice> dice = new ArrayList<>();

    /** Dados somados ao dano (ATTACK_DAMAGE). */
    public void die(int count, int sides) {
        dice.add(new RollRules.Dice(count, sides));
    }

    public List<RollRules.Dice> dice() {
        return dice;
    }

    /** Chamado pelo registry antes de cada plugin. */
    public void source(String traitName) {
        source = "Traço: " + traitName;
    }
    public void part(String category, int value) {
        if (value != 0) parts.add(new RollPart(category, source, value, List.of(), false));
    }
    public void advantage(int delta) {
        advantage += delta;
    }
    public void diceFactor(int f) {
        diceFactor = Math.max(diceFactor, f);
    }
    public void damageFactor(double f) {
        damageFactor *= f;
    }
    public void reduction(int rd, String label) {
        reduction += rd;
        notes.add(source + ": " + label);
    }
    public void spDelta(int d) {
        spDelta += d;
    }
    public void paOverride(int pa) {
        paOverride = paOverride == null ? pa : Math.min(paOverride, pa);
    }
    public void flag(String f) {
        flags.add(f);
    }
    public void cancel(String why) {
        cancelled = true;
        notes.add(source + ": " + why);
    }
    public void note(String text) {
        notes.add(source + ": " + text);
    }

    /** Junta o que um plugin produziu (só quando ele terminou sem erro). */
    public void merge(Contribution o) {
        parts.addAll(o.parts);
        dice.addAll(o.dice);
        notes.addAll(o.notes);
        flags.addAll(o.flags);
        advantage += o.advantage;
        diceFactor(o.diceFactor);
        damageFactor *= o.damageFactor;
        reduction += o.reduction;
        spDelta += o.spDelta;
        if (o.paOverride != null) paOverride(o.paOverride);
        cancelled |= o.cancelled;
    }

    public List<RollPart> parts(String category) {
        return parts.stream().filter(p -> p.part().equals(category)).toList();
    }
    public int advantage() { return advantage; }
    public int diceFactor() { return diceFactor; }
    public double damageFactor() { return damageFactor; }
    public int reduction() { return reduction; }
    public int spDelta() { return spDelta; }
    public Integer paOverride() { return paOverride; }
    public Set<String> flags() { return flags; }
    public boolean cancelled() { return cancelled; }
    public List<String> notes() { return notes; }
}
