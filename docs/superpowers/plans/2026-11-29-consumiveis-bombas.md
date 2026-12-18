# Consumíveis e Bombas — plano de implementação

> **Para quem executa:** sessão principal, inline (superpowers:executing-plans). Passos com checkbox (`- [ ]`).

**Objetivo:** alinhar consumíveis ao capítulo e implementar Bombas (Pressão, Ciclos, Bombas de Luta, Consequências).

**Arquitetura:** estado na ficha em uma coluna jsonb `character_sheets.bombs` (`BombState`); regras puras em
`BombRules`/`DoseRules`/`TrainingRules`; mutações com rolagem em `BombService`, chamado pela ficha
(`CharacterSheetService`), pelo treino (`TrainingService.processDay/rest`) e pelo combate (`CombatService`/`VitalService`).

**Stack:** Java 21, Spring Boot 3.3, JPA + jsonb (Hibernate 6), JUnit 5 + Mockito; React 19.

**Spec:** `docs/superpowers/specs/2026-11-29-consumiveis-bombas-design.md` (leia junto; §N abaixo = seção do spec).

## Restrições globais

- Teste: `cd backend && JAVA_HOME=$HOME/.jdks/jbr-21.0.11 ./mvnw -q test -Dtest=<Classe>`; fim de fase: `./mvnw -q test`
  (todos verdes). Front: `cd frontend && npm run lint && npm run build`.
- Mensagens/comentários em pt-BR; erro de regra = `InvalidCharacterSheetException` (ficha) ou `InvalidCombatException`
  (combate) → 400.
- Chaves de catálogo mantidas: `CICLO_LEVE`, `CICLO_PESADO`, `BOMBA_VETERINARIO`, `ESTIMULANTE` (sem UPDATE de dados).
- Teto Semanal de Plenos = **4** por alvo; Hormônio +3 por Ciclo, **+9** na vida; queda **2** (ou **4** com 7 Repousos
  TREATED); Ciclo = **7** dias processados; Pavio/Insônia **7**, Distensão **14**, Tendão **56** dias.
- Commits só se o usuário pedir; Conventional Commits em pt-BR, **sem** `Co-Authored-By`.
- Construtores de `CombatService`, `TrainingService`, `CharacterSheetService` ganham `BombService`: atualizar os
  `new ...(...)`/`@InjectMocks` dos testes existentes no mesmo passo.

## Foco de revisão

1. `bombs` nulo em fichas antigas → tudo trata como vazio (`BombRules.of(sheet)`), nunca NPE. Teste em Task 4.
2. Dose aplicada em **aliado** vai para a ficha do alvo, não do usuário. Teste em Task 7.
3. Pressão nunca negativa; SP máx nunca < 1 (Coração Forçado com SP máx ≤ 10). Testes em Task 5.
4. `END_BOMB_ENTRY` com id inexistente → 404 (`SheetEntryNotFoundException`), não 500. Teste em Task 6.
5. Ficha de NPC (`campaignMember` nulo) em `onCombatEnd`: rola no canal PUBLIC sem buscar regra da campanha. Teste em Task 8.

---

## Fase 1 — Correções e Doses (compila e passa sozinha)

### Task 1: os dois bugs relatados (teste falha primeiro)

**Arquivos:** Modificar `combat/service/VitalService.java` (`onCombatEnd`), `combat/service/CombatService.java`
(`useItem`), `resources/catalog/consumables.json` (`ANALGESICO.effect = "DOSE"`).
Teste: `combat/VitalServiceTest.java`, `combat/CombatServiceTest.java`.

- [ ] **Passo 1: testes que falham**

```java
@Test @DisplayName("§55: Colateral do Estimulante também quando o combate acaba antes das 3 rodadas")
void stimulantCrashOnCombatEnd() {
    // participante com condição ESTIMULADO (COUNTER, 3) e ficha com physicalFatigue 0
    vital.onCombatEnd(e, p, s, ctx);
    assertThat(s.getPhysicalFatigue()).isEqualTo(2);
}

@Test @DisplayName("§55: Analgésico em combate esconde 2 de Desgaste Físico (antes: gastava o item sem efeito)")
void analgesicInCombat() {
    sheetA.setPhysicalFatigue(3);
    // item ANALGESICO em mãos; USE_ITEM em si
    assertThat(sheetA.getPhysicalFatigue()).isEqualTo(1);
    assertThat(DoseRules.count(sheetA.getDoses(), "ANALGESICO")).isEqualTo(1);
}
```
- [ ] **Passo 2:** rodar `-Dtest=VitalServiceTest,CombatServiceTest` → os 2 falham (fadiga 0 e 3).
- [ ] **Passo 3:** em `onCombatEnd`, antes de apagar, chamar `stimulantCrash(e, p, s, c)` para `ESTIMULADO` vivo. Em
  `useItem`, caso `"DOSE"` → `DoseRules.apply(ts, c.key())` (Task 2 cria; nesta task, implementar `apply` só com o ramo
  Analgésico e completar na Task 2).
- [ ] **Passo 4:** rodar → passam. **Passo 5:** commit `fix(combat): colateral do estimulante no fim do combate e analgésico em combate`.

### Task 2: `DoseRules.apply` compartilhado + regra de item de Treino

**Arquivos:** `sheet/service/rules/DoseRules.java`, `sheet/service/CharacterSheetService.java` (`useConsumable`).
Teste: `sheet/DoseRulesTest.java`, `sheet/CharacterSheetServiceTest.java`.

**Interfaces (produz):**
- `public static String DoseRules.apply(CharacterSheet s, String key)` — muta fadiga/`doses`, devolve o texto do
  resultado (o mesmo de hoje, + " (dose repetida: Colateral dobrado)"). Lança `InvalidCharacterSheetException` em:
  Pomada sem Desgaste; **item de Treino (`POMADA`, `TERMOGENICO`) já tomado no dia** ("…não funciona duas vezes no
  mesmo dia"). Pomada com lesão ativa (`SheetRules.injuryActive`) acrescenta aviso ao texto.
- Constantes novas: `PRE_TREINO`, `ANFETAMINA`, `ADRENALINA_SINTETICA`, `ESTIMULANTE`; `Set<String> TRAINING = {POMADA, TERMOGENICO}`.
- `public static int initiativeBonus(List<DoseEntry>)` = Energético não gasto 1 + Anfetamina não gasta 2;
  `public static int startAdrenaline(List<DoseEntry>)` = idem; `spendEnergy` passa a gastar ambos. `energized` sai.
- `RestEffect(int masked, int collateral, int mentalRecovery, int restDegrees, int mentalCollateral)`:
  `restDegrees = collateral(count PRE_TREINO) + collateral(count ANFETAMINA)`, `mentalCollateral = collateral(count PRE_TREINO)`.

- [ ] **Passo 1: testes** `pomadaTwiceSameDayFails` (2ª Pomada → exceção, `count == 1`), `termogenicoTwiceFails`,
  `amphetamineInitiativeAndAdrenaline` (`take(ANFETAMINA)` → `initiativeBonus == 2`, `startAdrenaline == 2`; com
  Energético também → 3), `preWorkoutRestEffect` (2 doses → `restDegrees == 3`, `mentalCollateral == 3`).
  Em `CharacterSheetServiceTest`: `secondPomadaSameDayIsRejectedAndNotSpent` (quantidade continua 1).
- [ ] **Passo 2:** rodar → falham. **Passo 3:** implementar; `useConsumable` chama `apply` para `DOSES`, mantém Cutman;
  `CombatService.rollInitiative/start` trocam `energized` por `initiativeBonus/startAdrenaline` (log "Dose (+N Adrenalina)").
- [ ] **Passo 4:** `-Dtest=DoseRulesTest,CharacterSheetServiceTest,CombatServiceTest` verde. **Passo 5:** commit.

### Task 3: catálogo e consumíveis de combate não-bomba

**Arquivos:** `resources/catalog/consumables.json`, `resources/catalog/conditions.json` (`ESTIMULADO.exit`),
`catalog/service/ConsumableCatalog.java` (`Def` + `String risk` no fim), `combat/service/CombatService.java`
(`useCost`, `useItem`). Teste: `combat/CombatServiceTest.java`, `catalog/ConsumableCatalogTest.java` (novo).

Catálogo exatamente como a tabela §4.3 do spec (6 Ciclos `use NONE effect CYCLE` com `risk`; `ANFETAMINA`,
`ESTIMULANTE`, `ADRENALINA_SINTETICA` `use SELF`, `dose true`, `risk` d4/d6/d8, efeitos `AMPHETAMINE`/`STIMULANT`/
`SYNTH_ADRENALINE`; `PRE_TREINO` grupo STIMULANT `SELF`/`STIMULANT`/dose; `CREATINA` `NONE`; `ANALGESICO` e
`ENERGETICO` `SELF`/`DOSE`; `KIT_CUTMAN` `SELF`/`CUTMAN`; `TALA` `MAJOR`). Textos e preços do capítulo
("4 (Ilegal: dobra)" etc.).

- [ ] **Passo 1: testes**
  - `ConsumableCatalogTest.bombsMatchChapter`: os 9 keys de bomba existem; `risk` de `CICLO_PESADO == "d8"`,
    `HORMONIO == "d10"`, `ANFETAMINA == "d4"`; `PRE_TREINO` existe com `dose`.
  - `CombatServiceTest.chalkBagOnlyLogs`: `SAQUINHO_PO` não cria `GIZ_MAGNESIO`, gasta o item.
  - `splintMajorCostsThreeOnSelf`: Tala em si → `paCurrent` 10 → 7.
  - `doseOnAllyGoesToTargetSheet`: Energético em aliado → `count(sheetB.doses, ENERGETICO) == 1`, `sheetA` vazio.
  - `cutmanOptionsInCombat`: com `variation` `HALF_BLIND` remove `MEIO_CEGO` do alvo; `DISORIENTED` remove
    `DESORIENTADO`; `WOUNDS` zera `openWounds`; `HP` soma o 2d6 mockado; texto contém "intervalo entre rounds".
  - `preWorkoutStimulatesWithoutCrash`: Pré-Treino aplica `ESTIMULADO` e `DoseRules.count(PRE_TREINO) == 1`.
- [ ] **Passo 2:** rodar → falham. **Passo 3:** implementar.
  - `useCost`: `MAJOR` → 3 PA (em si ou aliado, mesmo time), demais como hoje.
  - `useItem`: ramos `"DOSE"` (`DoseRules.apply(ts, key)`), `"CUTMAN"` (opção = `req.variation()`; passar a opção
    como parâmetro novo `String option` de `useItem`; obrigatória → 400 "Escolha o efeito do Kit"), `"CHALK_BAG"`
    (só texto "Lançamento Rápido não existe no app: vantagem manual"), `"STIMULANT"` registra `DoseRules.take(ts.doses, key, 0)`.
    O ramo `"CREATINE"` sai. Bombas de Luta: só o efeito imediato nesta task (Anfetamina Adrenalina +2 e
    `initiative += 2`; Adrenalina Sintética `setAdrenaline(max(5, atual))`; Estimulante = STIMULANT) — risco na Task 8.
  - Ajustar o teste antigo `toolsAndConsumablesSplintCreatineAndMaintenanceKit`: tirar o bloco da Creatina (volta na Task 8).
- [ ] **Passo 4:** `-Dtest=ConsumableCatalogTest,CombatServiceTest` verde; `./mvnw -q test` verde. **Passo 5:** commit
  `feat(consumables): catálogo do capítulo e uso em combate com alvo`.

## Fase 2 — Estado e regras puras

### Task 4: `BombState` + coluna + DTOs

**Arquivos:** Criar `sheet/entity/BombState.java`. Modificar `sheet/entity/CharacterSheet.java`,
`sheet/dto/response/SheetFatigue.java`, `sheet/service/CharacterSheetService.java` (`toResponse`),
`combat/dto/response/EncounterResponse.java` (`Resources.pressure`) e onde `Resources` é montado em `CombatService`,
`resources/db/upgrade.sql`, `resources/schema.sql`. Teste: `sheet/service/rules/BombRulesTest.java` (novo; criar
`BombRules` só com `of`).

**Interfaces (produz):** classe mutável Lombok (`@Data @NoArgsConstructor @AllArgsConstructor @Builder`, listas com
`@Builder.Default new ArrayList<>()`), campos exatamente como §4.1 do spec, mais `FightBomb.factor` (int, Colateral da
dose) e `FightBomb.paid` (boolean, crash já pago). Entidade:
`@JdbcTypeCode(SqlTypes.JSON) @Column(name = "bombs", columnDefinition = "jsonb") private BombState bombs;`
`public static BombState BombRules.of(CharacterSheet s)` devolve `s.getBombs()` ou um novo vazio já setado na ficha.
Regra de uso: **toda mutação termina com `s.setBombs(state)`**.
`SheetFatigue` ganha `BombState bombs` (último componente). upgrade.sql: após a linha de `doses`:
`ALTER TABLE public.character_sheets ADD COLUMN IF NOT EXISTS bombs jsonb;` e `... ALTER COLUMN bombs DROP NOT NULL;`
(+ coluna no `CREATE TABLE` do mesmo arquivo e no `schema.sql`).

- [ ] **Passo 1:** `BombRulesTest.ofNullCreatesEmpty` (ficha com `bombs == null` → `pressure 0`, listas vazias,
  `sheet.getBombs() != null`). **Passo 2:** falha. **Passo 3:** implementar. **Passo 4:** `./mvnw -q test` verde
  (consertar construtores de `SheetFatigue`/`Resources` nos testes). **Passo 5:** commit.

### Task 5: `BombRules` (puro) + limite de Plenos

**Arquivos:** `sheet/service/rules/BombRules.java`, `progression/service/rules/TrainingRules.java`.
Testes: `sheet/BombRulesTest.java`, `progression/TrainingRulesTest.java`.

**Interfaces (produz):**
```java
static boolean disadvantage(int bombs, boolean stacked, boolean strained) // bombs >= 2 || stacked || strained
static int decay(int treatedDays)                                         // treatedDays >= 7 ? 4 : 2
static RestQuality restQuality(RestQuality q, int degreesWorse, boolean insomnia) // ordinal−n, depois min(SIMPLE) se insônia, mín PRECARIOUS
static int growthGain(int accumulated)                                    // max(0, min(3, 9 − accumulated))
static String consequence(int d6)  // 1 PAVIO_CURTO 2 INSONIA 3 DISTENSAO 4 CORACAO_FORCADO 5 DEPENDENCIA 6 SEQUELA
static String sequel(int d6)       // 1-2 TENDAO 3-4 FIGADO 5-6 CORACAO_ESPESSO
static Set<String> cycleTargets(Cycle c) // CICLO_LEVE→{choice}; CICLO_PESADO,BOMBA_VETERINARIO→{STR,CON,HP};
                                         // SANGUE_TURBINADO→{SP}; QUEIMADOR→{DEX}; HORMONIO→{}
static boolean creatineActive(BombState b), turboBreath(BombState b)      // efeito CREATINA / Ciclo SANGUE_TURBINADO ativo
static boolean withdrawal(BombState b)   // dependence && pressure > 0 && cycles vazio
static boolean trainingBlocked(BombState b, String target) // efeito DISTENSAO com target
static int forcedHeart(int spMax)        // redução real: min(10, spMax − 1)
```
`TrainingRules.fullLimit(TrainingVenue v, boolean portableKit, FatigueBand band, int bonus)` =
`max(1, min(4, weeklyFullLimit(v) + (FIELD && kit ? 1 : 0) + bonus) − (DRAINED ? 1 : 0))`; `train(...)` ganha
sobrecarga com `int bonus` usando `fullLimit` (a antiga chama com 0; comportamento atual inalterado).

- [ ] **Passo 1: testes** com os valores acima, incluindo: `restQuality(TREATED, 3, false) == PRECARIOUS`,
  `restQuality(TREATED, 0, true) == SIMPLE`, `growthGain(8) == 1`, `growthGain(9) == 0`,
  `fullLimit(HIGH_PERFORMANCE, false, NORMAL, 1) == 4`, `fullLimit(COMMON_GYM, false, NORMAL, 1) == 4`,
  `fullLimit(FIELD, false, NORMAL, -1) == 1`, `forcedHeart(8) == 7`, `forcedHeart(40) == 10`.
- [ ] **Passos 2–4:** falha → implementar → `-Dtest=BombRulesTest,TrainingRulesTest` verde. **Passo 5:** commit.

## Fase 3 — Ciclos, Consequências e ajustes do Mestre

### Task 6: `BombService` (Ciclo, resolução, Consequências, GM) + canal privado

**Arquivos:** Criar `sheet/service/BombService.java`. Modificar `campaign/entity/OptionalRule.java`
(`PRIVATE_PRESSURE`), `roll/service/RollService.java` (sobrecarga), `sheet/entity/GmAction.java`
(`SET_PRESSURE, END_BOMB_ENTRY, RESOLVE_BOMB_PENDING`), `sheet/service/CharacterSheetService.java`
(`useConsumable` + `applyAction`), `approval/service/ApprovalService.java` (`sheetItems`).
Testes: `sheet/BombServiceTest.java` (novo), `sheet/CharacterSheetServiceTest.java`, `approval/ApprovalServiceTest.java`.

**Interfaces (produz):**
- `Roll RollService.rollInternal(CharacterSheet, String expr, String purpose, UUID actorId, ActorRole role, int advantage, RollChannel channel)`
  (a de 6 argumentos delega com `PUBLIC`).
- `BombService(RollService rolls, SheetActivityLogService activityLog, CampaignRuleService rules)`; catálogo via `new ConsumableCatalog()`.
  - `String startCycle(CharacterSheet s, String key, String option, UUID actorId, ActorRole role)` — regras §5.1.
  - `String openCreatine(CharacterSheet s)` — efeito `CREATINA` 7 dias; `weightKg += 0.2` se não havia ativo; 2º no
    "dia" (efeito com `daysLeft == 7`) → 400 (item de Treino).
  - `void resolveCycles(CharacterSheet s, List<Cycle> group, UUID actorId)` — risco, d20, Consequência e ganhos (§5.4).
  - `void consequence(CharacterSheet s, UUID actorId)` — rola 1d6 e aplica (§6, C1–C6; Sequela rola outro 1d6).
  - `void setPressure(CharacterSheet s, int value)` — mín 0; chegar a 0 → `onPressureZero` (devolve SP de
    `CORACAO_FORCADO`, `dependence = false`, remove lesão `FIGADO` se `ok`).
  - `void endEntry(CharacterSheet s, UUID id, UUID actorId)` — Ciclo → `resolveCycles(List.of(c))`; efeito → expira.
    Id desconhecido → `SheetEntryNotFoundException`.
  - `void resolvePending(CharacterSheet s, UUID id, String choice)` — DISTENSAO: choice ∈ STR/DEX/CON → efeito 14 dias;
    TENDAO: choice ∈ LEFT/RIGHT_ARM|LEG → `PermanentInjury` (BLUNT, MODERATE, `limiterReduction 5`, `affectedAttribute`
    STR braço / DEX perna, `region "Tendão Rompido (bomba)"`) + efeito 56 dias com `injuryId`. Outro valor → 400.
  - Canal: `campaignId == null || !rules.isEnabled(campaignId, PRIVATE_PRESSURE) ? PUBLIC : GM_PRIVATE`.
- `useConsumable`: `effect == "CYCLE"` → `startCycle`; `CREATINA` → `openCreatine`; `ANFETAMINA` → `DoseRules.apply`
  + `takeFight(s, key, null)` (Task 8; nesta task só a Dose). `SHEET_USE` passa a incluir essas chaves.
- `applyAction`: os 3 GmActions acima (`value`, `targetId`, `field`); log `GM_ADJUSTMENT`.
- Aprovações: para cada `Pending`, `sheetItem("BOMB_CHOICE", pending.id, "Bomba: escolha do narrador (" + kind + ")", ...)`.

- [ ] **Passo 1: testes** (`RollService` mockado com `when(rolls.rollInternal(any(), eq("1d8"), ...))`):
  `startCycleRequiresOption` (CICLO_LEVE sem option → 400), `sameCycleTwiceFails`, `growthAtCapFails`,
  `veterinaryAdulteratedOnOneOrTwo`, `stackedMarksBoth`, `strainedWhenExhausted`,
  `cycleEndAddsRiskAndTestsD20` (Pressão 2, d8=5 → 7; d20=7 → consequência rolada; d20=8 → não),
  `d20WithDisadvantageWhenTwoCycles` (verifica `advantage == -1`), `growthAppliesLimiterOnlyIfTrained`,
  `consequence4ReducesSpMaxAndRestoresAtZero`, `consequence3CreatesPending`, `sequelThickHeartPermanent`
  (`limiterAdjustments["SP"] == -10`), `liverRemovedOnlyIfOk`, `resolveTendonCreatesInjury`, `endEntryUnknown404`,
  `setPressureNeverNegative`, `privateRuleUsesGmPrivateChannel`. `ApprovalServiceTest.bombPendingShowsUp`.
- [ ] **Passos 2–4:** falha → implementar → `-Dtest=BombServiceTest,CharacterSheetServiceTest,ApprovalServiceTest` e
  `./mvnw -q test` verdes. **Passo 5:** commit `feat(bombs): Pressão, Ciclos e Consequências`.

### Task 7: relógio no treino e no Repouso

**Arquivos:** `progression/service/TrainingService.java` (`processDay`, `train`, `rest`), `sheet/service/BombService.java`
(`onDay`). Teste: `progression/TrainingServiceTest.java`, `sheet/BombServiceTest.java`.

**Interfaces:** `void BombService.onDay(CharacterSheet s, boolean treatedRest, UUID actorId)`; `rest(...)` passa a
devolver a `RestQuality` efetiva.

- `train`: `trainingBlocked` → entrada `LOST` "Distensão" (sem fadiga). Bônus = `+1` se há Ciclo ativo, não adulterado,
  com alvo em `cycleTargets` e alvo fora de `extraUsed`, e `fullsThisWeek >= fullLimit(...,0)`; `−1` em STR/CON com
  `withdrawal`. Se saiu Pleno usando o +1 → adiciona alvo a `extraUsed`. Qualquer TREINO com Ciclo ativo → `trained = true`.
- `rest`: qualidade = Kit de Socorros → `BombRules.restQuality(q, dose.restDegrees(), insônia ativa)`; soma
  `dose.mentalCollateral()` ao Desgaste Mental; chama `bombService.onRest(s, null)` (Task 8; aqui stub vazio).
- `processDay`: após treinos/repouso, `bombService.onDay(sheet, efetiva == TREATED, null)` (implícito SIMPLE conta).
- `onDay` (§5.4): decrementa efeitos com prazo (expira → `expire`), Ciclos `daysLeft--`, grupo dos que zeraram →
  `resolveCycles`; relógio de queda (`cleanDays`/`treatedDays`, só sem Ciclo ativo; 7 → `setPressure(p − decay)`;
  semana de queda não tratada com efeito `FIGADO` → `ok = false`); Abstinência (`withdrawalDays` 7 → +1 Mental).

- [ ] **Passo 1: testes** `extraPlenoOncePerCycle` (sala comum, 4 treinos de STR na semana com Ciclo Pesado → 4 Plenos,
  5º não; segundo Ciclo na semana seguinte de novo +1), `distensionBlocksTarget`, `preWorkoutMakesRestWorse`
  (TREATED → SIMPLE, +1 Mental), `insomniaCapsRest`, `onDayCalledWithTreated`;
  em `BombServiceTest`: `cycleEndsAfterSevenDays`, `decayTwoAfterCleanWeek`, `decayFourWhenAllTreated`,
  `noDecayWhileCycleActive`, `withdrawalAddsMentalWeekly`, `tendonExpiresRemovesInjury`.
- [ ] **Passos 2–4:** falha → implementar → `-Dtest=TrainingServiceTest,BombServiceTest` e `./mvnw -q test` verdes.
  **Passo 5:** commit.

## Fase 4 — Bombas de Luta e combate

### Task 8: risco no fim do combate, crash, Creatina, Respirar

**Arquivos:** `sheet/service/BombService.java` (`takeFight`, `onCombatStart`, `onCombatEnd`, `onRest`),
`combat/service/CombatService.java` (`useItem`, `start`, `end`, `BREATHE`, montagem de `Resources`),
`combat/service/VitalService.java` (`stimulantCrash`, `applySp`). Testes: `combat/CombatServiceTest.java`,
`combat/VitalServiceTest.java`, `sheet/BombServiceTest.java`.

**Interfaces:**
- `void takeFight(CharacterSheet s, String key, UUID encounterId, int factor)` — adiciona `FightBomb` (`strained` pela
  faixa de Desgaste Físico), zera `cleanDays`.
- `void onCombatStart(CharacterSheet s, UUID encounterId)` — `FightBomb` com `encounterId == null` passam a este encontro.
- `void onCombatEnd(CharacterSheet s, UUID encounterId, UUID actorId)` — para as do encontro: Adrenalina Sintética
  `+factor` Físico e Mental; risco somado, um d20 (desvantagem `disadvantage(n, false, anyStrained)`), Consequência;
  remove as entradas.
- `void onRest(CharacterSheet s, UUID actorId)` — resolve as com `encounterId == null` do mesmo jeito.
- `VitalService.stimulantCrash`: só `+2 × factor` Físico das `FightBomb` `ESTIMULANTE` não pagas do encontro (marca
  `paid`); sem +1 Mental, sem corte de SP; nada se não houver (Pré-Treino).
- `applySp`: se `delta < 0`, `before*4 >= spMax`, `after*4 < spMax`, `creatineActive` e sem `CREATINA_USADA` → rola
  1d4 (`rollInternal` de 5 args), soma, adiciona `CREATINA_USADA`.
- `BREATHE`: `+2` se `turboBreath`. `Resources.pressure = BombRules.of(s).getPressure()`.
- `useItem` Bombas de Luta: `factor = DoseRules.factor(ts.doses, key)` antes do `take`; `takeFight(ts, key, e.getId(), factor)`.
- `end`: `bombs.onCombatEnd(sheetOf(p), e.getId(), userId)` depois de `vital.onCombatEnd`; `start`: `onCombatStart`.

- [ ] **Passo 1: testes** `stimulantCrashOnlyTwoPhysical` (substitui expectativa antiga +1 Mental/SP; dose repetida → 4),
  `preWorkoutNoCrash`, `synthAdrenalineFlowAndEndCollateral`, `amphetamineAndSynthRollWithDisadvantageAtEnd`,
  `preCombatAmphetamineAppliedAtStart` (+2 Adrenalina, iniciativa com bônus), `amphetamineWithoutFightResolvedAtRest`,
  `creatineTriggersOnceBelowQuarter`, `turboBloodBreathPlusTwo`, `npcSheetRollsPublic`.
- [ ] **Passos 2–4:** falha → implementar → `./mvnw -q test` verde. **Passo 5:** commit `feat(bombs): Bombas de Luta no combate`.

## Fase 5 — Front

### Task 9: ficha, regras e aprovações

**Arquivos:** `frontend/src/components/sheet/InventoryGrid.jsx` (`SHEET_USE`), criar
`frontend/src/components/sheet/PressurePanel.jsx`, `frontend/src/components/sheet/CharacterSheetView.jsx` (render no
bloco de Desgaste, perto de `f.doses`), `frontend/src/components/sheet/GmAdjustmentPanel.jsx` e
`ActivityLogPanel.jsx` (rótulos dos 3 GmActions), `frontend/src/components/campaign/RuleSettings.jsx`
(`PRIVATE_PRESSURE: ['Bombas em segredo', 'Rolagens de Pressão só para o Mestre (pode revelar)']`),
`frontend/src/components/approvals/ApprovalsPanel.jsx` (`BOMB_CHOICE`).

- `SHEET_USE`: `CICLO_LEVE: [['Ciclo: FOR','STR'],['Ciclo: DES','DEX']]`, `HORMONIO: [['… FOR','STR'],['… DES','DEX'],['… CON','CON']]`,
  `CICLO_PESADO|SANGUE_TURBINADO|QUEIMADOR|BOMBA_VETERINARIO: [['Iniciar Ciclo', null]]`, `ANFETAMINA: [['Tomar antes da luta', null]]`,
  `CREATINA: [['Abrir pote (1 semana)', null]]`.
- `PressurePanel({ bombs, isMaster, onGm })`: Pressão; selos `uso visível` (≥ 10) e `antidoping: positivo` (> 0);
  Ciclos/efeitos com dias restantes e, para o Mestre, botão "Encerrar" (`END_BOMB_ENTRY`); pendências com `<select>` +
  "Resolver"; campo numérico "Definir Pressão". Estilo `.label/.hint/.well`, ícones SVG, sem emoji.
- [ ] `npm run lint && npm run build` verdes; conferir com screenshot (Playwright) a ficha com Pressão > 10 e um Ciclo. Commit.

### Task 10: combate

**Arquivos:** `frontend/src/components/combat/ActionBar.jsx` (`ConsumableGroup`), cartão do participante em
`InitiativeTracker.jsx` (chip antidoping quando `resources?.pressure > 0`).
- `MAJOR`: opções = em si + aliados, custo 3 PA fixo. `KIT_CUTMAN`: segundo `<select>` (`HP` "2d6 HP", `WOUNDS` "Fechar
  Feridas", `HALF_BLIND` "Tratar Meio-Cego", `DISORIENTED` "Remover Desorientado") enviado como `variation`.
- [ ] lint/build verdes; screenshot do menu de consumíveis com Cutman e uma Bomba de Luta. Commit.

## Fase 6 — Documentação

### Task 11: AGENTS.md

- [ ] Nova seção "§55 Consumíveis e Bombas" (resumo do spec: coluna `bombs`, `BombService`, relógio por dias
  processados, `PRIVATE_PRESSURE`, GmActions, `MAJOR`), `bombs` na lista "Colunas novas sem migração automática",
  contagem de testes no TL;DR/§7. Commit `docs: consumíveis e bombas (§55)`.
