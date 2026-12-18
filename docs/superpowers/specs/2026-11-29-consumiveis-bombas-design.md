# Consumíveis e Bombas — design (§55)

Fonte das regras: `contexto/consumiveis_regras.md` (capítulo de Consumíveis). Escopo escolhido: **opção 1, automatizar tudo
o que o app já sustenta**. O que depende de julgamento vira aviso ao Mestre; o que depende de sistemas inexistentes fica
como texto.

## 1. Intenção

Alinhar os consumíveis do app ao capítulo: corrigir divergências (Estimulante, Creatina, Giz/Saquinho, Kit de Cutman,
Doses em combate), incluir o Pré-Treino e implementar **Bombas** de verdade: Pressão na ficha, Dado de Risco e d20
rolados no servidor, Consequências e Sequelas aplicadas onde já existe mecânica, Bombas de Luta no combate, Bombas de
Ciclo no fluxo de treino do TimeSkip e queda semanal da Pressão.

## 2. Objetivos / Não objetivos

**Objetivos**
- Catálogo `consumables.json` igual ao capítulo (Pré-Treino novo; 6 Bombas de Ciclo + 3 de Luta; Estimulante vira
  Bomba de Luta).
- Pressão, Ciclos ativos, efeitos com prazo e escolhas pendentes do Mestre guardados na ficha (1 coluna jsonb).
- Fim de Ciclo, fim de combate e queda semanal processados sozinhos, com rolagens no servidor (`RollService.rollInternal`).
- Treinos Plenos extras das Bombas com Teto Semanal de 4 por alvo; Hormônio com teto vitalício +9.
- Regra de Dose (Colateral dobrado, item de Treino não funciona 2× no dia) valendo também em combate.
- Avisos ao Mestre: escolhas do narrador (Aprovações), antidoping (chip no combate e na ficha), Pavio Curto, Padrão de Vida.

**Não objetivos** (ficam como texto no catálogo/ficha)
- Alimentação (Ração, Proteico, Hipercalórico, 0,3 kg do Termogênico, gordura dobrada do Queimador), Padrão de Vida,
  Peso nos Salões da Alta Casta, penalidades do antidoping (bolsa, Fama, banimento), preço/Acesso Ilegal, Lançamento
  Rápido (Saquinho de Pó só registra), adjacência/alcance (sem grade), Platô (não existe no app: ver `TrainingRules.weeklyFullLimit`).

## 3. Abordagens

**A. Onde vive o estado da Pressão/Ciclos**
1. Tabelas novas (`bomb_cycles`, `bomb_effects`) — consultas fáceis, mas 2 entidades, repositórios e migração.
2. Colunas soltas em `character_sheets` (`pressure int`, …) + jsonb para listas — espalha o estado.
3. **Escolhida:** um `jsonb` `character_sheets.bombs` com um record `BombState` (igual a `doses`/`missing_parts`). Volume
   pequeno, sempre lido junto com a ficha, sem FK; `ddl-auto=update` e `upgrade.sql` só precisam de uma coluna.

**B. Relógio (fim de Ciclo, queda semanal, prazos de 1/2 semanas)**
1. Semanas do TimeSkip (`(day-1)/7`, como o limite de Plenos) — quebra em TimeSkips de dias não múltiplos de 7 e entre
   TimeSkips.
2. Datas reais (`Instant`) — o jogo não tem relação com o relógio do mundo.
3. **Escolhida:** **contadores de dias processados por ficha**. `TrainingService.processDay` chama
   `BombService.onDay(sheet, treatedRest)` uma vez por dia processado; cada Ciclo/efeito tem `daysLeft`, a queda usa
   `cleanDays`/`treatedDays`. Funciona nos dois modos (IDLE_PERIOD avança por dia; TIMESKIP processa tudo no `close`),
   atravessa TimeSkips e não depende do calendário.

**C. +1 Treino Pleno sem estourar quando o Ciclo cruza duas semanas do TimeSkip**
1. Somar +1 ao limite de toda semana do TimeSkip tocada pelo Ciclo — dá +2 Plenos num Ciclo "atravessado".
2. **Escolhida:** cada Ciclo carrega `extraUsed` (alvos cujo Pleno extra já foi gasto). No treino, se o limite normal já
   foi atingido e há Ciclo ativo com extra livre para o alvo, o treino sai Pleno (teto 4) e o extra é marcado. Exato:
   1 Pleno extra por Ciclo e alvo.

**D. Escolhas do narrador (Distensão, Tendão Rompido)**: pendência em `BombState.pending` → item `BOMB_CHOICE` na aba
Aprovações → Mestre resolve com `GmAction.RESOLVE_BOMB_PENDING`. Alternativa descartada: sortear (contraria a regra).

## 4. Modelo de dados

### 4.1 `character_sheets.bombs` (jsonb, nulo = vazio)

```java
// sheet/entity/BombState.java — records imutáveis, como DoseEntry
record BombState(int pressure, int growthLimiter /*Hormônio, 0..9*/, int cleanDays, int treatedDays,
                 int withdrawalDays, boolean dependence,
                 List<Cycle> cycles, List<FightBomb> fight, List<Effect> effects, List<Pending> pending)
record Cycle(UUID id, String key, String choice /*STR|DEX|CON|null*/, int daysLeft /*7*/, boolean trained,
             boolean adulterated, boolean stacked, boolean strained, List<String> extraUsed)
record FightBomb(String key, UUID encounterId /*null = tomada antes do combate*/, boolean strained,
                 int factor /*Colateral da dose: 1, ou 2 se repetida*/, boolean paid /*crash já cobrado*/)
record Effect(UUID id, String kind /*PAVIO_CURTO|INSONIA|DISTENSAO|CORACAO_FORCADO|TENDAO|FIGADO|CREATINA*/,
              String target, Integer daysLeft /*null = até Pressão 0*/, int amount, UUID injuryId, boolean ok)
record Pending(UUID id, String kind /*DISTENSAO|TENDAO*/)
```
`stacked` = outra bomba de Ciclo ativa ao mesmo tempo (d20 com desvantagem); `strained` = usada com Desgaste Físico
`EXHAUSTED`/`COLLAPSE`. Creatina fica em `effects` (pote de 7 dias) para reaproveitar o mesmo relógio.

Entidade: `@JdbcTypeCode(SqlTypes.JSON) @Column(name="bombs", columnDefinition="jsonb") private BombState bombs;`
Getter tolerante a nulo via `BombRules.of(sheet)`.

### 4.2 Reaproveitados (sem coluna nova)
- **Limitador permanente** (Hormônio +3, Coração Espesso −10 SP): `CharacterSheet.limiterAdjustments` (chaves `STR`,
  `DEX`, `CON`, `SP` já lidas por `TrainingService.consolidate*`).
- **Limitador temporário** (Tendão Rompido −5, Fígado −10 CON): `PermanentInjury` (`affectedAttribute`,
  `limiterReduction`, `region` "Tendão Rompido (bomba)"/"Fígado Sobrecarregado (bomba)") — entra sozinho em
  `SheetRules.injuryLimiter` e aparece no boneco; o `Effect` guarda `injuryId` e remove a lesão no fim do prazo.
- **SP máximo** (Coração Forçado): `spMax -= amount` (amount real aplicado, mín. 1), devolvido quando a Pressão chega a 0.
- **Doses**: `CharacterSheet.doses` (`DoseEntry`) ganha as chaves `PRE_TREINO`, `ANFETAMINA`, `ESTIMULANTE`,
  `ADRENALINA_SINTETICA`, `ANALGESICO` (em combate).

### 4.3 Catálogo `consumables.json` (`ConsumableCatalog.Def` ganha `String risk`, ex. `"d8"`)

Valores de `use` (custo em `CombatService.useCost`): `SELF` = em si 1 PA, em aliado 3 PA; `ALLY` = só em outro, 3 PA;
`MAJOR` (novo) = em si ou aliado, sempre 3 PA (Tala); `OFFENSIVE` = inimigo, 2 PA; `NONE` = fora de combate. +1 PA no
Acesso Rápido. **Todo consumível cujo uso no capítulo é Ação Menor/Maior fica usável em combate** (pedido do usuário);
só os de **Treino** (Creatina, Pomada, Termogênico), o Calmante (efeito "fora de combate"), Alimentação, munição e Bombas
de Ciclo ficam `NONE`.

| key | nome | use | effect | dose | risk |
|---|---|---|---|---|---|
| `TALA` | Tala | **MAJOR** (era ALLY) | SPLINT | – | – |
| `ENERGETICO` | Energético | **SELF** (era NONE) | **DOSE** | sim | – |
| `CICLO_LEVE` (chave mantida) | Oral Leve | NONE | CYCLE | – | d4 |
| `CICLO_PESADO` (mantida) | Injetável Pesado | NONE | CYCLE | – | d8 |
| `HORMONIO` | Hormônio de Crescimento | NONE | CYCLE | – | d10 |
| `SANGUE_TURBINADO` | Sangue Turbinado | NONE | CYCLE | – | d6 |
| `QUEIMADOR` | Queimador | NONE | CYCLE | – | d6 |
| `BOMBA_VETERINARIO` (mantida) | Bomba de Veterinário | NONE | CYCLE | – | d10 |
| `ANFETAMINA` | Anfetamina | SELF | AMPHETAMINE | sim | d4 |
| `ESTIMULANTE` (mantida) | Estimulante de Combate | SELF | STIMULANT | sim | d6 |
| `ADRENALINA_SINTETICA` | Adrenalina Sintética | SELF | SYNTH_ADRENALINE | sim | d8 |
| `PRE_TREINO` (novo, grupo STIMULANT) | Pré-Treino | SELF | STIMULANT | sim | – |
| `CREATINA` | Creatina | **NONE** (era SELF) | – | – | – |
| `ANALGESICO` | Analgésico | SELF | **DOSE** (era null) | sim | – |
| `KIT_CUTMAN` | Kit de Cutman | **SELF** (era NONE) | CUTMAN | – | – |
| `SAQUINHO_PO` | Saquinho de Pó | SELF | CHALK_BAG (ramo próprio) | – | – |

Textos (`text`) reescritos conforme o capítulo; `conditions.json` `ESTIMULADO.exit` = "3 rodadas; Estimulante de
Combate: +2 Desgaste Físico ao fim".

### 4.4 API
- `POST /character-sheets/{sid}/inventory/{itemId}/use {option?}` (existente) passa a aceitar Bombas de Ciclo
  (`option` = STR/DEX no Oral Leve, STR/DEX/CON no Hormônio), Anfetamina, Creatina e Kit de Cutman com `option`
  `HP|WOUNDS` (fora de combate Meio-Cego/Desorientado não existem: são condições de combate).
- `POST /encounters/{eid}/actions` `USE_ITEM` (existente, fluxo normal para todos, com `targetParticipantId`):
  efeitos novos; o Kit de Cutman usa `variation` como opção (`HP|WOUNDS|HALF_BLIND|DISORIENTED`) — sem campo novo no
  record cheio de construtores. Dose aplicada em aliado registra a Dose **na ficha do alvo**.
- `GmAction` (ajuste manual do Mestre, cobre o tempo fora de TimeSkip):
  - `SET_PRESSURE` (`value` ≥ 0; chegar a 0 dispara os efeitos de "Pressão 0": devolve Coração Forçado, limpa
    Dependência, remove Fígado se `ok`);
  - `END_BOMB_ENTRY` (`targetId` = id de Ciclo ou efeito): encerra **agora** com o fim normal — Ciclo rola Risco, d20 e
    aplica ganhos; efeito expira (remove lesão, devolve SP etc.);
  - `RESOLVE_BOMB_PENDING` (`targetId` = pendência, `field` = escolha: STR/DEX/CON ou
    `LEFT_ARM|RIGHT_ARM|LEFT_LEG|RIGHT_LEG`).
- Regra opcional da campanha `OptionalRule.PRIVATE_PRESSURE` (desligada = público): ver §4.5.
- Respostas: `SheetFatigue.bombs` (mesma visibilidade do Desgaste); `EncounterResponse.Resources.pressure` (só Mestre
  e dono, regra já existente); `ApprovalItemResponse` tipo `BOMB_CHOICE`.

### 4.5 Público ou privado (escolha do Mestre)

Controle: regra opcional `PRIVATE_PRESSURE` em Configurações (`RuleSettings.jsx`, mesma tela das outras regras). Todas as
rolagens de Bomba (Veterinário, Dado de Risco, d20, Consequência, Sequela) passam por
`RollService.rollInternal(..., RollChannel channel)` (sobrecarga nova; hoje é fixo em PUBLIC):
- **desligada** → `PUBLIC` (toda a mesa vê o cartão);
- **ligada** → `GM_PRIVATE`: o cartão só aparece para o Mestre, que pode **revelar** rolagem por rolagem com o
  `POST /campaigns/{cid}/rolls/{rid}/reveal` que já existe (§19).

O que "privado" significa (sem custo extra): esconde as rolagens **da mesa**. O dono continua vendo o **resultado** na
própria ficha (Pressão, efeitos, log de atividade — mesma visibilidade do Desgaste), só não vê o cartão da rolagem até o
Mestre revelar. Esconder a Pressão do próprio dono exigiria filtrar o log de atividade; fica fora.

### 4.6 Código novo
- `sheet/service/rules/BombRules` (puro): dado de risco por chave, `cycleBonus(state, target)`, `plenoLimit(...)`
  (teto 4), tabela de Consequência/Sequela, `decay(treatedDays)` 2/4, `restQuality(q, doses, state)` (grau pior,
  Insônia), `growthGain(state)`, `creatineActive`, `turboBreath`.
- `sheet/service/BombService` (Mockito-friendly, usa `RollService` e `SheetActivityLogService`):
  `startCycle`, `takeFight`, `onDay`, `onCombatStart`, `onCombatEnd`, `onRest`, `resolvePending`.
  Chamado por `CharacterSheetService`, `TrainingService` e `CombatService` (sem ciclo de dependência: só repositórios +
  RollService).
- `DoseRules.apply(sheet, key)`: o `switch` de Doses que hoje está em `CharacterSheetService.useConsumable` sai para cá
  (muta só fadiga/doses) e é usado pela ficha e pelo combate.

## 5. Fluxos

1. **Início de Ciclo** (ficha, dono/Mestre): exige `option` quando aplicável; rejeita mesma bomba já ativa e Hormônio
   com `growthLimiter == 9`. Veterinário rola 1d6 (1–2 → `adulterated`). Marca `stacked` nele e nos ativos se houver
   outro; `strained` pela faixa de Desgaste Físico; zera `cleanDays`. Resultado no log lembra Padrão de Vida Simples.
2. **Treino** (`TrainingService.train`): Distensão ativa no alvo → `LOST` "Distensão". Limite de Plenos:
   `min(4, base + kit)`; se atingido e há Ciclo não adulterado com extra livre para o alvo → Pleno, extra marcado
   (teto 4). Abstinência (Dependência, Pressão > 0, sem Ciclo) → −1 em STR/CON (mín. 1). Ciclo ativo → `trained = true`.
3. **Repouso** (`TrainingService.rest`): qualidade = base → Kit de Socorros → grau pior por `PRE_TREINO`/`ANFETAMINA`
   (Colateral de Dose: 1, 3, 5 graus) → Insônia (máx. SIMPLE), mín. PRECARIOUS. Pré-Treino: +1 Desgaste Mental por
   unidade de Colateral. `BombService.onRest` rola bombas de luta tomadas fora de combate e não usadas.
4. **Dia processado** (`onDay`, depois de treino/repouso): decrementa efeitos (expira Tendão → remove a lesão;
   Creatina; Insônia; Distensão; Pavio Curto); Ciclos `daysLeft--`; os que chegam a 0 no mesmo dia formam um **grupo**:
   rola o Dado de Risco de cada um, soma à Pressão, rola 1d20 (desvantagem se grupo ≥ 2, `stacked` ou `strained`);
   `d20 ≤ Pressão` → Consequência. Ganhos do Ciclo só com `trained && !adulterated` (Hormônio: +min(3, 9 − acumulado)
   em `limiterAdjustments`). Queda: dia sem Ciclo ativo e sem bomba → `cleanDays++` (+`treatedDays` se Repouso
   TREATED efetivo); aos 7 → Pressão −2 (−4 se 7 tratados), mín. 0, zera contadores. Dependência: a cada 7 dias sem
   Ciclo com Pressão > 0 → +1 Desgaste Mental. Pressão chega a 0 → devolve Coração Forçado, limpa Dependência e remove
   Fígado se `ok`.
5. **Combate**: `start` aplica doses pendentes (Energético +1/+1, Anfetamina +2 Adrenalina/+2 Iniciativa) e liga as
   `FightBomb` sem encontro a este encontro. `USE_ITEM` registra Dose + `FightBomb`. `end` → `BombService.onCombatEnd`:
   crash pendente do Estimulante, Colateral da Adrenalina Sintética, Dados de Risco + d20 (desvantagem se ≥ 2 bombas
   ou `strained`) e Consequência.

## 6. Regra a regra

Legenda: **A** automatizado · **M** aviso ao Mestre · **T** texto/manual.

| Regra | Tipo | Como | Arquivos |
|---|---|---|---|
| Atadura (Menor, estanca) | A | já existe (`STANCH`) | — |
| Gaze (estanca + 1d4 HP) | A | já existe | — |
| Tala (Ação Maior; suspende Localizados até fim da cena) | A | já existe (`SPLINT`); `use` vira `MAJOR` (em si também, sempre 3 PA) | `consumables.json`, `CombatService.useCost`, `ActionBar.jsx` |
| Sais de Amônia (PQ, 1×/combate) | A | já existe (`WAKE_KP`) | — |
| Analgésico (Dose: −2 Desg. Físico escondido; +1 no Repouso) | A | ficha já; combate passa a usar `DoseRules.apply` (hoje cai em "aplicar manualmente" e gasta o item) | `consumables.json`, `DoseRules`, `CombatService.useItem` |
| Calmante (Repouso +1 Mental; desv. Iniciativa no dia) | A | já existe (só ficha) | — |
| Kit de Cutman: fecha Feridas / 2d6 HP | A | já existe na ficha | — |
| Kit de Cutman em combate: fecha Feridas / 2d6 HP / trata Meio-Cego / remove Desorientado | A | `USE_ITEM` normal (em si 1 PA, aliado 3 PA, alvo escolhido), efeito `CUTMAN`, opção em `variation` | `CombatService`, `ActionBar.jsx` |
| Cutman só fora de combate/entre rounds de luta Real; aplicado por quem conhece medicina | M | o app não detecta o intervalo: aviso no resultado/log ("só no intervalo entre rounds de luta Real; exige conhecimento de medicina") | `CombatService` |
| Kit 5 usos | T | quantidade do item = usos (já é como decrementa) | — |
| Creatina: 1 semana, 1×/combate SP < 25% → +1d4 | A | uso pela ficha abre `Effect CREATINA` 7 dias; `VitalService.applySp` dispara sozinho ao cruzar 25% (condição `CREATINA_USADA` já existe); sai o ramo `CREATINE` do `useItem` | `consumables.json`, `BombService`, `VitalService`, `CombatService` |
| Creatina +0,2 kg na 1ª semana | A | `weightKg += 0.2` ao abrir pote sem Creatina ativa (sem divisão músculo/gordura no app) | `BombService` |
| Pomada (−1 Desg. Físico) | A | já existe | — |
| Pomada: não em membro com ferimento que prejudique treino | M | aviso no resultado se houver lesão ativa | `DoseRules.apply` |
| Giz (+1 FOR agarre 3 rodadas) | A | já existe | — |
| Termogênico (+1 Mental, desv. Iniciativa) | A | já existe | — |
| Termogênico −0,3 kg | T | Alimentação fora do escopo | `consumables.json` |
| Spray de Pimenta (DES×CON, Olho Irritado 1d4, só água) | A | já existe | — |
| Saquinho de Pó (Lançamento Rápido com vantagem) | T | ramo próprio `CHALK_BAG`: só registra e gasta (hoje dá Giz por engano) | `CombatService` |
| Isotônica 1d6 SP | A | já existe | — |
| Energético (+1 Adrenalina, +1 Iniciativa; +1 Desg. Físico no Repouso) | A | já existe na ficha; passa a ser usável em combate (`use` SELF, `DoseRules.apply`: vale para o **próximo** combate do dia); generalizado em `DoseRules.initiativeBonus/startAdrenaline` | `consumables.json`, `DoseRules`, `CombatService` |
| Calmante em combate | T | o efeito do capítulo é "fora de combate": continua só pela ficha | — |
| Dose em aliado | A | registrada nas `doses` da ficha do **alvo** | `CombatService.useItem` |
| Pré-Treino (3 rodadas imune Desorientado/Atordoado, +2 Vontade) | A | catálogo novo, efeito `STIMULANT` (condição `ESTIMULADO`) | `consumables.json` |
| Pré-Treino Colateral: Repouso 1 grau pior, +1 Mental | A | Dose registrada em combate; aplicado em `rest` | `DoseRules`, `TrainingService.rest` |
| Estimulantes proibidos em competição | M | antidoping/aviso (abaixo) | — |
| Uso em si: Menor; Acesso Rápido +1 Menor; em aliado: Maior; ofensivo mira inimigo | A | já existe (`useCost`); toda Bomba de Luta, Pré-Treino, Analgésico, Energético e Cutman entram no seletor de alvo do `ActionBar` | `ActionBar.jsx` |
| Tempo fora de TimeSkip | M | ajuste manual: `SET_PRESSURE`, `END_BOMB_ENTRY` (encerra Ciclo/efeito com o fim normal) | `CharacterSheetService.applyAction`, `BombService` |
| Rolagens/Pressão públicas ou privadas | A | regra opcional `PRIVATE_PRESSURE` (§4.5) | `OptionalRule`, `RollService`, `BombService`, `RuleSettings.jsx` |
| Inconsciente só recebe de outro | A | já existe (inconsciente não age) | — |
| Dose repetida no dia dobra Colateral | A | `DoseRules.factor/collateral` passa a valer em combate (Estimulante e Adrenalina Sintética via `FightBomb.factor`/`paid`; Anfetamina e Pré-Treino via contagem em `doses`) | `DoseRules`, `CombatService`, `VitalService` |
| Narrador pode reduzir efeito da Dose repetida | M | resultado diz "dose repetida" (já existe) | — |
| Colateral acontece mesmo sem efeito | A | crash do Estimulante também em `onCombatEnd` (hoje só na expiração) | `VitalService.onCombatEnd` |
| Item de Treino não funciona 2× no dia | A | Pomada/Termogênico/Creatina: 2ª no mesmo dia → 400, item não gasto | `DoseRules.apply`, `BombService` |
| Ração, Proteico, Hipercalórico | T | fora do escopo | — |
| Bombas: Acesso Ilegal, preço dobrado, exige Crime | T | texto | `consumables.json` |
| Pressão começa 0, sobe pelo Dado de Risco | A | `BombState.pressure` | `BombService` |
| Teste 1d20 ≤ Pressão → Consequência | A | `onDay`/`onCombatEnd` | `BombService` |
| Desvantagem: 2+ bombas no Ciclo/combate, ou bomba com Exaurido/Colapso | A | `stacked`/`strained`/tamanho do grupo | `BombRules` |
| Queda −2 por semana sem bomba; −4 com Repouso Tratado todos os dias | A | `cleanDays`/`treatedDays` | `BombService.onDay`, `TrainingService.processDay/rest` (devolve qualidade efetiva) |
| Pressão ≥ 10 visível; Peso nos Salões | M/T | selo "uso visível" na ficha; Peso é texto | `PressurePanel.jsx` |
| Pressão > 0 aparece no antidoping | M | selo "antidoping: positivo" na ficha e chip no participante (só Mestre/dono) | `EncounterResponse`, `InitiativeTracker`/`PressurePanel` |
| Antidoping: bolsa, Fama, banimento | T | fora do escopo | — |
| Ciclo = 1 semana | A | `Cycle.daysLeft = 7` dias processados | `BombService` |
| Ciclo exige treinar | A | `trained`; sem treino, sem ganho (Pressão sobe igual) | `TrainingService`, `BombService` |
| Ciclo exige Padrão de Vida Simples | M | lembrete no resultado | `BombService` |
| Ciclos seguidos permitidos | A | nada impede; mesma bomba simultânea → 400 | `BombService` |
| Não altera ganho base; Plenos extras até Teto 4 por alvo | A | abordagem C | `TrainingRules.train`, `TrainingService.train` |
| Oral Leve +1 Pleno FOR ou DES (escolha no início) | A | `option` | `BombService`, `InventoryGrid.jsx` |
| Injetável Pesado +1 Pleno FOR, CON, HP | A | idem | — |
| Injetável: Platô não se aplica | T | Platô não existe no app | — |
| Hormônio +3 Limitador FOR/DES/CON, máx +9 na vida | A | `limiterAdjustments` + `growthLimiter` | `BombService` |
| Sangue Turbinado +1 Pleno SP; Respirar +2 SP no Ciclo | A | `BREATHE` soma +2 com Ciclo ativo | `CombatService` |
| Queimador +1 Pleno DES | A | idem | — |
| Queimador: gordura perdida dobrada | T | Alimentação | — |
| Veterinário: 1d6 no início, 1–2 adulterado | A | rolado no servidor | `BombService` |
| Anfetamina +2 Adrenalina, +2 Iniciativa | A | em combate: Adrenalina +2 e `initiative += 2` (sem reordenar); antes do combate (ficha): aplicado no `start` | `CombatService`, `DoseRules` |
| Anfetamina Colateral: Repouso 1 grau pior | A | `rest` | `TrainingService` |
| Estimulante de Combate: Colateral +2 Desg. Físico ao fim | A | `stimulantCrash` sem +1 Mental e sem corte de SP | `VitalService` |
| Adrenalina Sintética: Adrenalina → 5 (Fluxo) | A | `setAdrenaline(max(5, atual))` | `CombatService` |
| Adrenalina Sintética: fim do combate +1 Físico +1 Mental | A | `onCombatEnd` (×Colateral de Dose) | `BombService` |
| Dado de Risco das Bombas de Luta no fim do combate | A | `onCombatEnd`; tomada fora de combate e sem luta → no próximo Repouso | `BombService` |
| C1 Pavio Curto: +2 Mental | A | — | `BombService` |
| C1: teste Mental ND 12 quando provocado (1 semana) | M | `Effect PAVIO_CURTO` 7 dias, selo na ficha | `PressurePanel.jsx` |
| C2 Insônia: Repousos da semana ≤ Simples | A | `Effect INSONIA` 7 dias | `BombRules.restQuality` |
| C3 Distensão: FOR/DES/CON (narrador) sem treino 2 semanas | A+M | pendência → Mestre escolhe → `Effect DISTENSAO` 14 dias bloqueia treino | `BombService`, `ApprovalService`, `TrainingService` |
| C4 Coração Forçado: SP máx −10 (mín 1) até Pressão 0 | A | `Effect CORACAO_FORCADO` | `BombService` |
| C5 Dependência: Abstinência −1 Pleno FOR/CON, +1 Mental por semana sem Ciclo | A | `dependence`, `withdrawalDays` | `BombService`, `TrainingService` |
| C6 Sequela → 1d6 | A | — | `BombService` |
| S1–2 Tendão Rompido: membro (narrador) Inútil 2 meses, Limitador FOR (braço)/DES (perna) −5 | A+M | pendência → lesão `PermanentInjury` −5 + `Effect TENDAO` 56 dias; "Membro Inútil" em combate é texto (não há mecânica) | `BombService` |
| S3–4 Fígado: Limitador CON −10 até zerar Pressão com Repouso Tratado em todas as semanas | A | lesão + `Effect FIGADO.ok` (cai para false numa semana de queda não tratada) | `BombService` |
| S5–6 Coração Espesso: Limitador SP −10 permanente | A | `limiterAdjustments["SP"] -= 10` | `BombService` |
| Lutas clandestinas sem antidoping | T | Mestre ignora o selo | — |

## 7. UI

- `sheet/InventoryGrid.jsx`: `SHEET_USE` ganha Bombas de Ciclo (Oral Leve: botões FOR/DES; Hormônio: FOR/DES/CON; demais
  "Iniciar Ciclo"), Anfetamina ("Tomar antes da luta") e Creatina ("Abrir pote"). Backend: `SHEET_USE` vai para
  `BombRules`/`DoseRules` com as chaves novas.
- `sheet/PressurePanel.jsx` (novo, pequeno) dentro do bloco de Desgaste em `CharacterSheetView`: Pressão, selos
  "uso visível" (≥ 10) e "antidoping: positivo" (> 0), Ciclos com dias restantes, efeitos ativos (Pavio Curto, Insônia,
  Distensão, Creatina…), pendências; Mestre: campo para `SET_PRESSURE`, botão "Encerrar" por Ciclo/efeito
  (`END_BOMB_ENTRY`) e seletor + botão para `RESOLVE_BOMB_PENDING`.
- `combat/ActionBar.jsx` (`ConsumableGroup`): tudo com `use != NONE` aparece com seletor de alvo (já existe); novo
  `MAJOR` (em si + aliados, 3 PA); Kit de Cutman ganha um segundo seletor com a opção de efeito (enviada em
  `variation`). Chip "antidoping" no cartão do participante quando `resources.pressure > 0`.
- `campaign/RuleSettings.jsx`: rótulo de `PRIVATE_PRESSURE` ("Bombas em segredo: rolagens de Pressão só para o Mestre").
- Aba Aprovações: tipo `BOMB_CHOICE` com foco na ficha (`focusSection` do bloco de Desgaste).

## 8. Migração

- Coluna nova `character_sheets.bombs jsonb` (nula): `ddl-auto=update` cria; em `upgrade.sql` entram
  `ADD COLUMN IF NOT EXISTS bombs jsonb` + `DROP NOT NULL` (regenerar com `scripts/gen_upgrade_sql.py` ou acrescentar
  as 2 linhas no mesmo formato). Sem CHECK novo a temer (o upgrade já derruba todos).
- **Itens antigos**: as chaves `CICLO_LEVE`, `CICLO_PESADO`, `BOMBA_VETERINARIO` e `ESTIMULANTE` são mantidas, então
  `applyKeys` continua validando inventários existentes sem UPDATE. O nome gravado no item ("Bomba: Ciclo Leve (oral)")
  fica até o Mestre editar — cosmético.
- Condição `ESTIMULADO` ativa durante o deploy: o crash novo só muda o valor; sem migração.
- `GmAction` novos e tipo de aprovação são strings; nada a migrar.
- AGENTS.md: nova seção §55 + coluna em "Colunas novas sem migração automática".

## 9. Testes (TDD, JUnit 5 + Mockito)

- `BombRulesTest` (novo): dado por chave; tabela de Consequência/Sequela; queda 2/4 e mínimo 0; teto de Plenos 4 com
  Ciclo, kit e Abstinência (mín. 1); grau de Repouso (Pré-Treino ×2 = 3 graus, Insônia, mín. PRECARIOUS); Hormônio
  9 − acumulado; desvantagem (grupo ≥ 2, `stacked`, `strained`).
- `BombServiceTest` (novo, `RollService` mockado): início de Ciclo (opção obrigatória, duplicada → 400, Veterinário
  adulterado); `onDay` fecha Ciclo, soma risco, d20 ≤ Pressão dispara cada Consequência 1–6; Sequelas criam lesão /
  ajustam Limitador; pendência → resolução; expiração de Tendão remove lesão; Pressão 0 devolve SP máx e limpa
  Dependência; Fígado só sai com `ok`; `onCombatEnd` com 2 bombas rola com desvantagem; `onRest` rola bomba tomada
  sem luta.
- `DoseRulesTest`: `apply` para cada Dose; item de Treino 2× → exceção; `initiativeBonus/startAdrenaline` com
  Anfetamina.
- `TrainingRulesTest`/`TrainingServiceTest`: Pleno extra consumido uma vez por Ciclo; Distensão → LOST; Repouso pior;
  `onDay` chamado por dia com `treatedRest`.
- `CombatServiceTest`: Anfetamina, Adrenalina Sintética, Pré-Treino, Cutman (4 opções, em si e em aliado, aviso no
  texto), Tala `MAJOR` em si = 3 PA, Dose em aliado vai para a ficha do alvo, Saquinho só registra, Analgésico em
  combate, Respirar +2 com Sangue Turbinado, `end` chama `BombService.onCombatEnd`.
- `RollServiceTest`/`BombServiceTest`: com `PRIVATE_PRESSURE` ligada as rolagens saem em `GM_PRIVATE`.
- `VitalServiceTest`: crash do Estimulante = +2 Físico (×Colateral), crash também no fim do combate; Creatina dispara
  sozinha uma vez.
- `CharacterSheetServiceTest`: `useConsumable` com Ciclo/Anfetamina/Creatina; `SET_PRESSURE`, `END_BOMB_ENTRY`,
  `RESOLVE_BOMB_PENDING`.

## 10. Ambiguidades e decisões propostas

1. **"Semana"** = 7 dias processados de TimeSkip por ficha (abordagem B); tempo fora de TimeSkip não conta (o Mestre
   ajusta com `SET_PRESSURE`/`END_BOMB_ENTRY`). Último Ciclo de um TimeSkip curto continua no próximo.
2. **Grupo de Ciclos**: Ciclos que terminam no mesmo dia rolam juntos (um d20). Ciclos sobrepostos que terminam em
   dias diferentes rolam separados, mas com desvantagem (`stacked`).
3. **"Precisa treinar"** = qualquer TREINO processado durante o Ciclo (atributo, recurso, técnica ou graduação).
4. **Tendão Rompido "2 meses"** = 56 dias (8 semanas; o capítulo mede temporada em 12 semanas).
5. **Fígado**: sai quando a Pressão chega a 0 e todas as semanas de queda desde a Sequela foram tratadas; senão fica e o
   Mestre remove pela ficha (REMOVE_INJURY).
6. **Consequências repetidas** acumulam (dois Coração Forçado = −20 SP máx; Insônia/Pavio renovam o prazo).
7. **Hormônio no teto** (+9) → 400 ao iniciar, item não gasto.
8. **Item de Treino 2× no dia** → 400, item não gasto (em vez de gastar sem efeito).
9. **Anfetamina em combate**: +2 Iniciativa vai para o valor do participante; a ordem do turno não é refeita (o Mestre
   reordena se quiser). Tomada antes do combate entra no `start` como o Energético.
10. **Pré-Treino**: o +1 Desgaste Mental entra no Repouso (Colateral "depois"), não na hora.
11. **"Dia" da Dose** = até o próximo Repouso (convenção atual de `doses`).
12. **NPCs**: recebem Pressão de Bombas de Luta, mas não têm relógio (fichas de NPC não passam por `processDay`).
13. **Exportação** (`.tatakai.json`) não leva `bombs`, como já não leva doses e treino pendente.
14. **Rolagens de Pressão**: canal escolhido pela regra `PRIVATE_PRESSURE` (§4.5); privado não esconde o resultado do
    dono.
15. **Membro Inútil** não tem mecânica de combate: fica como lesão no boneco + texto.
16. **Cutman fora de combate** continua só com Feridas/HP (Meio-Cego e Desorientado são condições de combate).

## 11. Respostas do usuário (2026-11-29) e interpretação adotada

Texto literal: "1. Pode ser manual 2. Pode ser publica ou privada depende o que eu desejo 3. Itens Consumiveis que
podem ser usados em combate devem ser possivel serem usados, podendo colocar qual seria o alvo".

1. **Manual basta**: sem botão "passar N semanas". O Mestre cobre o tempo fora de TimeSkip com `SET_PRESSURE` e
   `END_BOMB_ENTRY` (encerrar Ciclo com rolagens/ganhos, expirar efeitos e prazos), §4.4.
2. **O Mestre escolhe**: regra opcional `PRIVATE_PRESSURE` por campanha; privado = canal `GM_PRIVATE` com revelação por
   rolagem; o dono segue vendo o resultado na própria ficha (§4.5).
3. **Todo consumível de Ação Menor/Maior é usável em combate com alvo**, pelo fluxo normal de `USE_ITEM` (em si 1 PA,
   aliado adjacente 3 PA, ofensivo mira inimigo, Inconsciente só recebe de outro), incluindo Kit de Cutman com a opção
   de efeito, Analgésico, Energético, Pré-Treino e Bombas de Luta. Sem botão exclusivo do Mestre; "só entre rounds de
   luta Real" vira aviso. Itens de Treino/semana (Creatina, Pomada, Termogênico), Calmante, Bombas de Ciclo e
   Alimentação continuam fora de combate.
