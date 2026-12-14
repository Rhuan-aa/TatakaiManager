package com.tatakai.manager.trait.plugin;

public final class EventCtx {
    private final Actor self;
    private final Actor other;
    private final int round;
    private final String detail;
    private final TraitPort port;
    private int amount;
    private TraitState combat = TraitState.detached();
    private TraitState sheet = TraitState.detached();

    public EventCtx(Actor self, Actor other, int round, String detail, int amount, TraitPort port) {
        this.self = self;
        this.other = other;
        this.round = round;
        this.detail = detail;
        this.amount = amount;
        this.port = port;
    }
    /** Chamado pelo registry antes de cada plugin. */
    public void scope(TraitState combat, TraitState sheet) {
        this.combat = combat;
        this.sheet = sheet;
    }
    public Actor self() { return self; }
    public Actor other() { return other; }
    public int round() { return round; }
    public String detail() { return detail; }
    public int amount() { return amount; }
    public void amount(int v) { amount = v; }
    public TraitState combat() { return combat; }
    public TraitState sheet() { return sheet; }
    public TraitPort port() { return port; }
}
