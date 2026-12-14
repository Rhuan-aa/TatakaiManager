# Traços como plugins — design (05/12/2026)

Base: branch `feat/tracos-plugins`, com as mudanças não commitadas da árvore (consumíveis/bombas, peso, limitadores),
que não são revertidas. Linhas citadas (`Classe:linha`) referem-se ao disco nesta data. Nada aqui foi implementado.

---

## 1. Intenção

O usuário quer que a lógica de cada traço saia do núcleo: o núcleo (combate, rolagens, treino, ficha) não conhece
nenhum traço pelo nome e só pergunta "algum traço da ficha mexe nisto?" em pontos fixos. Cada traço é um plugin
(diagrama `contexto/traço/microkernel.png`: TRAIT-PLUGINs → CORE TRAITS; TRAIT-PLUGIN → FRONT). Assim, um traço novo é
um arquivo novo, sem mexer no motor, e o motor não acumula `if (nome == "Ossagem")`.

Por quê agora: o catálogo de traços foi refeito no Notion (`contexto/traço/TRAÇOS/`). Hoje só os **ganhos de
construção** (`BuildGains`: atributos, HP/SP/PQ, limitadores) têm efeito no sistema; todo o resto é texto. O usuário
quer que os traços base do sistema sejam usáveis e visíveis no front, com automação sempre que a regra for clara.

### 1.1 Decisões do usuário (não reabrir)

- **Catálogo base = 93 traços:** os que têm arquivo de descrição em `contexto/traço/TRAÇOS/<raridade>/`. Nome citado
  no índice da raridade sem arquivo (ex.: "Precisão" no índice Comum) **não entra**.
- **Divinos:** só **Físico Perfeito** (o usuário disse "Corpo Perfeito"; entendemos Físico Perfeito — suposição já
  comunicada a ele). Os outros 9 Divinos saem. Há dois arquivos "Físico Perfeito"; vale o mais novo (id `309e…`), que
  `scripts/notion_seed.py` já escolhe.
- **Híbrido priorizando automação:** número ou regra clara → o plugin aplica sozinho; efeito ativável → botão com
  custo e contador de usos; o que depende de julgamento → texto para o Mestre.
- **Uma classe Java por traço** (`@Component` implementando `TraitPlugin`, métodos `default`). O núcleo consulta os
  plugins da ficha em pontos fixos, sem conhecer traço nenhum.
- **Front genérico:** nenhum traço tem tela própria. O plugin informa botões, contadores e escolhas; ficha e combate
  desenham isso de forma genérica. Traço sem plugin (ex.: criado por um Mestre) aparece só com texto.
- Mestres (não programadores) continuam podendo criar traços sem mecânica.

### 1.2 Objetivos

1. Os 93 traços base aparecem na ficha e no combate com o que fazem, o que é automático e o que é do Mestre.
2. Todo efeito numérico ou de regra clara é aplicado pelo servidor, com parcela nomeada na rolagem
   ("Traço: Ossagem −1") e registro na linha do tempo/atividade.
3. Traço novo com mecânica = 1 classe + 1 teste; zero linha no núcleo, desde que use um ponto de encaixe existente.
4. Um teste falha se um traço base não tiver plugin nem estiver declarado como "só texto", e outro falha se o núcleo
   citar um traço pelo nome.

### 1.3 Não-objetivos

- Mestre criar **mecânica** sem programador (só texto). Mudar um número de traço exige código e deploy.
- Grade/distância tática, alcance, linha de visão. Onde o traço fala em metros/"que possa ver", vale a suposição da §8.
- Specs, Melhorias Corporais, Conhecimentos, Desconstrução, Fintar/Analisar e Alimentação automatizada: não existem no
  sistema; o traço que depende deles fica como texto nessa parte.
- Migrar as passivas de arte (§47 do AGENTS: `hasArtNamed("Capoeira")` etc.) para plugins.
- Versionar a mecânica por `traitVersion` (ver §5.4).

### 1.4 Anti-objetivos (o que não fazer)

- Nenhuma DSL/JSON de efeitos, nenhum "motor de regras" genérico.
- Nenhum `if` com nome/chave de traço fora de `trait/plugins/`.
- Plugin não acessa repositório nem serviço do núcleo diretamente (só pelo `TraitPort`, §4.5) — evita ciclos e mantém
  o plugin testável sem Spring/Mockito.
- Nenhuma tela por traço.

### 1.5 Restrições

- Monólito modular Java 21/Spring Boot 3.3; Mongo para o catálogo (`traitDefinitions`), Postgres para a ficha
  (`character_traits`, snapshot). Sem FK entre os dois.
- Produção usa `ddl-auto=validate` + `db/upgrade.sql` idempotente aplicado no boot (`SchemaUpgradeConfig`).
- Broker STOMP em memória, 1 réplica.
- Rolagem sempre no servidor (`RollService`). Toda mutação de ficha gera `sheet_activity_logs`; em combate, `CombatEvent`.
- Idioma: domínio e mensagens em pt-BR; identificadores em inglês. TDD (`*ServiceTest`/regras puras).

---

## 2. Abordagens

| | (1) Classe por traço (**escolhida**) | (2) Mecânica em dados JSON | (3) JSON + classe |
|---|---|---|---|
| Como | `@Component` por traço; núcleo pergunta em pontos fixos | catálogo descreve efeitos (`{when, add, to}`) e um interpretador aplica | numérico simples em JSON, complexo em classe |
| Traço complexo (Regente Interno, Monstrificação, Biomecânica Perfeita) | cabe: é código | não cabe; vira DSL com condições, estados e escolhas | cabe, na classe |
| Mestre cria mecânica | não | sim (vantagem única) | só o simples |
| Depuração | stack trace, teste unitário | interpretador opaco | dois caminhos |
| Manutenção | 1 lugar por traço | DSL cresce a cada traço | dois caminhos para manter e testar |
| Custo | mudar número exige programador e deploy | — | — |

Escolhida a (1): os traços do Notion são, em grande parte, regras com condição e estado (marcas, contadores por
rodada, escolhas no início do turno), que a (2) só suportaria virando linguagem. A (3) duplicaria o caminho de
execução sem ganho real, já que o Mestre continua criando traços só de texto em qualquer opção.

Um ponto da (2) é mantido porque já existe e funciona: **os números da construção continuam como dados**
(`BuildGains` no catálogo), porque valem também para traços criados por Mestre e são aplicados uma única vez no envio
da Construção. Plugin é comportamento; ganho de construção é dado.

---

## 3. Visão geral

```
catalog/traits.json ──(boot sync)──► Mongo traitDefinitions {key, ...}
                                          │ snapshot na aquisição
                                          ▼
                       Postgres character_traits {trait_key, state, ...}
                                          │
             TraitRegistry.of(sheet) = plugins das chaves da ficha ∪ concedidas (grants), sem repetir
                                          │
   núcleo (combat/roll/progression/sheet/build) ── modify(Query) / on(Event) / actions() ──► plugins
                                          │                                     │
                                          └──────── TraitPort (efeitos) ◄───────┘
                                          ▼
                     respostas da ficha/encontro: traits[] {coverage, note, counters, actions}
                                          ▼
                     front genérico: TraitItem (ficha), grupo "Traços" (ActionBar), opções no AttackBuilder
```

Módulo novo `trait/` (padrão de camadas do AGENTS §4.1):

```
trait/
  plugin/    TraitPlugin, TraitMods, Query, Contribution, TraitEvent, EventCtx, TraitAction, UseCtx, TraitPort
  plugins/   common/ rare/ epic/ legendary/ divine/   ← uma classe por traço (OssagemTrait.java …)
  service/   TraitRegistry, TraitViewService (monta traits[] das respostas), TraitUseService (botões fora de combate),
             TraitCatalogSync (boot: traits.json → Mongo + backfill de trait_key)
  controller/TraitController (POST /character-sheets/{sid}/traits/{ctid}/use)
  dto/       TraitView, TraitUseRequest
```

Direção das dependências: `combat`, `roll`, `progression`, `sheet`, `build`, `martial` → `trait` (pedem
contribuições). `trait/plugins` → só `trait/plugin` + regras puras (`SheetRules`, `RollRules`, enums). As
implementações de `TraitPort` ficam no módulo que tem o efeito (`combat/service/CombatTraitPort`,
`sheet/service/SheetTraitPort`), então não há ciclo.

---

## 4. Arquitetura

### 4.1 Contrato `TraitPlugin`

```java
public interface TraitPlugin {
    /** = TraitDefinition.key = CharacterTrait.traitKey. UPPER_SNAKE sem acento, ex.: "OSSAGEM". */
    String key();

    /** AUTO = tudo automático; PARTIAL = parte fica com o Mestre (descrita em note()). */
    Coverage coverage();
    /** Uma linha para a ficha: "Automático: … · Mestre: …". */
    String note();

    /** Efeitos (sem os pontos) de outros traços que este concede. Físico Perfeito. */
    default Set<String> grants() { return Set.of(); }

    /** Números fixos da ficha, sem situação: carga, movimento, faixas, PA, Repouso, espaços... */
    default void mods(TraitMods.Builder m, SheetView s) {}

    /** Contribuição numa rolagem ou cálculo do motor (situacional). */
    default void modify(Query q, Contribution out) {}

    /** Reação a um evento do motor. Efeitos só via c.port(). */
    default void on(TraitEvent ev, EventCtx c) {}

    /** Botões/opções disponíveis agora (o servidor valida o uso contra esta lista). */
    default List<TraitAction> actions(ActionCtx c) { return List.of(); }
    default void use(String actionId, UseCtx c) {}
}
```

Peças de apoio (records, todas em `trait/plugin`):

- **`TraitMods`** — valor imutável somado de todos os plugins da ficha. Campos (só os que algum traço base usa):
  `carryFactor` (×2, ×0,5), `moveMeters` (±1,5), `weightModBonus`, `physicalBandShift`, `mentalBandShift`,
  `paPerTurn`, `techniqueSpDiscount`, `breatheBonusSp`, `restDieSteps`, `restQualitySteps`, `restQualityMin`
  (Tratado), `restFullHp`, `extraFatigueRecovery`, `ignoresHeavy`, `noAdrenaline`, `ambidextrous`,
  `noLimiter` (conjunto de FOR/DES/CON/HP/SP), `techniqueSlotsBonus` (máximo, não soma), `notebookSlots`,
  `forgeSlots`, `forgeCostFactor`, `spFloor` (débito de SP), `noNonBombCollateral`, `fullRepeatDose`.
  Campo novo só quando um traço precisar (YAGNI).
- **`Query`** — `{kind, role, self, other, encounter?, sheet}`. `kind` ∈ `INITIATIVE, ATTACK_HIT, ATTACK_DAMAGE,
  REACTION (ReactionType), WILL (causa: HP|SP|PQ|EXAUSTAO|OUTRA), ATTRIBUTE_TEST (Attribute), ESCAPE (AGARRADO|
  IMOBILIZADO), RESIST_EFFECT (nome do Efeito), INCOMING_DAMAGE (tipo BLUNT|CUTTING|PIERCING|ENV, bruto, crítico),
  OPENS_WOUND, SP_COST, PA_COST (CombatAction), ADRENALINE_GAIN, CONDITION_BLOCK (chave), BEFORE_KNOCKOUT (causa)`.
  `role` ∈ `SELF` (dono do traço é quem rola/age), `TARGET` (dono é o alvo), `ALLY`/`ENEMY` (dono é terceiro no
  encontro — "aura"). Contexto inclui fração de HP, patamar de Adrenalina, rodada, se é técnica/básico/arma, tipo de
  dano, condições, e o estado do traço (§4.4).
- **`Contribution`** — `part(label, value)` (vira `RollPart` nomeado "Traço: X"), `advantage(±1)`,
  `diceFactor` (dados de dano ×2 sem crítico), `damageFactor` (½), `reduction` (RD), `spDelta`, `paOverride`,
  `cancel()` (bloqueia condição, nega Ferida, intercepta desmaio). Só o núcleo aplica.
- **`TraitEvent`** — `COMBAT_START, TURN_START, TURN_END, ROUND_END, COMBAT_END, HIT, MISS, GOT_HIT, DEFEND_SUCCESS,
  DODGE_SUCCESS, DODGE_FAIL, COUNTER_SUCCESS, WOUND_OPENED, HP_THRESHOLD, CONDITION_APPLIED, REST, TRAINING_GAIN,
  FIGHT_RECORDED, BUILD_SUBMITTED, BOMB_CYCLE_DONE`. Os de combate reusam as strings de `MartialService.fire`
  (`HIT`, `GOT_HIT`, `DEFEND_SUCCESS`, … — já disparadas em `AttackService:804-1072`, `CombatService:1588,1630`).
- **`TraitAction`** — `{id, label, kind BUTTON|ATTACK_OPTION, pa, sp, uses{left,max,per TURN|ROUND|COMBAT|REST|
  ONCE|null}, target NONE|ALLY|ENEMY|ANY, options[{id,label}], maxQuantity, available, reason, masterOnly}`.

### 4.2 Descoberta e consulta (`TraitRegistry`)

```java
@Component
public class TraitRegistry {
    TraitRegistry(List<TraitPlugin> plugins)              // Spring injeta todos; chave duplicada → falha no boot
    Optional<TraitPlugin> find(String key)
    List<TraitPlugin> of(CharacterSheet s)                 // chaves da ficha ∪ grants (1 nível), sem repetir, ordem por chave
    TraitMods mods(CharacterSheet s)
    Contribution modify(Query q, Collection<Owner> owners) // owners = self (+ alvo + demais participantes em combate)
    void fire(TraitEvent ev, EventCtx c)
}
```

- Ordem estável por chave (parcelas sempre na mesma ordem na rolagem).
- Exceção num plugin não derruba a ação: registra `log.error` + evento GM "Traço X falhou" e segue sem a contribuição
  (efeito de traço não pode bloquear o combate). Decisão minha.
- Em combate, `modify` é chamado para o dono que age (`SELF`), para o alvo (`TARGET`) e para os demais participantes
  (`ALLY`/`ENEMY` pelo `team`). Encontros têm poucos participantes; custo irrelevante.

### 4.3 Pontos de encaixe reais (onde o núcleo chama)

| Encaixe | Onde (hoje) | O que o núcleo faz |
|---|---|---|
| Iniciativa | `CombatService.rollInitiative:393` (`CombatRules.initiativeBonus`) | `modify(INITIATIVE)`: parcela e "conta como treinado" (`Contribution.flag`) |
| Acerto/dano do ataque | `AttackService.calcFor:2373` → novo `withTraits(c, …)` ao lado de `withAdrenaline:2387` | `ATTACK_HIT`/`ATTACK_DAMAGE`/`SP_COST` do atacante e auras |
| Custo de SP | `VitalRules.adjustSp:47` (único ponto, chamado em `withAdrenaline`) | ganha `traitDiscount`: `max(1, custo − Fluxo − descontos)`, depois ×2 da Dissociação |
| Reação | `AttackService.reactionBoost:2217` / `reactionRoll:1968`, `lateCounter:2038` | `REACTION` do defensor (SELF) e do atacante (TARGET) |
| Dano recebido / Ferida | `AttackService.afterProtection:1226`, `woundsByType:1267`; ambiente em `VitalService.environmentStart` | `INCOMING_DAMAGE` (RD/½), `OPENS_WOUND` (cancel) |
| Resistir a Efeito | `AttackService.resists:1744/1750` | `RESIST_EFFECT` (parcela/vantagem) |
| Escapar de agarre | `CombatService.escape:1219` / `contest:1269` | `ESCAPE` do preso (SELF) e do que agarra (TARGET) |
| Vontade / teste de atributo | `VitalService.test:183`, `attributeTest:518` | `WILL`/`ATTRIBUTE_TEST`; auras de aliados |
| Desmaio | `VitalService.applyHp:218 / applySp:295 / applyKp:347`, onde aplica `INCONSCIENTE` | `BEFORE_KNOCKOUT` (cancel = Transe) |
| Adrenalina | `VitalService.onTurnStart:493` (`setAdrenaline(+2)`), `setAdrenaline:389` | `ADRENALINE_GAIN`; `mods.noAdrenaline` trava em 0 |
| Condição aplicada | `VitalService.addCondition:135` | `CONDITION_BLOCK` (cancel) e evento `CONDITION_APPLIED` |
| Custo de PA | `CombatService.act:511` (perto de `:545`), `AttackService.declare:224` | `PA_COST` (com uso por turno no estado) |
| Turno/rodada/combate | `CombatService.beginTurn:1475`, `endTurn:1413`, `endRound:1465`, `start:410`, `end:1623` | `TURN_START` (antes do sangramento em `VitalService.onTurnStart`), `TURN_END`, `ROUND_END`, `COMBAT_START/END` |
| PA por turno | `CombatRules.rechargePa:51` em `beginTurn` | `mods.paPerTurn` |
| Respirar | `CombatService.act` `BREATHE:683` (`CombatRules.breatheRecovery`) | `mods.breatheBonusSp` |
| Movimento | `CombatService.act` `MOVE:690` (`CombatRules.moveDistance(n, dex, base)`) | `base += mods.moveMeters` |
| Eventos de golpe | `MartialService.fire:242` (barramento já usado por contadores de arte) | primeira linha de `fire` chama `traits.fire(...)`; eventos novos (`DODGE_FAIL`, `WOUND_OPENED`, `HP_THRESHOLD`) disparados nos mesmos lugares |
| Carga | `SheetRules.carryKg(CharacterSheet):136` e `CharacterSheetService:1077-1080` | `×mods.carryFactor` (a regra pura recebe o fator) |
| Faixas de Desgaste | 7 chamadas de `SheetRules.fatigueBand(points)` | `fatigueBand(points − shift)`; helper único que lê `mods` |
| Limitadores | `SheetRules.attributeLimiter:49`/`statusLimiter:64` e quem os chama (derivados da ficha, `TrainingService.beyondLimiter:369`, `ProgressionService.limiters:368`) | `mods.noLimiter` |
| Repouso | `TrainingService.rest:271` (`restDie`, qualidade, recuperação) | `restDieSteps`, `restQualitySteps/Min`, `restFullHp`, `extraFatigueRecovery`; evento `REST` |
| Treino | `TrainingService.train:179` (atributo/recurso, `TECHNIQUE`, `GRADUATION`) | evento `TRAINING_GAIN` com `gain` mutável (antes de salvar a `TrainingEntry`) |
| Luta fechada | `ProgressionService.recordFight:115` | evento `FIGHT_RECORDED` (PS extras) |
| Envio da Construção | `CharacterBuildService.submit` (`:640-660`, onde aplica ganhos e cria `CharacterTrait`) | evento `BUILD_SUBMITTED` com as camadas de `BuildRules` |
| Espaços de técnica | `CharacterTechniqueService:411,556` (`MasteryRules.MAX_ACTIVE/STORED_PER_GRADUATION`) | `+ mods.techniqueSlotsBonus` |
| Caderno/Forja | `MartialNotebookService.MAX_DRAFTS:54`, criação da Forja | `notebookSlots`, `forgeSlots`, `forgeCostFactor` |
| Doses/Colateral | `DoseRules.apply`, `TrainingService.rest` (colaterais) | `noNonBombCollateral`, `fullRepeatDose` |
| Bomba | `BombService` ao concluir Ciclo | evento `BOMB_CYCLE_DONE` |
| Ambidestria | 5 usos de `Dominance.AMBIDEXTROUS` | `|| mods.ambidextrous` |

Cada encaixe entra **na onda do primeiro traço que precisa dele** (§9), com um teste no `*ServiceTest` do núcleo usando
um plugin falso (prova que o núcleo chama; não testa traço).

### 4.4 Estado persistente

Dois mapas `Map<String,Integer>` em jsonb, sem tabela nova. O plugin só vê o seu pedaço (o registry prefixa com a
chave do traço, então dois traços não colidem).

| Escopo | Onde | Exemplos |
|---|---|---|
| Combate (morre com o encontro) | `encounter_participants.trait_state` | Estresse, Cargas, Reserva, Marcas por golpe (`MARCAS:<sourceId>`), Marcha atual, usos por turno/rodada/combate, "provocado por mim: `<participantId>` até o turno N" |
| Ficha (permanente) | `character_traits.state` | Mutações do Receptáculo/Monstrificação, Marcas/Estágio, Limitador já ganho pela Longevidade, usos por Repouso |

- Usos `per TURN/ROUND` são zerados pelo núcleo no `TURN_START`/`ROUND_END` (o registry sabe pelo `uses.per` da
  ação); `per REST` no evento `REST`; `per COMBAT` nasce zerado no participante.
- Efeito temporário **em outro participante** (Provocador, Aura do Lutador, Leitura Profunda) fica no estado do
  **dono** com o id do afetado; o dono responde como aura (`role = ALLY/ENEMY/TARGET`) quando o afetado rola. Para o
  afetado ver o efeito, o plugin também pode aplicar uma condição visível via `TraitPort.addCondition` (chave da
  condição com nota "Traço: Provocador"); a decisão do rótulo/catálogo fica com o implementador (§11).
- Combate: zerar tudo no `COMBAT_END` é automático (o participante é do encontro).

### 4.5 `TraitPort` (efeitos)

Interface em `trait/plugin`; o plugin nunca chama serviço do núcleo.

```java
public interface TraitPort {
    int roll(String expr, String label);                 // RollService.rollInternal
    boolean willTest(Ref who, int nd, String label);     // VitalService.willTest
    boolean attributeTest(Ref who, Attribute a, int nd, String label);
    void hp(Ref who, int delta); void sp(Ref who, int delta); void kp(Ref who, int delta);   // VitalService.apply*
    void closeWound(Ref who); void openWounds(Ref who, int n);
    void addCondition(Ref who, String key, ConditionExpiry exp, Integer turns, String note);
    void removeCondition(Ref who, String key);
    void adrenaline(Ref who, int delta); void paNext(Ref who, int delta); void pa(Ref who, int delta);
    void physicalFatigue(int delta); void mentalFatigue(int delta);   // dono, fora/fim de combate
    void pendingOvercome(int ps); void adjustLimiter(String field, int delta); void masteryPoints(UUID techId, int n);
    void weightKg(double delta);
    void tempHp(Ref who, int value);                     // onda 4
    void attribute(Attribute a, int delta); void maxResource(String hpSpKp, int delta);   // permanentes (VT do Estágio)
    List<Ref> allies(); List<Ref> enemies();
    void log(String text);                                // CombatEvent ACTION ou sheet_activity_logs
}
```

Duas implementações: `CombatTraitPort` (com encontro) e `SheetTraitPort` (fora de combate; métodos de combate lançam
`IllegalStateException`). Tudo passa pelos serviços existentes, então `VitalService` continua sendo o único caminho de
HP/SP/PQ (AGENTS §23) e as rolagens continuam no servidor e no histórico.

### 4.6 Ativação (botões)

- **Combate:** `CombatAction.TRAIT` em `POST /encounters/{eid}/actions` com
  `CombatActionRequest {action: "TRAIT", traitKey, traitAction, targetParticipantId?, option?}`. Reusa a autorização,
  o gasto de PA/SP (`CombatService.spend:1301`), o log e o aviso WS `combat` de `act()`.
- **Opção de ataque** (`kind = ATTACK_OPTION`): `CreateAttackRequest.traitOptions: List<String>`
  (`"GLUTAO.RESERVA"`, `"NASCIDO_DOS_TROVOES.DESCARREGAR:3"`); o plugin lê em `modify(ATTACK_DAMAGE)`/`on(HIT)`.
- **Fora de combate:** `POST /character-sheets/{sid}/traits/{characterTraitId}/use {action, option?}` (dono ou Mestre;
  `masterOnly` só Mestre; NPC: dono do NPC). Publica `SheetUpdateMessage` como as demais mutações de ficha.
- Validação sempre no servidor: a ação precisa estar em `actions(ctx)` com `available = true`; custos, usos e opções
  vêm do plugin, nunca do cliente. Indisponível → 400 com `reason`.

### 4.7 Contrato com o front

`CharacterTraitResponse` e cada participante do `EncounterResponse` ganham:

```json
{ "id": "…", "traitKey": "REGENTE_INTERNO", "name": "Regente Interno", "rarity": "EPIC",
  "coverage": "AUTO | PARTIAL | TEXT",
  "note": "Automático: Marcha e −1 SP nas técnicas · Mestre: 'golpes que fecham a distância'",
  "counters": [{ "key": "ESTRESSE", "label": "Estresse", "value": 3, "max": 6 }],
  "actions": [{ "id": "MARCHA", "label": "Marcha", "kind": "BUTTON", "pa": 0, "sp": 0,
                "uses": { "left": 1, "max": 1, "per": "TURN" }, "target": "NONE",
                "options": [{ "id": "POUPAR", "label": "Poupar" }], "available": true, "reason": null } ] }
```

- Sem plugin → `coverage: "TEXT"`, sem `counters`/`actions`.
- Ficha (`CharacterSheetView.TraitItem`): etiqueta "Automático/Parcial/Só texto", `note`, contadores (`.meter`), botões
  `BUTTON` fora de combate. Em combate (`CombatPanel`/`ActionBar`): grupo "Traços" com os `BUTTON` do participante do
  turno; `AttackBuilder`: caixas para `ATTACK_OPTION` (número quando `maxQuantity > 1`).
- As contribuições aparecem sozinhas nas parcelas das rolagens (`RollPart` "Traço: X") e na linha do tempo; não há
  componente novo para isso.
- Visibilidade: a seção `TRAITS` continua filtrando para outros jogadores; o NPC segue `NpcVisibilityRules`.

### 4.8 Identidade: como o traço casa com o plugin

- **Chave estável** `key` (UPPER_SNAKE sem acento, ≤ 40) em `TraitDefinition` (Mongo) e `trait_key` em
  `character_traits` (snapshot na aquisição, como o resto). O plugin declara a mesma chave.
- `scripts/notion_seed.py` gera `key` a partir do nome e guarda um dicionário `KEY_OVERRIDES` para renomeações: se o
  Notion renomear "Ossagem" para "Ossatura", o override mantém `OSSAGEM`. Se esquecerem, o teste de cobertura (§10)
  falha porque o plugin `OSSAGEM` ficou sem traço.
- **Só traços globais (base) têm chave.** Traço de campanha nunca tem `key` (o servidor ignora/zera), mesmo homônimo
  de um base: é do Mestre, então é só texto. Traço de campanha que substitui um global por `(raridade, número)` na
  rolagem (`CatalogService.traitsForCampaign:456`) também é só texto.
- **Snapshot:** o texto da ficha continua congelado (RN-TRAIT-02). A mecânica segue o plugin atual (código não é
  versionado). Ganhos de construção já aplicados não são recalculados.
- **Backfill** (`TraitCatalogSync`, boot, idempotente, só linhas com `trait_key` nulo): (1) `trait_id` aponta para
  traço global com chave → essa chave; (2) `trait_id` nulo (ex.: `NpcSheetMigrator`) → `slug(name)` se for chave
  registrada. Qualquer outro caso fica nulo (texto).
- Pontos que criam `CharacterTrait` passam a copiar a chave: `CharacterBuildService.submit:656`,
  `CharacterSheetService` `ADD_TRAIT:698`, `RandomSheetService`, `NpcSheetMigrator:88`, importação
  `SheetExportService:298` (o `.tatakai.json` leva `traitKey`; o `state` não sai, como Forja/Caderno).

### 4.9 Conflitos e empilhamento

- A "Lei dos Tipos" do livro está marcada "Ainda não utilizada" (`Características e Linhagem`): **tudo soma**.
  Vantagens se compensam e são limitadas por `RollRules.clampAdvantage`.
- O mesmo traço próprio e concedido (ex.: tem Força Anormal e Físico Perfeito) vale **uma vez** (registry sem repetir).
- Tetos escritos no texto ("até RD 5", "máx. +4", "mínimo 1") ficam no plugin. Descontos de SP: o núcleo aplica
  `max(1, …)` uma vez depois de somar todos (Fôlego Superior e Regente Interno dizem que acumulam).
- `techniqueSlotsBonus` usa o **máximo** (Triplo Estilo substitui o +1 do Duplo, como diz o texto).

### 4.10 Concessões, pré-requisitos e variações

- **Traços de traços:** `grants()` (Físico Perfeito concede 31 chaves "sem os pontos"). Como os pontos são dados de
  construção do próprio `CharacterTrait`, concessão nunca aplica `BuildGains`.
- **Conhecimentos, pontos de arte marcial, clã adicional, espaço de Spec:** o sistema não tem esses orçamentos → texto
  (o Mestre registra). Espaço de técnica existe → automático (`techniqueSlotsBonus`).
- **Pré-requisitos** continuam texto (`requirements`/`developmentRequirements`); o Mestre decide, como hoje.
  "Tratar um traço como cumprido" (Talentoso, Receptáculo) é texto. Alguns requisitos citam traços que não existem no
  catálogo novo (Fogo Contido, Instinto Crítico, Treino Sombra): ficam como texto; avisar o usuário.
- **Variações:** o modelo continua aceitando `variations`, mas nenhum dos 93 tem subpasta de variação hoje. Se surgir,
  a variação é texto; mecânica por variação seria um campo `variation` no `state`, decidido quando aparecer.

---

## 5. Catálogo e dados existentes

### 5.1 Conversor (`scripts/notion_seed.py`)

1. `build_traits`: filtrar Divinos para `{"Físico Perfeito"}`; gerar `key` (+ `KEY_OVERRIDES`).
2. Ler a seção **"Pontos"** que hoje escapa: "−30% de Destreza −20% de Inteligência" (Gigantismo), "−30% de Força"
   (Nanismo), "−4 de Carisma" (Gênio Perfeito) → `attributePercent`/`attributeFlat`; "−50% de SP máximo" (Músculos
   Densos) → campo novo `BuildGains.resourcePercent {HP|SP|KP}` aplicado em `BuildRules.resources`. "+1,5 m de
   Movimentação" e "+N pontos de arte"/"+1 Conhecimento"/"Categoria de Altura" não são ganhos de construção (são plugin
   ou texto) e saem como efeito textual.
3. `rollNumber`: numeração alfabética de 1 até o dado (20; 10 no Divino), como hoje. Raridade com **mais** traços que
   o dado deixa os excedentes sem número (9 Comuns, 9 Raros e 3 Épicos: Provocador … Visão Melhorada; Ossagem … Visão
   Periférica; Sem Presença, Treino Sombra Superior, Vontade de Ferro), que saem pela tabela do jogador, por escolha ou
   pelo Mestre (inalterado). Raridade com **menos** traços que o dado (Lendário 11, Divino 1) repete a lista na
   rolagem (§5.4). Físico Perfeito fica com número 1.
4. Regenerar `backend/src/main/resources/catalog/traits.json` (93) e gerar `catalog/traits_retired.json`: lista de
   `{name, rarity}` dos 33 traços que o seeder antigo criou e que saíram (diferença entre o `traits.json` antigo e o novo).

Diferença para o catálogo atual (116): **10 novos** (Olhar Frio, Extensão do Corpo, Compasso Interno, Coração de
Atleta, Memória Muscular Profunda, Morfologia Esguia, Nanismo, Pele Espessa, Receptáculo, Regente Interno), **33
saem** (24 retirados — Precisão, Extensão do Braço, Foco Absoluto, Instinto Crítico, Kasoku, Linhas de Abertura,
Monstruoso, Redirecionamento do Fluxo de Força, Alien, Animal Pré-Histórico, Animatropia, Arrasta-Continentes, Ataques
Múltiplos, Atirador Supremo, Coletor de Almas, Entidade Política, Filho do Sol, Fluxo de Força Reversa, Gênio Total,
Incansável, Médium Supremo, Mestre da Guerra, Replicação de DNA Reversa, Vampirismo — e os 9 Divinos), e os demais
com texto/ganhos alterados.

### 5.2 Bancos já semeados (`TraitCatalogSync`)

Hoje `CatalogSeeder:59` só carrega se não houver globais, então bancos existentes nunca veriam o catálogo novo.
Decisão do usuário: `traits.json` é a fonte dos traços base, **mas nada que outro usuário mudou pode se perder**
(outras instalações podem ter editado traços globais pela tela). `TraitCatalogSync` roda a cada boot, depois do
`CatalogSeeder` (que segue criando tudo num banco vazio):

1. **Casar:** por `key`; sem chave (documento antigo), por nome normalizado (sem acento/caixa) + raridade, **mantendo
   o id** (fichas e construções em andamento apontam para ele).
2. **Decidir se sobrescreve:** cada traço global guarda `seedHash` = SHA-256 do JSON canônico da sua entrada em
   `traits.json` na última sincronização. Se o hash da entrada atual é igual ao `seedHash` guardado, o arquivo não
   mudou e o documento **não é tocado** (edições feitas pela tela depois da sincronização são respeitadas). Se mudou
   (ou o documento é antigo, sem `seedHash`) e algum campo difere, o documento atual é **salvo antes** como JSON na
   coleção Mongo `traitDefinitionBackups` (`{id, traitId, name, backedUpAt, reason: "traits.json <hash curto>",
   document: <TraitDefinition inteiro>}`), e só então sobrescrito (`version + 1`, `key`, `seedHash`). Mongo é o
   lugar persistente mais simples: já é onde o traço vive, sobrevive a deploy de container e não exige DDL.
3. **Novo no arquivo:** inserido com `version = 1`.
4. **Retirado** (sem chave, nome + raridade em `catalog/traits_retired.json`): **não é apagado**. Recebe
   `retired = true` e `rollNumber = null` (com backup antes, pela regra 2). Fica fora de rolagem, pool, escolha e
   listagem do catálogo (`traitsForCampaign` filtra), mas `findTrait(id)` continua achando (fichas e construções
   em andamento seguem válidas).
5. **Global desconhecido** (sem chave e fora das duas listas — criado pela tela): **nunca é apagado nem alterado**;
   só `log.info("Traço global fora do traits.json mantido: {}")`.
6. Depois, o backfill de `trait_key` (§4.8).

Consequências:
- A escrita de traço global pela tela/importação continua como hoje. Editar um traço base pela tela vale até o
  próximo deploy em que a entrada dele mudar no `traits.json`; aí a edição vai para o backup.
- Para restaurar um backup: copiar `document` de `traitDefinitionBackups` e reimportar (`POST /catalog/import`).
  Não há tela para isso (YAGNI).
- **Fichas com traço retirado:** o snapshot fica (texto, ganhos já aplicados), `trait_key` nulo → "Só texto". O
  `TraitItem` busca o catálogo ao abrir; quando não acha (retirado não é listado), mostra "Fora do catálogo". O
  Mestre remove com `REMOVE_TRAIT` se quiser.
- **Fichas com traço alterado:** ganhos de construção não mudam; a mecânica passa a ser a do plugin; o texto exibido
  é o snapshot (o catálogo atual aparece ao expandir, como hoje).
- **Construção em andamento:** como nada é apagado, o traço retirado continua resolvível no envio. A guarda em
  `CharacterBuildService:828` (hoje `ifPresent` silencioso) passa a falhar com 400 "O traço X não existe mais no
  catálogo" só para id realmente ausente.

### 5.4 Rolagem quando a raridade tem menos traços que o dado

Decisão do usuário: o dado continua d20 (d10 no Divino), e a lista **repete** os traços quando a raridade tem menos
traços que o dado, em todas as raridades, para nenhuma rolagem travar.

- **Tabela do catálogo** (`CharacterBuildService.resolveByTable:744`, ramo sem tabela do jogador): `numerados` = traços
  da raridade no catálogo/pool com `rollNumber`, ordenados por número; `N = numerados.size()`. Se `0 < N < lados`,
  o resultado `r` vira `numerados[(r − 1) mod N]` (Lendário: 12 → 1º, 20 → 9º; Divino: qualquer → Físico Perfeito).
  Se `N ≥ lados`, casa por `rollNumber == r`, como hoje. Pool com traços excluídos pelo Mestre também cai na repetição
  quando sobram menos que o dado.
- **Lendário 20** (`resolveByTable`: pendência "reposição X") deixa de existir: era o "X" da tabela antiga. Decisão
  minha.
- **Tabela do jogador** (`setTraitTable:314`): continua exigindo exatamente `lados` entradas; se o pool da raridade tem
  menos traços que o dado, **repetição é permitida**, desde que todo traço do pool da raridade apareça ao menos uma
  vez. Com pool ≥ lados, continuam distintos (hoje). Decisão minha.
- **Traço repetido** (já está em outro slot): continua virando escolha pendente do jogador/Mestre, como hoje. Se não
  sobrar nenhum traço daquela raridade fora dos slots, a nota passa a ser "Não há mais traços Lendários disponíveis: o
  Mestre escolhe outro traço" (o Mestre já resolve com qualquer traço do catálogo em `resolveTraitSlot:355`). Decisão
  minha.
- O Divino gratuito (d10) cai sempre em Físico Perfeito pela repetição; nada muda no fluxo.

### 5.3 DDL

| Mudança | Banco |
|---|---|
| `character_traits.trait_key varchar(40)` (nulo) | Postgres |
| `character_traits.state jsonb default '{}'` | Postgres |
| `encounter_participants.trait_state jsonb default '{}'` | Postgres |
| `encounter_participants.temp_hp integer not null default 0` (onda 4) | Postgres |
| `traitDefinitions.key`, `seedHash`, `retired` | Mongo (sem migração; o sync preenche) |
| coleção `traitDefinitionBackups` | Mongo (criada no primeiro backup) |
| `BuildGains.resourcePercent` | jsonb/Mongo embutido (sem DDL) |

Atualizar `schema.sql` e regenerar `db/upgrade.sql` com `scripts/gen_upgrade_sql.py` (aplicado no boot pelo
`SchemaUpgradeConfig`). Nenhum enum persistido ganha valor (`CombatAction` não é persistido), então não há CHECK novo.

---

## 6. Os 93 traços

Legenda de encaixe: **G** ganhos de construção (dado, já funciona) · **M** `mods` (número fixo da ficha) ·
**Q** `modify` (rolagem/cálculo, com o `kind`) · **E** evento · **B** botão/opção (§4.6) · **T** texto para o Mestre.
"Falta" = o que o sistema não tem e faz a parte virar texto ou suposição. Onda = §9.

### 6.1 Comuns (29)

| Traço | Automático | Botão | Texto (Mestre) | Encaixe | Falta | Onda |
|---|---|---|---|---|---|---|
| Acrobata | ganhos | — | vantagem em DES de acrobacia | G | teste por perícia | 0 |
| Alta Estamina | Respirar +2 SP | — | — | G, M `breatheBonusSp` | — | 1 |
| Altura Superior | ganhos | — | faixa de altura 1,81–1,99 m | G | altura não é validada | 0 |
| Arrancada Explosiva | +2 na iniciativa e mod. DES inteiro | — | — | G, Q `INITIATIVE` | — | 1 |
| Audição Melhorada | ganhos | — | percepção auditiva | G | percepção | 0 |
| Braços Longos | — | Grandes Braços (1 PA, até o fim do turno, registra) | alcance +1 | G, B | grade/alcance | 2 |
| Corpo Equilibrado | ganhos (só pontos) | — | — | G | — | 0 |
| Elasticidade Mediana | +2 para escapar de Agarrado/Imobilizado | — | — | G, Q `ESCAPE` | — | 1 |
| Empatia Nata | ganhos | — | leitura de gente | G | teste social | 0 |
| Força de Vontade | vantagem em todo Teste de Vontade | — | — | G, Q `WILL` | — | 1 |
| Força Elevada | ganhos (só pontos) | — | — | G | — | 0 |
| Inteligência Elevada | ganhos (só pontos) | — | — | G | — | 0 |
| Mãos Rápidas | 1×/turno Sacar/Recarregar/Engatilhar a 0 PA | — | pegar objeto | G, Q `PA_COST` | — | 2 |
| Memória Fotográfica | ganhos | — | Estudo com Material +1 | G | pontos de estudo | 0 |
| Olfato Melhorado | ganhos | — | percepção olfativa | G | percepção | 0 |
| Olhar Frio | ganhos | — | Fintar contra ele: desvantagem e −2 | G | ação Fintar | 0 |
| Pernas Longas | ganhos | — | chutes com alcance Médio | G | grade/alcance | 0 |
| Pés Firmes | +2 para resistir a Derrubar, Empurrar, Quebrar Base | — | — | G, Q `RESIST_EFFECT` | — | 1 |
| Pescoço Grosso | ganhos (só pontos) | — | — | G | — | 0 |
| Presença Imponente | início do combate: inimigos testam Vontade ND 10+mod CAR; falha = sem Adrenalina no 1º turno | — | "que veja o lutador"; +2 intimidar fora de combate | G, E `COMBAT_START`, Q `ADRENALINE_GAIN` (aura) | visão | 2 |
| Provocador | Vontade do alvo e −2 no acerto contra quem não é o portador até o fim do próximo turno do alvo | Provocar (1 PA, alvo inimigo) | "que possa ouvi-lo" | G, B, Q `ATTACK_HIT` (aura) | — | 2 |
| Resistência Corporal | faixas de Desgaste Físico +1 | — | — | G, M `physicalBandShift` | — | 1 |
| Resistência Mental | faixas de Desgaste Mental +1 | — | — | G, M `mentalBandShift` | — | 1 |
| Sedutor | ganhos | — | +2 CAR para seduzir/persuadir | G | teste social | 0 |
| Sono Profundo | Repouso −1 Desgaste extra (no maior; empate = Físico) | — | — | G, M `extraFatigueRecovery` | — | 1 |
| Talentoso | ganhos | — | tratar um Comum como cumprido (1×) | G | requisitos são texto | 0 |
| Tolerância a Dor | ignora Vontade e Vulnerável do golpe nos Genitais | — | localizados improvisados "pela dor" | G, Q `CONDITION_BLOCK`/`WILL` no efeito localizado | — | 2 |
| Velocidade Elevada | +1,5 m de Movimentação | — | — | G, M `moveMeters` | — | 1 |
| Visão Melhorada | ganhos | — | visão a distância | G | percepção | 0 |

### 6.2 Raros (29)

| Traço | Automático | Botão | Texto (Mestre) | Encaixe | Falta | Onda |
|---|---|---|---|---|---|---|
| Adrenalina Explosiva | +1 Adrenalina no início de cada turno | — | — | G, Q `ADRENALINE_GAIN` | — | 1 |
| Ambidestro | ambidestria (Dominância) | — | — | G, M `ambidextrous` | — | 1 |
| Charlatão | ganhos | — | vantagem em lábia/blefe | G | teste social | 0 |
| Conhecimentos Gerais | ganhos | — | nível +1 em conhecimento; +1 Conhecimento Básico | G | Conhecimentos | 0 |
| Criatividade | Forja custa 2× Complexidade | — | Desconstrução +2; Vício com 1 sparring | G, M `forgeCostFactor` | Desconstrução | 1 |
| Elasticidade Superior | vantagem para resistir/escapar de chave e torção | — | quando a técnica não marca "chave" | G, Q `RESIST_EFFECT`/`ESCAPE` | marca "chave/torção" nos Efeitos | 2 |
| Estilo Básico | treino de técnica/base/graduação +1 | — | +1 maestria por golpe usado em luta Real/Letal; +1 ponto de arte | G, E `TRAINING_GAIN` | luta fechada não sabe os golpes usados; orçamento de arte | 3 |
| Estressado | +1 Estresse no fim da rodada (máx. 6); +1 por 2 pontos nas rolagens de DES (acerto, reações, iniciativa) | — | — | G, E `ROUND_END`, Q `ATTACK_HIT`/`REACTION`/`INITIATIVE` | — | 2 |
| Extensão do Corpo | Carga da arma −2 no Gasto de Uso; falha crítica não solta a arma | — | desarmar com desvantagem | G, Q `SP_COST` (técnica armada), Q na falha crítica armada | ação Desarmar | 2 |
| Fibra Rápida | 1×/turno Ação Menor ofensiva custa 1 PA | — | — | G, Q `PA_COST` | — | 2 |
| Fôlego Superior | técnicas −1 SP (mín. 1) | — | — | G, M `techniqueSpDiscount` | — | 1 |
| Força Anormal | carga ×2; ignora a propriedade Pesada | — | — | G, M `carryFactor`, `ignoresHeavy` | — | 1 |
| Genética Única | treino de FOR/DES/CON +1 | — | — | G, E `TRAINING_GAIN` | — | 3 |
| Instinto Selvagem | +1 nas Esquivas; vantagem nelas no Fluxo ou acima | — | — | G, Q `REACTION` | — | 1 |
| Intuição de Fraquezas | Leitura Profunda: INT ND 18; sucesso = vantagem no acerto e reações contra o alvo até o fim | Leitura Profunda (2 PA, 1×/combate, alvo) | +2 em Analisar | G, B, Q `ATTACK_HIT`/`REACTION` | ação Analisar | 2 |
| Líder Nato | próxima rolagem do aliado +mod CAR (1..4) até o fim do próximo turno dele | Comando (1 PA, 1×/rodada, alvo aliado) | "que possa ouvi-lo" | G, B, Q (aura, qualquer rolagem do aliado, consome) | — | 2 |
| Longevidade | +5 no Limitador escolhido (até +15 cada) | Fim do mês (Mestre, opção FOR/DES/CON/HP/SP) | envelhecimento | G, B ficha, `TraitPort.adjustLimiter` | calendário | 3 |
| Mandíbula de Ferro | crítico em Queixo/Têmpora não Atordoa; Queixo sem margem ampliada nem PQ dobrada; 1×/rodada −1 PQ perdido em Ponto de Nocaute | — | — | G, Q `CONDITION_BLOCK`, Q em `VitalRules.kpLoss`/`headImpactAndPower` | — | 2 |
| Mentalmente Estável | vantagem em Vontade; +2 em testes de Mental | — | — | G, Q `WILL`/`ATTRIBUTE_TEST` | — | 1 |
| Mente Compartimentada | guarda a condição até o fim do combate; no fim +2 (Vulnerável) ou +1 Desgaste Mental; bloqueado em Exaurido/Colapso | Guardar condição (Livre, 2×/combate, aparece com a condição ativa) | — | G, B, Q `CONDITION_BLOCK`, E `COMBAT_END` | — | 2 |
| Ossagem | RD 1 contra contundente; Defender golpe desarmado = atacante sofre mod CON | — | — | G, Q `INCOMING_DAMAGE`, E `DEFEND_SUCCESS` | — | 1 (RD) / 2 |
| Passo Leve | +1,5 m de Movimentação | — | sem Ataque de Oportunidade; 1,5 m após Esquiva | G, M `moveMeters` | grade/AdO | 1 |
| Presença Serena | aliados usam mod CAR do portador na Vontade (se maior) e +2; 1×/combate rerrola a Vontade de queda de um aliado (automático na 1ª falha) | — | "até 3 m" | G, Q `WILL` (aura), Q `BEFORE_KNOCKOUT` | distância | 2 |
| Recuperação Rápida | dado do Repouso +1 passo | — | — | G, M `restDieSteps` | — | 1 |
| Reflexos de Autodefesa | vantagem em Contra-Ataques (diretos e tardios) | — | reações contra AdO | G, Q `REACTION` | AdO | 1 |
| Resistência a Fome | qualidade do Repouso +1 grau até Confortável | — | Fome sem Desgaste | G, M `restQualitySteps` | Alimentação | 1 |
| Resistência Ambiental | metade do dano de Queimando/Congelando/Envenenado | — | temperaturas; duração de venenos/drogas | G, Q `INCOMING_DAMAGE` (ENV) | duração de droga | 2 |
| Sangue Espesso | fecha 1 Ferida no início do turno, antes do sangramento | — | — | G, E `TURN_START` | — | 2 |
| Visão Periférica | atacante Furtivo não ganha vantagem nem impõe desvantagem | — | Desvio Cruzado | G, Q `ATTACK_HIT`/`REACTION` (TARGET) | adjacência | 2 |

### 6.3 Épicos (23)

| Traço | Automático | Botão | Texto (Mestre) | Encaixe | Falta | Onda |
|---|---|---|---|---|---|---|
| Acúmulo de Estresse | +1 Estresse/rodada (+2 se sofreu dano), máx. 6, +1 dano por ponto; Romper: dados em dobro no 1º acerto do próximo turno, depois Estresse 0 e Desorientado | Romper (Livre, com 6) | — | G, E `ROUND_END`/`GOT_HIT`/`TURN_END`, Q `ATTACK_DAMAGE`, B | — | 2 |
| Agarrão Supremo | quem foge do agarre dele precisa antes de FOR ND 14+mod FOR | Espremer (Menor ofensiva 2 PA, alvo Agarrado/Imobilizado por ele): 1d6+mod FOR | — | G, Q `ESCAPE` (TARGET), B | — | 2 |
| Compasso Interno | após acertar técnica, 2ª técnica de outra família como Menor ofensiva (2 PA) com +2, 1×/turno; Sequência criada por ele: 2º acerto com dano integral | — | Sequência Improvisada (Forja) | G, Q `PA_COST`/`ATTACK_HIT`, Q em `AttackService.sequenceHit:1543` | — | 2 |
| Cópia Básica | — | — | toda a Cópia (Mestre registra com "técnica avulsa", §24b) | G | cópia de técnica | 0 |
| Coração de Atleta | SP pode ir a −(SP máx/4 + mod CON), sem Vontade de exaustão; no limite cai; fim do combate +1 Desgaste/5 de débito, SP 0 | Respiração entre Golpes (Menor 2 PA, 1×/turno, metade) | — | G, M `spFloor`, E `COMBAT_END`, B | — | 2 |
| Corpo do Combatente | da 3ª rodada, cada acerto sofrido dá RD 1 contra aquele tipo (até 5; no 5 +1 PS); cada 2 rodadas terminadas em Estado Crítico +1 PS pendente | — | — | G, E `GOT_HIT`/`ROUND_END`, Q `INCOMING_DAMAGE`, `pendingOvercome` | — | 2 |
| Deslocamento Auto-controlado | — | Desmontar: escapa de Agarrado (Livre, 2 SP) ou Imobilizado (Menor, 4 SP), 1×/turno, não contra estrangulamento | chave/torção metade do dano e sem Membro Inútil; alcance +1 | G, B | marca "chave"; grade | 2 |
| Duplo Estilo | +1 espaço de técnica por graduação | — | +3 pontos de arte | G, M `techniqueSlotsBonus` | orçamento de arte | 1 |
| Equilíbrio Superior | vantagem para resistir Derrubar/Empurrar/Quebrar Base/projeção; vantagem na Vontade por PQ; 1×/turno +mod Peso no dano ao acertar | — | terreno instável | G, Q `RESIST_EFFECT`/`WILL`/`ATTACK_DAMAGE` | — | 1 / 2 |
| Espírito de Luta | dano +1/+2/+4/+6 conforme o HP; na 1ª vez em 1/2, 1/4, 1/8: inimigos testam Vontade e sofrem −1/−2/−3 no acerto contra ele | — | "até 10 m" | G, Q `ATTACK_DAMAGE`, E `HP_THRESHOLD`, Q `ATTACK_HIT` (aura TARGET) | distância | 1 / 2 |
| Gigantismo | carga ×2, ignora Pesada, +1 mod Peso, −1,5 m; −30% DES/−20% INT (conversor) | — | altura 2,00–2,40 m | G, M | — | 0 / 1 |
| Glutão | Reserva = mod Peso no início; gastar no acerto: +3 dano e +1 SP (até 2/turno); fim: 0,2 kg por ponto | Reserva (opção de ataque) | Alimentação dobrada; Fome Constante | G, E `COMBAT_START/END`, B `ATTACK_OPTION`, Q `ATTACK_DAMAGE` | Alimentação | 2 |
| Lutador Sonâmbulo | Transe ao cair (1º sem teste; depois Vontade ND 16 +2), recupera PQ/SP/HP, 4/2 rodadas, depois Inconsciente | — | Arte do Sonho (arte extra, SP metade) | G, Q `BEFORE_KNOCKOUT`, E | segunda arte só em transe | 4 |
| Memória Muscular Profunda | Marcas por golpe (+acerto, −SP, +dano), −1 no erro; fim de encontro Real/Letal: até 2 técnicas com 3 Marcas +1 maestria; treino do mesmo alvo 3 dias seguidos +1 | — | — | G, E `HIT`/`MISS`/`COMBAT_END`/`TRAINING_GAIN`, Q | — | 2 / 3 |
| Morfologia Esguia | Esquiva falha por ≤3: −50% do dano; 4–7: −25% (não na falha crítica) | — | Dança de Distância; Ataque que Finta; Ectomorfo (requisito) | G, Q `INCOMING_DAMAGE` (margem da Esquiva) | grade; Fintar | 2 |
| Músculos Densos | Limitador de FOR += FOR dada pelos traços na Construção; −50% SP máx. (conversor) | — | adquirido em campanha | G, E `BUILD_SUBMITTED` | — | 3 |
| Nanismo | carga ×0,5; +2 nas Esquivas contra categoria de altura maior; −2 no mod Peso nos danos de Derrubada/Montinho/projeção; −30% FOR (conversor) | — | Passar por Baixo; Desproporção | G, M, Q `REACTION`/`ATTACK_DAMAGE` | Desproporção | 1 / 2 |
| Pele Espessa | RD 3+mod CON contra cortante; cortante/perfurante só abre Ferida se crítico ou bruto > 3+mod CON | — | Fio Cego (desgaste da arma; garra) | G, Q `INCOMING_DAMAGE`/`OPENS_WOUND` | dano numérico de arma | 2 |
| Receptáculo | escolha de Mutação ao concluir Ciclo (limite mod CON+1); efeitos com encaixe pronto (Tolerância, Músculo Hormonal, Coração Redundante, Pressão Útil, Plaquetas Ativas) | Escolher Mutação (ficha, pendente após `BOMB_CYCLE_DONE`) | demais Mutações; Melhorias Corporais; Corpo Adaptável | G, E `BOMB_CYCLE_DONE`, B, Q | Melhorias Corporais | 3 |
| Regente Interno | efeitos da Marcha escolhida; técnicas −1 SP | Marcha (Livre, início do turno, 6 opções) | "golpes que fecham a distância"; Analisar/Fintar | G, B, Q, M `techniqueSpDiscount`, E `TURN_START` | grade | 2 |
| Sem Presença | 2 rodadas sem atacar nem ser atacado → Furtivo no próximo turno; desvantagem em testes de CAR | — | furtividade fora de combate; começar Furtivo | G, E `ROUND_END`/`TURN_START`, Q `ATTRIBUTE_TEST` | — | 2 |
| Treino Sombra Superior | — | Sessão contra Rival (ficha): +1 Leitura (máx. 3) | sessão de sombra, PS, Contramedida | G, B | sessão de sombra | 3 |
| Vontade de Ferro | fim de luta Real/Letal: +1 PS (Marco) + PS por Talento | — | Aprender com Falhas | G, E `FIGHT_RECORDED` | Desconstrução | 3 |

### 6.4 Lendários (11)

| Traço | Automático | Botão | Texto (Mestre) | Encaixe | Falta | Onda |
|---|---|---|---|---|---|---|
| Biologia Super-Avançada | imune a Colateral de consumível que não é Bomba; Dose repetida com efeito integral; +2 Mutações do Receptáculo | — | Melhoria Integrada, Sobrecarga, Bomba Integrada | G, M `noNonBombCollateral`, `fullRepeatDose` | Melhorias Corporais | 3 |
| Biologia Vampírica | Beber: 1d8+mod CON HP ou +2 FOR (parcela nas rolagens de FOR, máx. +10); Absorver: +2 HP quando golpe desarmado abre Ferida (1×/turno) | Beber (Menor ofensiva 2 PA, alvo Agarrado/Imobilizado com Ferida; mod CON+1 por combate) | Fixar; Hemofagia | G, B, E `WOUND_OPENED`, Q | atributo temporário (vira parcela) | 2 |
| Decisivo | +1 PA por turno; acerto no próprio turno +1 PA (até 2) | Golpe Simultâneo (próxima Ação Maior de ataque permite um 2º ataque a 0 PA; 2ª reação com desvantagem) | quais membros; restrições | G, M `paPerTurn`, E `HIT`, B, Q `PA_COST`/`REACTION` | — | 1 / 2 |
| DNA Assimilasse | — | — | Coleta, Genoteca, Expressão, Maturação | G | concessão temporária de traço | 4 |
| Gene Ancestral | ganhos | — | clã adicional | G | clã extra na ficha | 0 |
| Gênio Perfeito | Caderno 3+mod INT; 2 Forjas; criações sem Esboço | — | tetos de Arte Perdida; Escola Própria; didática; Estudo ×2; Mente Distante; −4 CAR (conversor) | G, M `notebookSlots`/`forgeSlots`, E na conclusão da Forja | Estudo; teste social | 1 / 3 |
| Monstrificação | — | — | Forma Monstro, Mutação Dirigida, Estágios (contadores de Marcas/Estágio na ficha) | G | HP temporário, atributo temporário | 4 |
| Nascido dos Trovões | Cargas (máx. 2+mod CON); Descarregar: +Nd6 e, com 3+, CON ND 12+N ou Desorientado | Carregar (Menor, 2 SP, 1×/turno); Descarregar (opção de ataque, quantidade) | dano elétrico recebido (+2 Cargas, Pele Isolante); início do turno com alvo agarrado | G, B, E, Q `ATTACK_DAMAGE` | tipo de dano elétrico | 2 |
| Regeneração Sobre-humana | início do turno: 1d4/1d6/1d8 + mod CON de HP por 3 SP e fecha 1 Ferida; Repouso recupera todo o HP | Suspender/retomar (Livre) | Membro Inútil em 2 semanas | G, E `TURN_START`, M `restFullHp`, B | — | 1 / 2 |
| Triplo Estilo | +2 espaços de técnica por graduação | — | técnicas de outra arte nesses espaços; +6 pontos de arte | G, M `techniqueSlotsBonus` | orçamento de arte | 1 |
| Vínculo Psicomuscular | Desinibição: dano/competições +mod MEN (×2 em Histeria), acerto em Ruptura, degrau de dano; custo SP/Feridas no fim do turno (metade em Estado Crítico); escapar de agarre sem teste em Histeria+; Corpo Comandado "Fique de pé" e "Não caia" | Nível (Livre, início do turno, 0–3); Corpo Comandado (Livre, 1×/rodada, 3 SP ou 1 SP) | "Se mova membro", "Não sinta"; tendão rompido no 1 natural (aviso) | G, B, Q, E `TURN_END`/`COMBAT_END` | Membro Inútil/dor sem mecânica | 2 |

### 6.5 Divino (1)

| Traço | Automático | Botão | Texto (Mestre) | Encaixe | Falta | Onda |
|---|---|---|---|---|---|---|
| Físico Perfeito | concede os efeitos de 31 traços (`grants`); sem Limitador de FOR/DES/CON/HP/SP; todo Repouso é Tratado; treino de FOR/DES/CON/HP/SP ×2 (+1 em FOR/DES/CON), pescoço ×2, sem Desgaste da Sobrecarga; fim de luta Real/Letal +2 PS; sem Adrenalina; Biomecânica: Sobra/3 em Ajustes | Ajustes (opção de ataque: ordem de preferência Potência/Fluidez/Desequilíbrio) | Membro Inútil 1 semana; Desconstrução Superior; Tipo Corporal Perfeito (peso/índices); PS só em físicos; "Domínio Físico: ??????" | G, `grants`, M `noLimiter`/`restQualityMin`/`noAdrenaline`, E `TRAINING_GAIN`/`FIGHT_RECORDED`, B, Q | Desconstrução; tipo corporal novo | 1 / 2 / 3 |

**Balanço:** 19 só ganhos/texto (onda 0: 15 Comuns, Charlatão, Conhecimentos Gerais, Cópia Básica, Gene
Ancestral); 71 automáticos ou parciais (ondas 1–3); 3 dependem de mecanismos que não existem (Lutador Sonâmbulo,
Monstrificação, DNA Assimilasse — onda 4).

---

## 7. Fluxo de um efeito (exemplo)

Ossagem, golpe de soco recebido: `AttackService.afterProtection` monta `Query(INCOMING_DAMAGE, BLUNT, role=SELF do
alvo)` → `TraitRegistry.modify` → `OssagemTrait.modify` faz `out.reduction(1, "Ossagem")` → núcleo aplica e loga
"Traço: Ossagem −1". Defesa bem-sucedida de golpe desarmado: `MartialService.fire(DEFEND_SUCCESS)` →
`traits.fire` → `OssagemTrait.on` chama `c.port().hp(attacker, -max(1, modCON))` e `log`.

---

## 8. Suposições sem grade/visão (decisões minhas)

- "Aliados a até 3 m que possam vê-lo/ouvi-lo" = todos do mesmo `team`; "oponentes que vejam/até 10 m" = todos de
  outro `team`. O Mestre desfaz pelo ajuste manual que já existe (condições/vitais) e tudo fica na linha do tempo.
- "Pode, como Ação Livre" em efeito sempre bom e sem custo de escolha (Presença Serena rerrolar, Equilíbrio Superior
  +dano 1×/turno) = automático na primeira oportunidade.
- Escolha "à escolha a cada Repouso" (Sono Profundo) = o Desgaste maior; empate, Físico.
- Golpe desarmado = contundente (como já faz `AttackService:821`).

---

## 9. Entrega em ondas (cada uma utilizável e testável)

0. **Catálogo e identidade.** Conversor (§5.1) e `traits.json` (93); `key`/`trait_key`/`state`/`trait_state` (DDL);
   `TraitCatalogSync` (upsert com backup, retirados marcados, backfill); repetição da lista na rolagem (§5.4);
   guarda da Construção; `traitKey` em
   todos os pontos que criam `CharacterTrait` e no export. Teste de cobertura (§10) com **todos** em `TEXT_ONLY`.
   Front: etiqueta "Só texto" e "Fora do catálogo". *Usável:* catálogo novo em qualquer banco, fichas intactas.
1. **Núcleo + passivos numéricos.** `TraitPlugin`, `TraitRegistry`, `TraitMods`, `modify` nos encaixes de rolagem
   (iniciativa, acerto/dano, reação, Vontade, teste, escape, resistir, dano recebido, SP), `mods` (carga, movimento,
   faixas, PA, Respirar, Repouso, espaços de técnica, Caderno/Forja, limitadores, ambidestria, Adrenalina), `grants`.
   `coverage`/`note` na resposta; `TraitItem` mostra etiqueta e nota. Plugins marcados "1" na §6. *Usável:* a maioria
   dos efeitos passivos já sai nas rolagens com parcela nomeada.
2. **Combate com estado e botões.** `trait_state`, eventos de combate (incl. `DODGE_FAIL`, `WOUND_OPENED`,
   `HP_THRESHOLD`, `CONDITION_APPLIED`, `BEFORE_KNOCKOUT`), `CombatTraitPort`, `CombatAction.TRAIT`,
   `traitOptions` no ataque, contadores e grupo "Traços" no `ActionBar`, caixas no `AttackBuilder`. Plugins "2".
3. **Fora de combate.** `character_traits.state`, `SheetTraitPort`, `POST …/traits/{ctid}/use`, eventos `REST`,
   `TRAINING_GAIN`, `FIGHT_RECORDED`, `BUILD_SUBMITTED`, `BOMB_CYCLE_DONE`. Plugins "3".
4. **Transformações e cópias** (decidido: construir). Três peças pequenas no núcleo, cada uma com seu teste:
   - **HP temporário:** coluna `encounter_participants.temp_hp int default 0`; `VitalService.applyHp` consome
     `temp_hp` antes do HP quando o delta é negativo; `TraitPort.tempHp(who, value)` define; zera no `COMBAT_END`.
     Mostrado no cartão do participante.
   - **Atributo temporário em combate:** não muda a ficha. O plugin guarda o bônus no `trait_state` e, em `modify`,
     soma a parcela `mod(attr + bônus) − mod(attr)` nas rolagens daquele atributo (`Query.attribute`). Vale para
     Monstrificação e para o "+2 FOR" da Biologia Vampírica (onda 2 já usa a mesma regra).
   - **Concessão temporária:** `trait_state` com `GRANT.<KEY> = rodada final`; `TraitRegistry.of(sheet, participant)`
     inclui essas chaves enquanto valem (mesma regra de não repetir).
   Plugins: Lutador Sonâmbulo (`BEFORE_KNOCKOUT` → Transe contado no `trait_state`, recuperação via port, fim =
   `INCONSCIENTE`; Arte do Sonho segue texto), Monstrificação (Forma Monstro como botão, Marcas/Estágio/Mutações no
   `character_traits.state`, Mutação Dirigida e VT do Estágio como botões de ficha; efeitos numéricos das 10 mutações
   pelos `kind` existentes; desvantagens de Estágio seguem texto), DNA Assimilasse (Coletar gene = botão de ficha com
   teste de CON contra ND 12/15/18 e vantagem/desvantagem pelo Frescor; Genoteca no `character_traits.state`;
   Expressar = botão de combate com custo/duração/recarga da tabela e concessão temporária; Maturação no
   `COMBAT_END` Real/Letal).

Cada traço move de `TEXT_ONLY` para plugin na mesma tarefa em que ganha código (TDD: teste do plugin antes).

---

## 10. Testes

- **`TraitCoverageTest`** (`trait/`): lê `catalog/traits.json` do classpath.
  1. 93 traços, chaves únicas; o único `DIVINE` é `FISICO_PERFEITO`.
  2. Toda chave tem plugin registrado **ou** está em `TEXT_ONLY` (constante do teste) — nunca os dois.
  3. Todo plugin tem chave no arquivo (plugin órfão = renomeação esquecida).
  4. Todo `grants()` aponta para chave existente.
- **`TraitAgnosticCoreTest`:** varre `src/main/java` fora de `trait/plugins/`; nenhuma chave nem nome de traço do
  `traits.json` aparece como literal, nem `import …trait.plugins`. Garante que o núcleo não conhece traço.
- **Plugin:** teste unitário puro por traço (sem Spring/Mockito): `Query` falsa → `Contribution` esperada; `TraitPort`
  falso que grava chamadas para eventos/botões. Casos de borda do texto (mínimo 1, tetos, 1×/turno).
- **Núcleo:** um teste por encaixe no `*ServiceTest` existente (`AttackServiceTest`, `CombatServiceTest`,
  `VitalServiceTest`, `TrainingService…`, `CharacterBuildServiceTest`) com `TraitRegistry` mockado devolvendo uma
  contribuição fixa: prova que a parcela entra, que o evento dispara e que o uso é validado.
- **Sync:** `TraitCatalogSyncTest` (Mongo mockado): mantém id ao casar por nome; não toca documento com `seedHash`
  igual; com arquivo mudado e documento diferente, grava o backup **antes** de sobrescrever; retirado vira
  `retired`/sem número (nunca `delete`); global desconhecido intocado; backfill (por `trait_id` e por nome com
  `trait_id` nulo; homônimo de campanha fica nulo).
- **Rolagem repetida:** `CharacterBuildServiceTest`: Lendário com 11 traços e `r = 12` → 1º; Divino `r = 7` → Físico
  Perfeito; tabela do jogador com repetição aceita só quando o pool tem menos que o dado; repetido com raridade
  esgotada → pendente com a nota nova.
- **Ação:** `TraitUseServiceTest`/`CombatServiceTest`: ação inexistente/indisponível → 400; custo e uso vêm do plugin;
  jogador não usa `masterOnly`; NPC só dono/Mestre.

---

## 11. A critério do implementador

- Nomes exatos de classes/records e a forma do `Query` (um record com campos opcionais ou subtipos selados).
- Como o afetado vê um efeito de aura (condição com nota vs. só parcela na rolagem).
- Se `fatigueBand`/`carryKg` recebem o deslocamento/fator por parâmetro ou por um helper com a ficha.
- Ordem de aplicação dentro do mesmo encaixe, desde que estável e coberta por teste.
- Texto de `note()` de cada plugin (curto, pt-BR, "Automático: … · Mestre: …").
- Se "Fora do catálogo" vem do backend (`retired` na resposta) ou só do front ao expandir.

## 12. Relação com a spec de módulos (`2026-12-05-afinidade-e-modulos-design.md`, não aprovada)

Não depende dela, mas há atrito:
- A Parte B escolhe o oposto para módulos marciais (enum `MartialModule`, lógica fica no `AttackService`, "não viram
  lambdas"). Não é conflito: módulo é dado de técnica com regras do núcleo; traço é extensão por ficha. Mas são dois
  padrões; vale dizer isso ao usuário.
- Os dois mexem em `AttackService` (`withModules`, `resists`, `sequenceHit`, `reactionBoost`). Fazer uma depois da
  outra, não em paralelo.
- Compasso Interno ("Combo Marcial") precisa saber se a técnica tem Sequência: se a B entrar, usar
  `MartialModule.SEQUENCIA.in(items)`; o teste 3 da B proíbe literal de módulo, inclusive em `trait/plugins`.
- O teste 2 da B (constante automática precisa aparecer no código) e o `TraitAgnosticCoreTest` varrem `src/main/java`;
  não colidem, mas devem ignorar os mesmos diretórios gerados.

---

## 13. Respostas do usuário (05/12/2026)

- Transformações e cópias (onda 4): **construir** (seguimos o recomendado; ele não objetou).
- Raridade com menos traços que o dado: **a lista repete** (§5.4).
- Catálogo: `traits.json` é a fonte dos traços base, **sem perder** o que outros usuários mudaram: backup em JSON
  antes de sobrescrever; global desconhecido não é apagado (§5.2).

Não há pergunta aberta que mude o que se constrói.

## 14. Decisões tomadas por mim (não pelo usuário)

- Chave estável `key`/`trait_key` + `KEY_OVERRIDES` no conversor; só traço global tem chave; homônimo de campanha é texto.
- Sync a cada boot com `seedHash` (só sobrescreve quando a entrada do arquivo mudou), backup na coleção Mongo
  `traitDefinitionBackups`, retirados marcados `retired` (sem número, fora do pool) em vez de apagados; fichas com
  traço retirado ficam como texto com etiqueta.
- Repetição: módulo sobre os numerados da raridade; fim da pendência "Lendário 20"; tabela do jogador aceita
  repetição só quando o pool tem menos que o dado; raridade esgotada → pendência com nota própria.
- Atributo temporário como parcela de diferença de modificador (não muda a ficha); HP temporário numa coluna do
  participante.
- Mecânica não versionada: vale o plugin atual para todas as fichas.
- Estado em dois jsonb (`character_traits.state`, `encounter_participants.trait_state`), sem tabela nova; não reuso
  `combat_counters` (o `set()` exige definição do catálogo de artes).
- Efeitos via `TraitPort` com duas implementações; plugin nunca chama serviço.
- Ativação em combate como `CombatAction.TRAIT` (reusa `act()`); opções de ataque em `CreateAttackRequest.traitOptions`.
- Tudo soma (Lei dos Tipos "ainda não utilizada"); mesmo traço próprio e concedido vale uma vez; espaços de técnica
  pelo máximo.
- Suposições de distância/visão e de "pode" automático (§8).
- Falha de plugin não bloqueia a ação (log + aviso ao Mestre).
- Conversor passa a ler a seção "Pontos" (percentuais negativos, −4 CAR, `resourcePercent`).
- Construção com traço ausente (id que não existe mais) falha com mensagem, em vez de ignorar em silêncio.

## Mudanças na implementação

- Tolerância à Dor ficou "Só texto".
- Encaixes que surgiram: `TraitEvent.KNOCKOUT_AVERTED`, flags `REWILL`, `WILL_TO_STAY_<nd>`, `PRE_TEST_STR_<nd>`, `DIE_UP`.
- Coleta do DNA rola 1d20 pela porta; genes vêm dos Físicos até Épicos de `traits.json`.
- Sangue Ácido, Anatomia Deslocada e as desvantagens de Estágio (Monstrificação) ficam com o Mestre.
- As demais decisões foram registradas durante a execução (ledger) e entregues ao autor do pedido.
