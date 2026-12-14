# Traços como plugins — Implementation Plan

> **For agentic workers:** execução **nativa** pela sessão principal, tarefa a tarefa (superpowers:executing-plans).
> Steps usam checkbox (`- [ ]`). **Nenhum passo de commit** (o usuário não pediu). A árvore tem mudanças não
> commitadas (consumíveis/bombas, peso, limitadores) que **não podem ser revertidas**: nunca `git checkout`/`git stash`/
> `git reset`; edite por cima.

**Goal:** os 93 traços base viram plugins Java descobertos por um núcleo agnóstico, com efeitos automáticos, botões e
contadores desenhados de forma genérica no front, e o catálogo novo sincronizado sem perder edições de ninguém.

**Architecture:** módulo `trait/` com `TraitPlugin` (uma classe `@Component` por traço), `TraitRegistry` (junta os
plugins da ficha e consulta em pontos fixos) e `TraitPort` (efeitos, implementado por combate e ficha). O núcleo só
conhece *conceitos* (`TraitMods`, `Query.Kind`, `TraitEvent`), nunca um traço. Catálogo vem de `traits.json` com
backup em Mongo antes de sobrescrever.

**Tech Stack:** Java 21, Spring Boot 3.3, JPA/Postgres (jsonb via `@JdbcTypeCode(SqlTypes.JSON)`), Spring Data Mongo,
JUnit 5 + Mockito; React 19 + Vite; Python 3 (stdlib) no conversor.

**Spec:** `docs/superpowers/specs/2026-12-05-tracos-plugins-design.md` (ler §4, §5 e §6 antes de cada onda; a tabela
da §6 é a fonte do que cada plugin faz).

## Global Constraints

- Backend: `cd backend && JAVA_HOME=~/.jdks/jbr-21.0.11 ./mvnw test` (baseline: 996 testes verdes; nenhum pode quebrar).
- Um teste isolado: `cd backend && JAVA_HOME=~/.jdks/jbr-21.0.11 ./mvnw test -Dtest=NomeDoTeste`.
- Front: `cd frontend && npm run build && npm run lint`.
- Pacote novo: `com.tatakai.manager.trait` (`plugin/`, `plugins/{common,rare,epic,legendary,divine}/`, `service/`,
  `controller/`, `dto/`).
- Chave de traço: UPPER_SNAKE ASCII sem acento, ≤ 40 (ex.: `TOLERANCIA_A_DOR`, `FISICO_PERFEITO`).
- Nenhum nome/chave de traço como literal fora de `trait/plugins/` (o `TraitAgnosticCoreTest` falha).
- Plugin nunca injeta repositório/serviço do núcleo; efeitos só por `TraitPort`.
- Parcela de rolagem de traço: `RollPart` com rótulo `"Traço: <Nome>"` (ex.: `"Traço: Ossagem"`).
- Mensagens de erro e textos em pt-BR; identificadores em inglês.
- jsonb: nunca mutar o mapa em lugar; sempre `setX(new HashMap<>(…))` (padrão do código, ex.: `setDoses`).
- Construtores com serviço novo: nos testes existentes que montam o serviço à mão, passar
  `new TraitRegistry(List.of())` (registry real e vazio), não mock.
- Produção usa `ddl-auto=validate`: toda coluna nova entra à mão em `backend/src/main/resources/db/upgrade.sql`
  (`ALTER TABLE … ADD COLUMN IF NOT EXISTS …`, junto do bloco da tabela) e em `schema.sql`.

## Review Focus

1. Ficha antiga com traço retirado ou de campanha homônimo: deve aparecer como "Só texto" e nunca ganhar mecânica de
   plugin — teste no Task 4 (`backfillIgnoraHomonimoDeCampanha`).
2. Banco já semeado e editado por outro usuário: o boot não pode sobrescrever sem backup nem apagar nada — testes no
   Task 4 (`backupAntesDeSobrescrever`, `naoApagaGlobalDesconhecido`, `naoTocaSeSeedHashIgual`).
3. Estado jsonb mutado em lugar e não persistido (contador "volta" no próximo GET) — teste no Task 13
   (`estadoPersisteComNovoMapa`).
4. Plugin que lança exceção no meio de um ataque: o ataque deve terminar sem a contribuição — teste no Task 7
   (`pluginComErroNaoDerrubaConsulta`).
5. Cliente forjando custo/uso de botão (PA 0, uso esgotado, opção inexistente, jogador em ação `masterOnly`) → 400/403
   — testes no Task 14 e no Task 19.

---

## Onda 0 — catálogo e identidade

### Task 1: Conversor gera o catálogo novo

**Files:**
- Modify: `scripts/notion_seed.py` (`build_traits` ~297, parser de "Pontos", saída)
- Create: `backend/src/main/resources/catalog/traits_retired.json`
- Modify: `backend/src/main/resources/catalog/traits.json` (regenerado)

**Interfaces:**
- Produces: cada entrada de `traits.json` ganha `"key"`; `traits_retired.json` = `[{"name": "...", "rarity": "LEGENDARY"}, …]` (33).

- [ ] **Step 1:** Em `build_traits`, manter só `Físico Perfeito` em `Divino`; adicionar `t["key"] = KEY_OVERRIDES.get(name) or slug(name)` com `slug` = `noacc(name)` em maiúsculas, não-alfanumérico → `_`, `_` repetido colapsado, sem `_` nas pontas; `KEY_OVERRIDES = {}` (comentário: "nome antigo → chave, para renomeações no Notion").
- [ ] **Step 2:** Ler a linha "Pontos:" dos efeitos: `−N% de <Atributo>` → `buildGains.attributePercent[ATTR] -= N`; `−N de <Atributo>` → `attributeFlat[ATTR] -= N`; `−N% de SP máximo` (e HP/PQ) → `buildGains.resourcePercent["SP"] = -N`. A linha "Pontos" continua também como efeito textual.
- [ ] **Step 3:** Gerar `traits_retired.json`: nomes+raridade do `traits.json` atual (git `HEAD`) ausentes do novo. Rodar `python3 scripts/notion_seed.py`.
- [ ] **Step 4: Verificar**

Run: `python3 -c "import json;d=json.load(open('backend/src/main/resources/catalog/traits.json'));g={t['name']:t for t in d};assert len(d)==93 and len({t['key'] for t in d})==93;assert [t['name'] for t in d if t['rarity']=='DIVINE']==['Físico Perfeito'];b=g['Gigantismo']['buildGains'];assert b['attributePercent']['DEX']==-30 and b['attributePercent']['INT']==-20;assert g['Nanismo']['buildGains']['attributePercent']['STR']==-30;assert g['Gênio Perfeito']['buildGains']['attributeFlat']['CHA']==-4;assert g['Músculos Densos']['buildGains']['resourcePercent']['SP']==-50;assert len(json.load(open('backend/src/main/resources/catalog/traits_retired.json')))==33;print('ok')"`
Expected: `ok` (se `Nanismo` já tiver STR percent positivo de outro campo, a asserção vira "soma == valor do arquivo − 30"; conferir o arquivo do Notion).

### Task 2: `BuildGains.resourcePercent`

**Files:**
- Modify: `backend/src/main/java/com/tatakai/manager/build/entity/BuildGains.java`
- Modify: `backend/src/main/java/com/tatakai/manager/build/service/rules/BuildRules.java` (`resources`)
- Test: `backend/src/test/java/com/tatakai/manager/build/BuildRulesTest.java`

**Interfaces:**
- Produces: `Map<String,Integer> resourcePercent` (chaves `HP|SP|KP`, `@Builder.Default new HashMap<>()`).

- [ ] **Step 1: Teste** `resourcePercentReduzMaximo`: ganhos com `maxSp = 0` e `resourcePercent {SP: -50}` → `BuildRules.resources(con, gains).spMax()` == metade (arredondado para baixo) do valor sem o percentual; HP inalterado.
- [ ] **Step 2:** Rodar `-Dtest=BuildRulesTest` → FAIL.
- [ ] **Step 3:** Em `resources`, aplicar a soma dos percentuais por recurso depois dos flats: `max = max * (100 + pct) / 100`.
- [ ] **Step 4:** `-Dtest=BuildRulesTest` → PASS.

### Task 3: Identidade e colunas

**Files:**
- Modify: `catalog/entity/TraitDefinition.java` (+ `String key`, `String seedHash`, `boolean retired`)
- Modify: `catalog/dto/request/TraitPayload.java` (+ `String key`, último componente)
- Modify: `catalog/service/CatalogService.java` (`apply`: campanha força `key = null`; `traitsForCampaign:456` filtra `retired`; `toResponse` inclui `key`)
- Modify: `catalog/dto/response/TraitDefinitionResponse.java` (+ `key`)
- Modify: `sheet/entity/CharacterTrait.java` (+ `@Column(name="trait_key", length=40) String traitKey`; `@JdbcTypeCode(SqlTypes.JSON) @Column(name="state", columnDefinition="jsonb") Map<String,Integer> state = new HashMap<>()`)
- Modify: `combat/entity/EncounterParticipant.java` (+ `trait_state` jsonb `Map<String,Integer> traitState`, `@Builder.Default`)
- Modify: `sheet/dto/response/CharacterTraitResponse.java` (+ `String traitKey`)
- Modify: pontos que criam `CharacterTrait` → copiar `t.getKey()`: `build/service/CharacterBuildService.java:656`, `sheet/service/CharacterSheetService.java:698`, `sheet/service/RandomSheetService.java`, `sheet/service/SheetExportService.java:298` e `sheet/dto/response/SheetExportFile.java` (campo `traitKey` no traço exportado)
- Modify: `backend/src/main/resources/db/upgrade.sql`, `backend/src/main/resources/schema.sql`
- Test: `build/CatalogServiceTest.java`, `build/CharacterBuildServiceTest.java`, `sheet/SheetExportServiceTest.java`

**Interfaces:**
- Produces: `TraitDefinition.getKey()/getSeedHash()/isRetired()`, `CharacterTrait.getTraitKey()/getState()`,
  `EncounterParticipant.getTraitState()`.

- [ ] **Step 1: Testes**
  - `CatalogServiceTest.traitsForCampaignOcultaRetirados`: global `retired=true` não aparece em `traitsForCampaign`; `findTrait(id)` ainda acha.
  - `CatalogServiceTest.traitDeCampanhaNuncaTemChave`: `createTrait(campaignId, payload com key "OSSAGEM")` → salvo com `key == null`.
  - `CharacterBuildServiceTest.envioCopiaChaveDoTraco`: traço do catálogo com `key "OSSAGEM"` → `CharacterTrait.traitKey == "OSSAGEM"` após `submit`.
  - `SheetExportServiceTest.exportImportPreservaTraitKey`.
- [ ] **Step 2:** Rodar os quatro → FAIL.
- [ ] **Step 3:** Implementar os campos e as cópias. DDL em `upgrade.sql` (no bloco de cada tabela):
  `ALTER TABLE public.character_traits ADD COLUMN IF NOT EXISTS trait_key character varying(40);`
  `ALTER TABLE public.character_traits ADD COLUMN IF NOT EXISTS state jsonb DEFAULT '{}';`
  `ALTER TABLE public.encounter_participants ADD COLUMN IF NOT EXISTS trait_state jsonb DEFAULT '{}';`
  (mesmas colunas no `CREATE TABLE` de `schema.sql`).
- [ ] **Step 4:** Rodar a suíte inteira → PASS (996 + novos).

### Task 4: `TraitCatalogSync` (backup, retirados, backfill)

**Files:**
- Create: `trait/service/TraitCatalogSync.java` (`ApplicationRunner`, `@Order` depois do `CatalogSeeder`; anotar o seeder com `@Order(1)` e o sync com `@Order(2)`)
- Create: `catalog/entity/TraitDefinitionBackup.java` (`@Document("traitDefinitionBackups")`: `UUID id, UUID traitId, String name, Instant backedUpAt, String reason, TraitDefinition document`)
- Create: `catalog/repository/TraitDefinitionBackupRepository.java` (`MongoRepository<TraitDefinitionBackup, UUID>`)
- Create: `sheet/repository/CharacterTraitRepository.java` (`List<CharacterTrait> findByTraitKeyIsNull()`)
- Test: `backend/src/test/java/com/tatakai/manager/trait/TraitCatalogSyncTest.java`

**Interfaces:**
- Consumes: Task 3 campos; `TraitPayload.key`.
- Produces: `public void sync(List<TraitPayload> file, List<Map<String,String>> retired)` (o `run` lê os dois JSON do classpath e chama `sync`, depois `backfill(Set<String> registeredKeys)`); `static String seedHash(TraitPayload p)` = SHA-256 hex do JSON canônico (Jackson com `ORDER_MAP_ENTRIES_BY_KEYS` e `SORT_PROPERTIES_ALPHABETICALLY`); `static String slug(String name)` igual ao do Task 1.

- [ ] **Step 1: Testes** (Mongo e `CharacterTraitRepository` mockados):
  - `casaPorNomeMantendoId`: doc antigo `{id X, name "Ossagem", rarity RARE, key null}` + entrada `OSSAGEM` → salvo com `id X`, `key "OSSAGEM"`.
  - `naoTocaSeSeedHashIgual`: doc com `seedHash == seedHash(entrada)` e descrição diferente (editada pela tela) → nenhum `save`, nenhum backup.
  - `backupAntesDeSobrescrever`: doc com `seedHash` antigo e descrição diferente → `InOrder`: `backupRepo.save(doc com document.description antiga)` antes de `traitRepo.save(version+1, seedHash novo)`.
  - `semMudancaSoGravaHash`: doc sem `seedHash` e conteúdo igual → salva só `key`/`seedHash`, sem backup, sem subir versão.
  - `novoInsereVersao1`.
  - `retiradoViraRetiredSemNumero`: doc `"Kasoku" EPIC` (em `retired`) → `retired=true`, `rollNumber=null`, backup gravado; `traitRepo.delete*` nunca chamado.
  - `naoApagaGlobalDesconhecido`: doc global sem chave fora das duas listas → nenhum `save`/`delete`.
  - `backfillPorTraitId` / `backfillPorNomeSemTraitId` / `backfillIgnoraHomonimoDeCampanha` (traço com `trait_id` de doc de campanha fica `null`).
- [ ] **Step 2:** `-Dtest=TraitCatalogSyncTest` → FAIL.
- [ ] **Step 3:** Implementar conforme a spec §5.2 (regras 1–6). `backfill` só toca linhas com `traitKey == null`; chave registrada = chave presente em `traits.json` (no Task 7 passa a ser a do registry).
- [ ] **Step 4:** `-Dtest=TraitCatalogSyncTest` → PASS; suíte inteira → PASS.

### Task 5: Rolagem repete a lista

**Files:**
- Modify: `build/service/CharacterBuildService.java` (`resolveByTable:744`, `setTraitTable:314`, envio `:828`)
- Test: `build/CharacterBuildServiceTest.java`

- [ ] **Step 1: Testes**
  - `lendarioRepeteListaNoDado`: catálogo com 11 Lendários numerados 1..11; slot LEGENDARY com `tableRoll 12` → 1º; `20` → 9º; status `ROLLED`.
  - `divinoSempreCaiNoUnico`: 1 Divino numerado; `tableRoll 7` → ele.
  - `poolComExcluidoRepeteSobreRestantes`: 20 Comuns, 2 excluídos no pool → 18 < 20: `r = 19` → 1º da lista ordenada.
  - `comumComMaisQueODadoCasaPorNumero`: 29 Comuns (20 numerados) → `r = 5` → `rollNumber 5`.
  - `tabelaDoJogadorAceitaRepeticaoSoComPoolMenor`: Lendário com 11 no pool → 20 ids com repetição e todos os 11 presentes → aceito; faltando 1 dos 11 → 400; Comum com pool ≥ 20 e repetição → 400 (mensagem atual).
  - `repetidoComRaridadeEsgotadaNotaPropria`: todos os Lendários já em outros slots → `PENDING_GM`, nota `"Não há mais traços Lendários disponíveis: o Mestre escolhe outro traço"` (nome da raridade por `rarityName`, no plural: Comuns, Raros, Épicos, Lendários, Divinos).
  - `lendario20NaoFicaMaisPendente`.
  - `envioComTracoAusenteFalha`: slot com id inexistente → `InvalidBuildStepException` "O traço X não existe mais no catálogo" (X = `slot.traitName`).
- [ ] **Step 2:** FAIL.
- [ ] **Step 3:** Ramo sem tabela: `numerados` = `cat` da raridade com `rollNumber != null`, ordenados; `N < lados && N > 0` → `numerados.get((r - 1) % N)`; senão casa por número. Remover o caso "Lendário 20". `setTraitTable`: contar o pool da raridade; se `< size`, exigir `ids` ⊇ pool da raridade em vez de distintos. Repetido: se nenhum traço da raridade do `cat` está fora de `used`, usar a nota nova.
- [ ] **Step 4:** `-Dtest=CharacterBuildServiceTest` → PASS.

### Task 6: Front — etiquetas de cobertura

**Files:**
- Modify: `frontend/src/components/sheet/CharacterSheetView.jsx` (`TraitItem` ~252)

- [ ] **Step 1:** No `summary`, etiqueta por `t.coverage` (`AUTO` "Automático", `PARTIAL` "Parcial", ausente/`TEXT` "Só texto"); ao abrir, se `full === null`, etiqueta "Fora do catálogo". Sem ícone/emoji (classes `.tag`).
- [ ] **Step 2:** `cd frontend && npm run build && npm run lint` → sem erro.

---

## Onda 1 — núcleo e passivos numéricos

### Task 7: Tipos do kernel, registry e testes de cobertura

**Files (todos em `backend/src/main/java/com/tatakai/manager/trait/`):**
- Create: `plugin/TraitPlugin.java`, `plugin/Coverage.java` (`AUTO, PARTIAL, TEXT`), `plugin/TraitMods.java`,
  `plugin/Query.java`, `plugin/Actor.java`, `plugin/Contribution.java`, `plugin/TraitEvent.java`, `plugin/EventCtx.java`,
  `plugin/TraitAction.java`, `plugin/TraitCounter.java`, `plugin/ActionCtx.java`, `plugin/UseCtx.java`,
  `plugin/TraitState.java`, `plugin/TraitPort.java`
- Create: `service/TraitRegistry.java`
- Test: `backend/src/test/java/com/tatakai/manager/trait/{TraitRegistryTest,TraitCoverageTest,TraitAgnosticCoreTest}.java`

**Interfaces (Produces — usadas por todas as tarefas seguintes):**
```java
public interface TraitPlugin {
    String key(); Coverage coverage(); String note();
    default Set<String> grants() { return Set.of(); }
    default void mods(TraitMods.Builder m, CharacterSheet s) {}
    default void modify(Query q, Contribution out) {}
    default void on(TraitEvent ev, EventCtx c) {}
    default List<TraitCounter> counters(ActionCtx c) { return List.of(); }
    default List<TraitAction> actions(ActionCtx c) { return List.of(); }
    default void use(String actionId, UseCtx c) {}
}
public record TraitMods(double carryFactor, double moveMeters, int weightModBonus, int physicalBandShift,
        int mentalBandShift, int paPerTurn, int techniqueSpDiscount, int breatheBonusSp, int restDieSteps,
        int restQualitySteps, boolean restTreated, boolean restFullHp, int extraFatigueRecovery, boolean ignoresHeavy,
        boolean noAdrenaline, boolean ambidextrous, Set<String> noLimiter, int techniqueSlotsBonus,
        int notebookSlotsBonus, int forgeSlots, double forgeCostFactor, int spFloor, boolean noNonBombCollateral,
        boolean fullRepeatDose, int mutationsBonus) {
    public static final TraitMods NONE; // carryFactor 1, forgeCostFactor 3, forgeSlots 1, o resto neutro
    public static final class Builder { /* um método por campo; carry() e forgeCost() multiplicam/substituem, os
        int/double somam, techniqueSlotsBonus usa max, booleans são OR, noLimiter une */ public TraitMods build(); }
}
public record Actor(EncounterParticipant participant /*null fora de combate*/, CharacterSheet sheet, Set<String> conditions) {
    public Integer team(); public int adrenaline(); public UUID id(); }
public enum Role { SELF, TARGET, ALLY, ENEMY }          // aninhado em Query
public record Query(Kind kind, Role role, Actor self, Actor other, int round, String detail, Attribute attribute,
        ReactionType reaction, String damageType, int raw, boolean critical, int margin, CombatAction action,
        boolean technique, BasicAttack basic, UUID sourceId, List<String> options, TraitState combat, TraitState sheet) {
    public enum Kind { INITIATIVE, ATTACK_HIT, ATTACK_DAMAGE, REACTION, WILL, ATTRIBUTE_TEST, ESCAPE, RESIST_EFFECT,
        INCOMING_DAMAGE, OPENS_WOUND, SP_COST, PA_COST, ADRENALINE_GAIN, CONDITION_BLOCK, BEFORE_KNOCKOUT }
    public static Query of(Kind k, Actor self, Actor other) { … } public Query with…(…) /* withers usados pelo núcleo */ }
public final class Contribution {
    public void part(String label, int value); public void advantage(int delta); public void diceFactor(int f);
    public void damageFactor(double f); public void reduction(int rd, String label); public void spDelta(int d);
    public void paOverride(int pa); public void flag(String f); public void cancel(String why);
    public List<RollPart> parts(String category /*"HIT"|"DAMAGE"*/); public int advantage(); public int diceFactor();
    public double damageFactor(); public int reduction(); public int spDelta(); public Integer paOverride();
    public Set<String> flags(); public boolean cancelled(); public List<String> notes(); }
public enum TraitEvent { COMBAT_START, TURN_START, TURN_END, ROUND_END, COMBAT_END, HIT, MISS, GOT_HIT, DEFEND_SUCCESS,
    DODGE_SUCCESS, DODGE_FAIL, COUNTER_SUCCESS, WOUND_OPENED, HP_THRESHOLD, CONDITION_APPLIED, REST, TRAINING_GAIN,
    FIGHT_RECORDED, BUILD_SUBMITTED, BOMB_CYCLE_DONE }
public final class EventCtx { Actor self(); Actor other(); int round(); String detail(); int amount(); void amount(int v);
    TraitState combat(); TraitState sheet(); TraitPort port(); }
public final class TraitState { int get(String k); void put(String k, int v); void add(String k, int d);
    void remove(String k); Map<String,Integer> view();
    static TraitState ofParticipant(EncounterParticipant p, String prefix);  // escreve com p.setTraitState(new HashMap)
    static TraitState ofTrait(CharacterTrait t); }                          // escreve com t.setState(new HashMap)
public record TraitAction(String id, String label, Kind kind, int pa, int sp, int maxUses, Per per, Target target,
        List<Option> options, int maxQuantity, boolean masterOnly, boolean combat, boolean available, String reason,
        int usesLeft) { enum Kind { BUTTON, ATTACK_OPTION } enum Per { TURN, ROUND, COMBAT, REST, ONCE }
        enum Target { NONE, ALLY, ENEMY, ANY } record Option(String id, String label) {} }
public record TraitCounter(String key, String label, int value, int max) {}
public record ActionCtx(Actor self, TraitState combat, TraitState sheet, boolean inCombat, boolean master, int round) {}
public record UseCtx(Actor self, Actor target, String option, int quantity, TraitState combat, TraitState sheet,
        TraitPort port) {}
public interface TraitPort { /* exatamente os métodos da spec §4.5; Ref = Actor */ }

@Component public class TraitRegistry {
    public TraitRegistry(List<TraitPlugin> plugins);            // chave duplicada → IllegalStateException
    public Optional<TraitPlugin> find(String key); public Set<String> keys();
    public List<TraitPlugin> of(CharacterSheet s);              // chaves da ficha ∪ grants, sem repetir, ordem por chave
    public List<TraitPlugin> of(CharacterSheet s, EncounterParticipant p); // + GRANT.<KEY> válidos do trait_state (onda 4)
    public TraitMods mods(CharacterSheet s);
    public Contribution modify(Query q, List<Actor> bystanders); // SELF=q.self, TARGET=q.other, ALLY/ENEMY por team
    public void fire(TraitEvent ev, EventCtx c);
    public List<TraitAction> actions(ActionCtx c);              // preenche usesLeft (estado "USES.<id>") e available
    public List<TraitCounter> counters(ActionCtx c);
    public void use(String key, String actionId, UseCtx c);     // valida em actions(); incrementa USES; chama plugin
    public void resetUses(TraitState st, TraitAction.Per per);
}
```

- [ ] **Step 1: Testes** (plugins falsos como classes anônimas):
  - `TraitRegistryTest.chaveDuplicadaFalhaNoBoot`, `ofUneGrantsSemRepetir` (ficha com `A` e `B`, `B.grants()={A,C}` → `[A,B,C]` uma vez cada), `ordemEstavelPorChave`, `modsSomaEUsaMaximoNosEspacos` (dois plugins `techniqueSlotsBonus` 1 e 2 → 2; `carry` ×2 e ×0,5 → 1,0), `modifyPassaPapelCerto` (plugin do alvo recebe `TARGET`, de aliado do alvo recebe `ENEMY` do ponto de vista de self), `pluginComErroNaoDerrubaConsulta` (plugin que lança → `Contribution` só com o do outro plugin), `usoEsgotadoFicaIndisponivel` (`maxUses 1`, `USES.X = 1` → `available false`, `usesLeft 0`), `fichaSemChaveNaoTemPlugin`.
  - `TraitCoverageTest` (lê `catalog/traits.json` do classpath; registry montado com `ClassPathScanningCandidateComponentProvider` em `com.tatakai.manager.trait.plugins`, instanciando por construtor sem args): `noventaETresComChavesUnicas`, `unicoDivinoEFisicoPerfeito`, `todaChaveTemPluginOuEhSoTexto`, `nenhumaChaveNosDois`, `nenhumPluginOrfao`, `grantsApontamParaChavesExistentes`. `TEXT_ONLY` começa com as 93 chaves.
  - `TraitAgnosticCoreTest`: varre `src/main/java/**/*.java` fora de `trait/plugins/`; nenhum `"<KEY>"` nem `"<nome>"` de `traits.json` como literal de string, nenhum `import com.tatakai.manager.trait.plugins`. (Exceção: o próprio `traits.json`/conversor não são `.java`.)
- [ ] **Step 2:** FAIL.
- [ ] **Step 3:** Implementar os tipos e o registry. `modify`: chama cada plugin dentro de `try/catch(RuntimeException)` → `log.error` e segue. Partes de traço com rótulo `"Traço: " + nome` (nome do `CharacterTrait`). Atualizar `TraitCatalogSync.backfill` para usar `registry.keys()`.
- [ ] **Step 4:** PASS na suíte inteira.

### Task 8: Contrato de resposta e front de leitura

**Files:**
- Create: `trait/service/TraitViewService.java`, `trait/dto/TraitView.java`
- Modify: `sheet/dto/response/CharacterTraitResponse.java` (+ `Coverage coverage, String note, List<TraitCounter> counters, List<TraitAction> actions`)
- Modify: `sheet/service/CharacterSheetService.java` (onde monta `CharacterTraitResponse`)
- Modify: `combat/dto/response/EncounterResponse.java` (participante + `List<TraitView> traits`) e `combat/service/CombatService.view:235`
- Modify: `frontend/src/components/sheet/CharacterSheetView.jsx` (`TraitItem`: nota, contadores com `.meter`)
- Test: `sheet/CharacterSheetServiceTest.java`, `combat/CombatServiceTest.java`

**Interfaces:**
- Produces: `TraitView(UUID id, String traitKey, String name, TraitRarity rarity, Coverage coverage, String note,
  List<TraitCounter> counters, List<TraitAction> actions)`; `TraitViewService.forSheet(CharacterSheet, boolean master)`
  e `forParticipant(EncounterParticipant, CharacterSheet, boolean master, int round)`.

- [ ] **Step 1: Testes** `respostaDaFichaTrazCobertura` (plugin falso `AUTO` com nota "x" → `coverage AUTO`, `note "x"`; traço sem chave → `TEXT`, listas vazias) e `encontroTrazTracosDoParticipante`.
- [ ] **Step 2:** FAIL → **Step 3:** implementar (traço oculto pela visibilidade `TRAITS` continua oculto) → **Step 4:** PASS; `npm run build && npm run lint`.

### Task 9: Encaixes de `mods` na ficha

**Files:**
- Modify: `sheet/service/rules/SheetRules.java` (`carryKg(CharacterSheet, double factor)`, `fatigueBand(int points, int shift)`; manter as assinaturas antigas delegando com neutro)
- Modify: callers: `SheetRules.overloaded:132`, `CharacterSheetService:1077-1080`, as 7 chamadas de `fatigueBand` (substituir por helper `TraitRegistry`-ciente no serviço que já tem a ficha)
- Modify: limitadores: derivados da ficha (`CharacterSheetService`), `TrainingService.beyondLimiter:369`, `ProgressionService.limiters:368` → ignorar Limitador dos campos em `mods.noLimiter` (`STR|DEX|CON|HP|SP`)
- Modify: `martial/service/CharacterTechniqueService.java:411,556` (`+ mods.techniqueSlotsBonus`), `progression`/`martial` `MartialNotebookService` (`MAX_DRAFTS + notebookSlotsBonus`; Forja: `forgeSlots` simultâneas e custo `forgeCostFactor × C_final`)
- Modify: `combat/service/CombatService.java:545` e os demais 4 usos de `Dominance.AMBIDEXTROUS` (`|| mods.ambidextrous`)
- Modify: `sheet/service/rules/DoseRules.java` / `TrainingService.rest` (colaterais): `noNonBombCollateral`, `fullRepeatDose` (parâmetros booleanos nas regras puras)
- Test: `sheet/SheetRulesTest.java`, `sheet/CharacterSheetServiceTest.java`, `sheet/CharacterTechniqueServiceTest.java`, `progression/MartialNotebookServiceTest.java`, `sheet/DoseRulesTest.java`

- [ ] **Step 1: Testes**: `carryComFator` (`carryKg(s, 2.0)` == 2× base); `faixaComDeslocamento` (`fatigueBand(4, 1)` == `fatigueBand(3, 0)`); `limitadorIgnoradoComNoLimiter`; `espacoExtraDeTecnica` (plugin falso `techniqueSlotsBonus 1` → 4ª técnica ativa aceita na graduação); `cadernoComMaisRascunhos`; `forjaComFator2` (custo = 2 × C_final); `ambidestroPorTraco`; `colateralIgnoradoForaDeBomba`. Todos com plugin falso no registry.
- [ ] **Step 2:** FAIL → **Step 3:** implementar → **Step 4:** suíte inteira PASS.

### Task 10: Encaixes de `mods` no combate e no Repouso

**Files:**
- Modify: `combat/service/CombatService.java` (`beginTurn:1475` → `rechargePa + mods.paPerTurn`; `BREATHE:683` → `+ mods.breatheBonusSp`; `MOVE:690` → `base + mods.moveMeters`)
- Modify: `combat/service/VitalService.java` (`setAdrenaline:389` → 0 se `mods.noAdrenaline`; `applySp:295` → piso `-mods.spFloor` em vez de 0 quando `spFloor > 0`, sem teste de exaustão enquanto negativo; no piso → `INCONSCIENTE` por SP sem teste)
- Modify: `combat/service/rules/VitalRules.java` (`adjustSp(int cost, Tier tier, boolean dissociated, int traitDiscount)`: `c = cost − (Fluxo ? 1 : 0) − traitDiscount`, `max(1, c)` se `cost > 0`, depois `×2` se dissociado; manter a assinatura antiga com `0`) e `AttackService.withAdrenaline:2387` passando `mods.techniqueSpDiscount` só para técnica
- Modify: `progression/service/TrainingService.java` (`rest:271`: qualidade `+ restQualitySteps` até `COMFORTABLE` e sem somar ao Kit; `restTreated` → `TREATED`; dado `restDie(q)` subido `restDieSteps` passos até 12; `restFullHp` → HP = máx. efetivo; `extraFatigueRecovery` no Desgaste maior, empate Físico)
- Modify: `weightMod`: onde `SheetRules.weightMod` alimenta dano/Derrubada → `+ mods.weightModBonus`; propriedade Pesada (`WeaponRules`) ignorada com `ignoresHeavy`
- Test: `combat/CombatServiceTest.java`, `combat/VitalServiceTest.java`, `combat/VitalRulesTest.java`, `sheet/TrainingServiceTest.java`, `combat/AttackServiceTest.java`

- [ ] **Step 1: Testes**: `paPorTurnoDoTraco` (5+1 = 6 PA), `respirarComBonus` (+2), `movimentoComMetros` (+1,5), `semAdrenalinaFicaZero`, `spNegativoAtePiso`, `adjustSpDescontoMinimo1` (`adjustSp(2, FLOW, false, 1) == 1`; `adjustSp(3, NONE, true, 1) == 4`), `repousoDadoSobePasso` (SIMPLE com 1 passo → `2d10`), `repousoQualidadeSobeAteConfortavel`, `repousoTratado`, `repousoHpCheio`, `repousoDesgasteExtraNoMaior`, `pesadaIgnorada`.
- [ ] **Step 2:** FAIL → **Step 3:** implementar → **Step 4:** suíte PASS.

### Task 11: Encaixes de `modify` nas rolagens

**Files:**
- Modify: `combat/service/CombatService.java` (`rollInitiative:393` → `Kind.INITIATIVE`; flag `"TRAINED"` = conta como arte ativa; `escape:1219`/`contest:1269` → `ESCAPE` do preso (SELF) e de quem agarra (TARGET, via `sourceParticipantId` da condição); `PA_COST` em `act:511` antes de gastar)
- Modify: `combat/service/AttackService.java` (`withTraits(Calc c, PendingAttack a, EncounterParticipant att, CharacterSheet s, EncounterParticipant first)` chamado em `calcFor:2373` depois de `withAdrenaline`: `ATTACK_HIT`, `ATTACK_DAMAGE`, `SP_COST`; `reactionBoost:2217` → `REACTION` (`ReactionType`, inclusive `lateCounter:2038` como COUNTER); `afterProtection:1226` → `INCOMING_DAMAGE` (`damageType` do golpe; desarmado = `BLUNT`; `reduction` depois de proteção, mín. 0; `damageFactor`); `woundsByType:1267` → `OPENS_WOUND` (`cancel` não abre); `resists:1750` → `RESIST_EFFECT` (`detail` = rótulo do Efeito); `PA_COST` em `declare:224`)
- Modify: `combat/service/VitalService.java` (`test:183` → `WILL` com `detail` = label (`"PQ 0"`, `"HP"`, …) ou `ATTRIBUTE_TEST`; `attributeTest:518` → `ATTRIBUTE_TEST`; `onTurnStart:493` → `ADRENALINE_GAIN` (delta somado ao +2); `addCondition:135` → `CONDITION_BLOCK` (cancel = não aplica, loga); ambiente (Queimando/Congelando/Envenenado) → `INCOMING_DAMAGE` com `damageType "ENV"`)
- Modify: `roll/service/RollService.java` (`testRoll` da ficha, fora de combate → `ATTRIBUTE_TEST` sem `participant`)
- Test: `combat/AttackServiceTest.java`, `combat/CombatServiceTest.java`, `combat/VitalServiceTest.java`, `sheet/RollServiceTest.java`

- [ ] **Step 1: Testes** (plugin falso por `Kind`): `iniciativaRecebeParcelaETreinado`, `ataqueRecebeParcelaDeTraco` (rótulo `"Traço: Falso"` no breakdown), `danoRecebidoComReducao` (5 − 1 = 4), `danoRecebidoMetade`, `feridaCanceladaPorTraco`, `reacaoComVantagem`, `contraTardioConsultaReacao`, `vontadeComVantagem`, `testeDeAtributoForaDeCombate`, `escapeComBonusDoPresoEDoQueAgarra`, `resistirEfeitoComParcela` (`detail "Derrubar"`), `adrenalinaExtraNoTurno` (+2+1), `condicaoBloqueada`, `paCostSobrescrito`.
- [ ] **Step 2:** FAIL → **Step 3:** implementar (parcelas entram como `RollPart`; vantagem somada antes de `RollRules.clampAdvantage`) → **Step 4:** suíte PASS.

### Task 12a: Plugins da onda 1 — Comuns e Raros

**Files:** Create em `trait/plugins/common/` e `trait/plugins/rare/` (uma classe `@Component` por traço, sem args no
construtor); Test: `backend/src/test/java/com/tatakai/manager/trait/plugins/OndaUmComunsRarosTest.java` (puro, sem
Spring); tirar as chaves de `TEXT_ONLY` em `TraitCoverageTest`.

Valores da spec §6 (cada linha = 1 classe + ≥1 teste com o número exato):

| Classe | Teste e asserção |
|---|---|
| `AltaEstaminaTrait` | `mods.breatheBonusSp == 2` |
| `ArrancadaExplosivaTrait` | `INITIATIVE`/SELF → parte +2 e flag `TRAINED` |
| `ElasticidadeMedianaTrait` | `ESCAPE`/SELF (`detail AGARRADO` e `IMOBILIZADO`) → +2 |
| `ForcaDeVontadeTrait` | `WILL`/SELF → advantage +1 |
| `PesFirmesTrait` | `RESIST_EFFECT` `Derrubar`/`Empurrar`/`Quebrar Base` → +2; `Atordoar` → nada |
| `ResistenciaCorporalTrait` / `ResistenciaMentalTrait` | `physicalBandShift`/`mentalBandShift == 1` |
| `SonoProfundoTrait` | `extraFatigueRecovery == 1` |
| `VelocidadeElevadaTrait` | `moveMeters == 1.5` |
| `AdrenalinaExplosivaTrait` | `ADRENALINE_GAIN`/SELF → parte +1 |
| `AmbidestroTrait` | `ambidextrous` |
| `CriatividadeTrait` | `forgeCostFactor == 2` |
| `FolegoSuperiorTrait` | `techniqueSpDiscount == 1` |
| `ForcaAnormalTrait` | `carryFactor == 2`, `ignoresHeavy` |
| `InstintoSelvagemTrait` | `REACTION DODGE` → +1; com Adrenalina no Fluxo (`VitalRules.tier != NONE`) também advantage +1 |
| `MentalmenteEstavelTrait` | `WILL` → adv +1 e +2; `ATTRIBUTE_TEST MEN` → +2 |
| `OssagemTrait` (parte 1) | `INCOMING_DAMAGE BLUNT` → reduction 1; `CUTTING` → nada |
| `PassoLeveTrait` | `moveMeters == 1.5` |
| `RecuperacaoRapidaTrait` | `restDieSteps == 1` |
| `ReflexosDeAutodefesaTrait` | `REACTION COUNTER` → adv +1 |
| `ResistenciaAFomeTrait` | `restQualitySteps == 1` |

- [ ] **Step 1:** Escrever os testes da tabela → FAIL.
- [ ] **Step 2:** Implementar as classes; `coverage()`/`note()` conforme as colunas "Automático"/"Texto" da §6 (PARTIAL quando a coluna Texto não está vazia).
- [ ] **Step 3:** `-Dtest='OndaUm*,TraitCoverageTest,TraitAgnosticCoreTest'` → PASS; suíte PASS.

### Task 12b: Plugins da onda 1 — Épicos, Lendários e Divino

**Files:** `trait/plugins/{epic,legendary,divine}/`; Test: `trait/plugins/OndaUmAltosTest.java`.

| Classe | Teste e asserção |
|---|---|
| `DuploEstiloTrait` / `TriploEstiloTrait` | `techniqueSlotsBonus` 1 / 2; juntos → 2 |
| `EquilibrioSuperiorTrait` (parte 1) | `RESIST_EFFECT Derrubar` → adv +1; `WILL detail "PQ 0"` → adv +1 |
| `EspiritoDeLutaTrait` (parte 1) | `ATTACK_DAMAGE` com HP 75%/50%/25%/12,5% → +1/+2/+4/+6; 80% → 0 |
| `GigantismoTrait` | `carryFactor 2`, `ignoresHeavy`, `weightModBonus 1`, `moveMeters -1.5` |
| `NanismoTrait` (parte 1) | `carryFactor 0.5` |
| `DecisivoTrait` (parte 1) | `paPerTurn == 1` |
| `GenioPerfeitoTrait` (parte 1) | `notebookSlotsBonus == mod(INT)` (3 + mod INT no total), `forgeSlots == 2` |
| `RegeneracaoSobreHumanaTrait` (parte 1) | `restFullHp` |
| `BiologiaSuperAvancadaTrait` (parte 1) | `noNonBombCollateral`, `fullRepeatDose`, `mutationsBonus 2` |
| `FisicoPerfeitoTrait` (parte 1) | `grants()` = 31 chaves (16 Comuns + 15 Raros da descrição); `noLimiter = {STR,DEX,CON,HP,SP}`; `restTreated`; `noAdrenaline` |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes. **Step 3:** suíte PASS (inclui `TraitCoverageTest`).

---

## Onda 2 — combate com estado, eventos e botões

### Task 13: Eventos de combate, estado e `CombatTraitPort`

**Files:**
- Create: `combat/service/CombatTraitPort.java` (implementa `TraitPort` sobre `VitalService`, `RollService`, `CombatService.spend` (tornar package-private ou mover para `VitalService`), `participants`, `timeline`)
- Modify: `combat/service/MartialService.java` (`fire:242`: primeira linha `traits.fire(TraitEvent.valueOf(event), ctx)` quando o nome existe em `TraitEvent`)
- Modify: `combat/service/CombatService.java` (`start:410` → `COMBAT_START` depois da iniciativa; `beginTurn:1475` → `resetUses(TURN)` + `TURN_START`; `endTurn:1413` → `TURN_END`; `endRound:1465` → `resetUses(ROUND)` + `ROUND_END`; `end:1623` → `COMBAT_END` antes do `martial.fire`)
- Modify: `combat/service/VitalService.java` (`onTurnStart:493`: `TURN_START` **antes** do sangramento; `applyHp:218`: `HP_THRESHOLD` ao cruzar 1/2, 1/4, 1/8 (`detail` "1/2"…); onde aplica `INCONSCIENTE` por HP/SP/PQ: `BEFORE_KNOCKOUT` (`Query`, cancel = não aplica); `addCondition` → `CONDITION_APPLIED`)
- Modify: `combat/service/AttackService.java` (`DODGE_FAIL` com `margin` = reação − ataque; `MISS` para o atacante; `WOUND_OPENED` onde abre Ferida, com `other` = quem abriu)
- Test: `combat/CombatServiceTest.java`, `combat/VitalServiceTest.java`, `combat/AttackServiceTest.java`, `trait/TraitStateTest.java`

- [ ] **Step 1: Testes**: `eventosNaOrdemDoTurno` (plugin falso grava: `COMBAT_START`, `TURN_START`, `TURN_END`, `ROUND_END`, `COMBAT_END`), `turnStartAntesDoSangramento` (plugin fecha 1 Ferida via port → sangramento usa Feridas − 1), `usosPorTurnoZeram`, `hpThresholdUmaVezPorPatamar`, `beforeKnockoutCancela` (sem `INCONSCIENTE`), `estadoPersisteComNovoMapa` (`TraitState.put` → `participant.getTraitState()` é outra instância com o valor), `dodgeFailTrazMargem`.
- [ ] **Step 2:** FAIL → **Step 3:** implementar → **Step 4:** suíte PASS.

### Task 14: Ativação em combate e front de combate

**Files:**
- Modify: `combat/entity/CombatAction.java` (+ `TRAIT("Traço")`)
- Modify: `combat/dto/request/CombatActionRequest.java` (+ `String traitKey, String traitAction, String option, Integer quantity` — `targetParticipantId` já existe; conferir)
- Modify: `combat/service/CombatService.act:511` (ramo `TRAIT`: participante da vez ou Mestre como hoje; `registry.actions` → ação existe e `available`, senão `InvalidCombatException` 400 com `reason`; `masterOnly` e não Mestre → `AccessDeniedException`; gasta PA/SP da ação via `spend`; `registry.use`; log "Traço: <nome> — <label>")
- Modify: `combat/dto/request/CreateAttackRequest.java` (+ `List<String> traitOptions`, ≤ 10, `^[A-Z_]+\.[A-Z_]+(:\d{1,2})?$`) → `Query.options`; `AttackService.declare` valida cada opção contra `actions` com `kind ATTACK_OPTION` (400 se não)
- Modify: `frontend/src/api/combat.js` (nada novo: `doAction`), `frontend/src/components/combat/ActionBar.jsx` (grupo "Traços" com `participant.traits[].actions` `BUTTON`; select de opção/alvo quando houver), `AttackBuilder.jsx` (caixas `ATTACK_OPTION`, número até `maxQuantity`), `CombatPanel.jsx`/`InitiativeTracker.jsx` (contadores)
- Test: `combat/CombatServiceTest.java`, `combat/AttackServiceTest.java`

- [ ] **Step 1: Testes**: `acaoDeTracoGastaCustoDoPlugin` (PA 1 do plugin; request não manda custo), `acaoInexistente400`, `acaoEsgotada400`, `opcaoInvalida400`, `masterOnlyJogador403`, `opcaoDeAtaqueInvalida400`, `opcaoDeAtaqueChegaNaQuery`.
- [ ] **Step 2:** FAIL → **Step 3:** implementar → **Step 4:** suíte PASS; `npm run build && npm run lint`.

### Task 15: Plugins de turno/rodada/recurso

**Files:** `trait/plugins/...`; Test: `trait/plugins/OndaDoisRitmoTest.java` (port falso que grava chamadas).

| Classe | Teste e asserção |
|---|---|
| `EstressadoTrait` | `ROUND_END` +1 até 6; `ATTACK_HIT` com `attribute DEX` e 4 pontos → +2; contador `ESTRESSE` max 6 |
| `AcumuloDeEstresseTrait` | `ROUND_END` +1, +2 se `GOT_HIT` na rodada; dano +Estresse; botão `ROMPER` só com 6 → próximo `ATTACK_DAMAGE` acertado no turno seguinte `diceFactor 2`; `TURN_END` desse turno → Estresse 0 + `DESORIENTADO` |
| `SangueEspessoTrait` | `TURN_START` com Feridas 2 → `port.closeWound` 1× |
| `RegeneracaoSobreHumanaTrait` (parte 2) | `TURN_START` HP < máx. → `roll("1d4")` (Fluxo `1d6`, Ápice `1d8`) + mod CON, `sp(-3)`, `closeWound`; SP < 3 → nada; botão `SUSPENDER` (Livre) alterna |
| `SemPresencaTrait` | 2 `ROUND_END` sem `HIT`/`GOT_HIT` → no `TURN_START` `addCondition FURTIVO`; `ATTRIBUTE_TEST CHA` → adv −1 |
| `CorpoDoCombatenteTrait` | da rodada 3, `GOT_HIT` com tipo → RD +1 no tipo (máx. 5; ao chegar a 5, `pendingOvercome(1)` uma vez por tipo); 2 `ROUND_END` em Estado Crítico → `pendingOvercome(1)` |
| `CoracaoDeAtletaTrait` | `spFloor = spMax/4 + mod CON`; `COMBAT_END` com SP −11 → `physicalFatigue(+2)` e SP 0; botão `RESPIRACAO` (Menor 2 PA, 1×/turno) → `sp(+metade de breatheRecovery)` |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes. **Step 3:** suíte PASS.

### Task 16: Plugins de presença e aura

**Files:** `trait/plugins/...`; Test: `trait/plugins/OndaDoisAuraTest.java`.

| Classe | Teste e asserção |
|---|---|
| `PresencaImponenteTrait` | `COMBAT_START`: `willTest` de cada inimigo ND 10+mod CAR; falhou → estado `SEM_ADR.<id>`; `ADRENALINE_GAIN` com role `ENEMY` e esse id no 1º turno → parte −2 (zera o ganho) |
| `ProvocadorTrait` | botão `PROVOCAR` (1 PA, ENEMY): falha na Vontade ND 10+mod CAR → estado `PROV.<id> = turno-limite`; `ATTACK_HIT` com self = provocado e other ≠ dono (role ENEMY) → −2; expira no fim do próximo turno do alvo |
| `LiderNatoTrait` | botão `COMANDO` (1 PA, 1×/rodada, ALLY): próxima `Query` qualquer do aliado (role ALLY) → +clamp(mod CAR, 1, 4) e consome |
| `IntuicaoDeFraquezasTrait` | botão `LEITURA` (2 PA, 1×/combate, ENEMY): `attributeTest INT ND 18`; sucesso → adv +1 em `ATTACK_HIT`/`REACTION` contra o alvo até o fim |
| `PresencaSerenaTrait` | `WILL` role ALLY: se mod CAR do dono > mod MEN do aliado → parte (diferença) e +2 sempre; `BEFORE_KNOCKOUT` de aliado com Vontade falha → 1×/combate refaz `willTest` (cancel se passar) |
| `EspiritoDeLutaTrait` (parte 2) | `HP_THRESHOLD "1/2"` → inimigos Vontade ND 12; falha → `ATTACK_HIT` contra o dono −1 (1/4: ND 14, −2; 1/8: ND 16, −3; o maior substitui) |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes. **Step 3:** suíte PASS.

### Task 17: Plugins de PA, ataque e escolhas de turno

**Files:** `trait/plugins/...`; Test: `trait/plugins/OndaDoisAtaqueTest.java`.

| Classe | Teste e asserção |
|---|---|
| `MaosRapidasTrait` | `PA_COST` `DRAW`/`RELOAD`/`COCK` 1º no turno → `paOverride 0`; 2º → nada |
| `FibraRapidaTrait` | `PA_COST MINOR_OFFENSIVE` 1º no turno → 1 |
| `BracosLongosTrait` | botão `GRANDES_BRACOS` (1 PA, 1×/turno) → só `log` |
| `CompassoInternoTrait` | após `HIT` de técnica no turno, `PA_COST` de técnica de outra família → 2 (Menor ofensiva) e `ATTACK_HIT` +2, 1×/turno; Sequência de técnica com `authorId == dono` → flag `SEQ_FULL` (o `AttackService.sequenceHit:1543` lê a flag para dano integral) |
| `DecisivoTrait` (parte 2) | `HIT` no próprio turno → `pa(+1)` até 2/turno; botão `SIMULTANEO` (1×/turno) → próximo `PA_COST` de ataque 0 e `REACTION` do alvo nesse 2º golpe adv −1 |
| `GlutaoTrait` | `COMBAT_START` Reserva = max(1, mod Peso); opção `GLUTAO.RESERVA` → `ATTACK_DAMAGE` +3 e `HIT` → `sp(+1)`, até 2/turno; `COMBAT_END` → `weightKg(-0.2 × gastos)` |
| `NascidoDosTrovoesTrait` | Cargas máx. 2+mod CON; botão `CARREGAR` (Menor, 2 SP, 1×/turno) +1; opção `NASCIDO_DOS_TROVOES.DESCARREGAR:n` em golpe desarmado → dano +`n`d6 e, n ≥ 3, `attributeTest CON ND 12+n` do alvo, falha → `DESORIENTADO` |
| `EquilibrioSuperiorTrait` (parte 2) | 1º `ATTACK_DAMAGE` acertado no turno → +max(1, mod Peso) |
| `FisicoPerfeitoTrait` (parte 2) | opção `FISICO_PERFEITO.AJUSTE:<ordem>`; `HIT` com Sobra (margem; sem reação = total − 10): a cada 3, 1 Ajuste (máx. 3) na ordem pedida (padrão Potência): Potência +1 dado (parte), Fluidez `pa(+1)` 1×/turno, Desequilíbrio `attributeTest` do alvo ND 12+mod FOR → `DERRUBADO` |
| `RegenteInternoTrait` | botão `MARCHA` (Livre, 1×/turno) com 6 opções; efeitos da tabela (Poupar +3 SP no `TURN_START`/−3 acerto; Guarda +3 reações/−3 dano; Atenção +3 Vontade/−3 acerto; Investida −3 reações e "+3 m / +2 ao fechar distância" só no log; Forçar +2 acerto +4 dano +3 SP; Cruzeiro nada); `techniqueSpDiscount 1` |
| `VinculoPsicomuscularTrait` | botão `NIVEL` 0–3 (Livre, 1×/turno): dano +mod MEN (×2 em 2–3), acerto +mod MEN em 3; em 3, golpe desarmado sobe um degrau de dano (`RollRules.Dice`, como o Dado Maior faz); `TURN_END` cobra 2/4/6 SP (metade em Estado Crítico), Feridas 0/1/2, nível 3 → +1 Desgaste no `COMBAT_END`; botão `ORDEM` (Livre, 1×/rodada, 3 SP ou 1 em nível ≥ 2) com `FIQUE_DE_PE` (`CONDITION_BLOCK` DESORIENTADO/ATORDOADO até o próximo turno) e `NAO_CAIA` (`WILL` de queda +mod MEN e adv +1) |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes. **Step 3:** suíte PASS.

### Task 18: Plugins de defesa, condições e agarre

**Files:** `trait/plugins/...`; Test: `trait/plugins/OndaDoisDefesaTest.java`.

| Classe | Teste e asserção |
|---|---|
| `OssagemTrait` (parte 2) | `DEFEND_SUCCESS` contra golpe desarmado → `hp(atacante, -max(1, mod CON))` |
| `MandibulaDeFerroTrait` | `CONDITION_BLOCK ATORDOADO` com `detail` região Queixo/Têmpora → cancel; `INCOMING_DAMAGE` de PQ em Ponto de Nocaute → −1 (mín. 1), 1×/rodada (o núcleo passa a perda de PQ como `Query` `detail "PQ"` em `basicKp:1431`/`VitalRules.kpLoss`) |
| `ToleranciaADorTrait` | Genitais: `CONDITION_BLOCK VULNERAVEL` e `WILL detail "Genitais"` → cancel/sucesso automático (flag `AUTO_PASS`) |
| `MenteCompartimentadaTrait` | botão `GUARDAR` (Livre, 2×/combate) com a condição ativa (VULNERAVEL, DESORIENTADO, ATORDOADO, PARALISADO) → `removeCondition` + `CONDITION_BLOCK` dela até o fim; `COMBAT_END` → `mentalFatigue(+2/+1)`; indisponível em Exaurido/Colapso mental |
| `AgarraoSupremoTrait` | `ESCAPE` role TARGET → flag `PRE_TEST_STR_<14+modFOR>` (o `escape` faz o teste antes da disputa); botão `ESPREMER` (Menor ofensiva 2 PA, ENEMY agarrado por ele) → `roll("1d6")` + mod FOR em `hp(alvo)` |
| `DeslocamentoAutoControladoTrait` | botão `DESMONTAR` (1×/turno): Agarrado (0 PA, 2 SP) / Imobilizado (Menor, 4 SP) → `removeCondition`; não se a origem é `ESTRANGULADO` |
| `ElasticidadeSuperiorTrait` | `RESIST_EFFECT`/`ESCAPE` com `detail` contendo "chave" ou "torção" (case-insensitive) → adv +1 |
| `MorfologiaEsguiaTrait` | `INCOMING_DAMAGE` após `DODGE_FAIL` corpo a corpo: margem ≤ 3 → `damageFactor 0.5`; 4–7 → 0.75; crítico (falha crítica) → nada |
| `PeleEspessaTrait` | `INCOMING_DAMAGE CUTTING` → reduction 3+mod CON; `OPENS_WOUND` cortante/perfurante não crítico com bruto ≤ 3+mod CON → cancel |
| `ResistenciaAmbientalTrait` | `INCOMING_DAMAGE ENV` → `damageFactor 0.5` |
| `VisaoPerifericaTrait` | `ATTACK_HIT` role TARGET com atacante `FURTIVO` → adv −1 (anula a vantagem); `REACTION` com atacante Furtivo → adv +1 (anula a desvantagem) |
| `ExtensaoDoCorpoTrait` | `SP_COST` de técnica armada → −2 (mín. 1); falha crítica armada → flag `KEEP_WEAPON` (o `AttackService` não solta) |
| `NanismoTrait` (parte 2) | `REACTION DODGE` contra atacante de categoria de altura maior (`heightM`) → +2; `ATTACK_DAMAGE` de Derrubada/Montinho/projeção → −2 no mod Peso (mín. 0) |
| `BiologiaVampiricaTrait` | botão `BEBER` (Menor ofensiva 2 PA, alvo agarrado com Ferida; mod CON+1 por combate, mín. 2): opção `HP` → `hp(+1d8+mod CON)`; opção `FOR` → estado `FOR +2` (máx. +10) e parte `mod(FOR+b) − mod(FOR)` nas `Query` com `attribute STR`; `WOUND_OPENED` por golpe desarmado dele → `hp(+2)` 1×/turno |
| `MemoriaMuscularProfundaTrait` (parte 1) | `HIT` → `MARCAS.<sourceId ou basic>` +1 (máx. 3); `MISS` → −1; `ATTACK_HIT` +1/+2/+3, `SP_COST` 0/−1/−2, `ATTACK_DAMAGE` +2 só em 3 |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes (+ as 3 pequenas leituras de flag no núcleo citadas acima, com teste no `AttackServiceTest`/`CombatServiceTest`: `preTesteDeForcaAntesDaDisputa`, `mantemArmaNaFalhaCritica`, `sequenciaComDanoIntegral`). **Step 3:** suíte PASS.

---

## Onda 3 — fora de combate

### Task 19: Estado da ficha, endpoint e eventos fora de combate

**Files:**
- Create: `sheet/service/SheetTraitPort.java` (métodos de combate lançam `IllegalStateException`)
- Create: `trait/service/TraitUseService.java`, `trait/controller/TraitController.java` (`POST /character-sheets/{sid}/traits/{characterTraitId}/use`), `trait/dto/TraitUseRequest.java` (`@NotBlank @Pattern("^[A-Z_]+$") String action, String option, Integer quantity`)
- Modify: `progression/service/TrainingService.java` (`train:179` → `TRAINING_GAIN` com `detail` = alvo e `amount` mutável antes de salvar a entrada; `rest:271` → `resetUses(REST)` + `REST`)
- Modify: `progression/service/ProgressionService.java` (`recordFight:115` → `FIGHT_RECORDED` por participante, `detail` = classificação)
- Modify: `build/service/CharacterBuildService.java` (`submit` → `BUILD_SUBMITTED` com `amount` = FOR dada pelos traços (camadas de `BuildRules`))
- Modify: `sheet/service/BombService.java` (ao concluir Ciclo → `BOMB_CYCLE_DONE`)
- Modify: `frontend/src/api/characterSheets.js` (`useTraitAction(sid, ctid, body)`), `CharacterSheetView.jsx` (`TraitItem`: botões `BUTTON` com `combat=false`, select de opção, `masterOnly` só para Mestre)
- Test: `trait/TraitUseServiceTest.java`, `sheet/TrainingServiceTest.java`, `progression/ProgressionServiceTest.java`, `build/CharacterBuildServiceTest.java`

- [ ] **Step 1: Testes**: `usoForaDeCombateDonoOuMestre` (outro jogador 403; NPC: só dono do NPC), `masterOnlyJogador403`, `acaoDeCombateForaDeCombate400`, `estadoDaFichaPersiste` (`character_traits.state` nova instância), `treinoAlteraGanho` (plugin +1 → entrada com ganho +1), `repousoZeraUsosPorRepouso`, `lutaFechadaDisparaEvento`, `envioDaConstrucaoDisparaEvento`. Publica `SheetUpdateMessage` (verificar `publisher` chamado).
- [ ] **Step 2:** FAIL → **Step 3:** implementar → **Step 4:** suíte PASS; `npm run build && npm run lint`.

### Task 20: Plugins da onda 3

**Files:** `trait/plugins/...`; Test: `trait/plugins/OndaTresTest.java`.

| Classe | Teste e asserção |
|---|---|
| `EstiloBasicoTrait` | `TRAINING_GAIN` com alvo `TECHNIQUE`/`GRADUATION`/base/maestria → amount +1 |
| `GeneticaUnicaTrait` | `TRAINING_GAIN STR/DEX/CON` → +1; `INT` → nada |
| `LongevidadeTrait` | botão `FIM_DO_MES` (`masterOnly`, opções STR/DEX/CON/HP/SP) → `adjustLimiter(campo, 5)`; 4ª vez no mesmo campo → indisponível (estado `LIM.<campo>` ≤ 15) |
| `MemoriaMuscularProfundaTrait` (parte 2) | `COMBAT_END` em encontro `REAL`/`LETHAL`: até 2 técnicas com 3 Marcas → `masteryPoints(id, 1)`; `TRAINING_GAIN` no mesmo alvo em 3 dias seguidos (o `detail` traz o dia; estado `SEQ.<alvo>`) → +1 a partir do 3º |
| `MusculosDensosTrait` | `BUILD_SUBMITTED` com `amount 12` → `adjustLimiter("STR", 12)` |
| `ReceptaculoTrait` | `BOMB_CYCLE_DONE` → estado `PENDENTE 1`; botão `MUTACAO` (opções = 19 mutações não escolhidas; limite max(2, mod CON+1) + `mutationsBonus`) grava `MUT.<id>`; automáticas: `TOLERANCIA` (flag lida pelo `BombService` no d20 da Pressão: adv), `MUSCULO_HORMONAL` (+5 Limitador escolhido na hora: sub-opção), `CORACAO_REDUNDANTE` (`breatheBonusSp +1`), `PRESSAO_UTIL` (`ATTACK_DAMAGE` +1 por 5 de Pressão, máx. +3), `PLAQUETAS_ATIVAS` (flag de cura dobrada lida em `CombatService.useItem` para Gaze/Kit de Cutman); demais = texto |
| `TreinoSombraSuperiorTrait` | botão `SOMBRA_RIVAL` (opção = rival da ficha) → Leitura do `Rival` +1 até 3 (port novo `rivalRead(UUID rivalId, int delta)` → `ProgressionService`) |
| `VontadeDeFerroTrait` | `FIGHT_RECORDED REAL/LETHAL` → `pendingOvercome(1 + extra)`; extra por Talento 30+/10–29/7–9/4–6/1–3 = 0/1/2/3/4 |
| `GenioPerfeitoTrait` (parte 2) | conclusão da Forja (evento `TRAINING_GAIN` com `detail "FORGE_DONE"` emitido em `MartialNotebookService`) → flag `NO_SKETCH` (técnica nasce fora de Esboço) |
| `FisicoPerfeitoTrait` (parte 3) | `TRAINING_GAIN` STR/DEX/CON → `amount × 2 + 1`; HP/SP → `× 2`; KP (pescoço) → `× 2`; `FIGHT_RECORDED REAL/LETHAL` → `pendingOvercome(2)` |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes (+ leituras de flag no núcleo com teste no serviço dono). **Step 3:** suíte PASS.

---

## Onda 4 — transformações e cópias

### Task 21: HP temporário e concessão temporária

**Files:**
- Modify: `combat/entity/EncounterParticipant.java` (+ `@Column(name="temp_hp", nullable=false, columnDefinition="integer not null default 0") int tempHp`), `upgrade.sql` (`ALTER TABLE public.encounter_participants ADD COLUMN IF NOT EXISTS temp_hp integer DEFAULT 0 NOT NULL;`), `schema.sql`
- Modify: `combat/service/VitalService.applyHp:218` (delta negativo consome `tempHp` primeiro; log "HP temporário"); `onCombatEnd` zera
- Modify: `TraitPort` (+ `tempHp(Actor, int)`), `CombatTraitPort`; `TraitRegistry.of(sheet, participant)` lê `GRANT.<KEY>` (valor = rodada final ≥ rodada atual)
- Modify: `combat/dto/response/EncounterResponse.java` (+ `tempHp`), `frontend/.../InitiativeTracker.jsx` (mostra "+N temp")
- Test: `combat/VitalServiceTest.java` (`danoConsomeHpTemporarioPrimeiro`: temp 5, dano 8 → temp 0, HP −3), `trait/TraitRegistryTest.java` (`concessaoTemporariaValeAteRodada`)

- [ ] **Step 1:** Testes → FAIL. **Step 2:** implementar. **Step 3:** suíte PASS; front build/lint.

### Task 22: Lutador Sonâmbulo e Monstrificação

**Files:** `trait/plugins/epic/LutadorSonambuloTrait.java`, `trait/plugins/legendary/MonstrificacaoTrait.java`;
Test: `trait/plugins/OndaQuatroTransformacaoTest.java`.

| Classe | Teste e asserção |
|---|---|
| `LutadorSonambuloTrait` | 1º `BEFORE_KNOCKOUT` → cancel sem teste, estado `TRANSE = 4` rodadas, recupera PQ max(2, máx/2), SP máx/2 e, se causa HP, HP = máx/4; quedas seguintes: `willTest ND 16 + 2×(n−2)`, `TRANSE = 2`, recuperações de 1/4 (PQ mín. 1); `BEFORE_KNOCKOUT` durante Transe → não cancela; `TURN_START` decrementa e, em 0, `addCondition INCONSCIENTE`; em `LETHAL` causa HP: não intercepta Dano Massivo (o núcleo já mata antes) |
| `MonstrificacaoTrait` | botão `FORMA` (Menor, 1×/combate, só em Estado Crítico) → `tempHp(máx/4)`, `FORMA = 2 + Estágio`; `TURN_START` na forma → `hp(1d6 + mod CON + 2×Estágio)` e `closeWound`; partes de FOR/CON +6+2×Estágio (diferença de mod) e RD 1+Estágio contra BLUNT/CUTTING/PIERCING; Soco acertado → +1d6 e `openWounds(alvo,1)`; fim → `physicalFatigue(+2)`, `MARCAS +1`; botão de ficha `MUTACAO` (10 opções; grau +1 até 3, `MARCAS +1`); a cada 3 Marcas `ESTAGIO +1` (máx. 4) e pendência `VT` com botão de ficha (FOR +2 / CON +2 / HP máx +6 / SP máx +6 via `attribute`/`maxResource`); efeitos numéricos das 10 mutações por grau (+1 na forma, até 4): Carapaça RD BLUNT 2×G; Espinhos `hp(atacante, -1d4×G)` em `GOT_HIT` desarmado; Órgãos `TURN_START` `hp(+2×G)`; Crânio −G de PQ (mín. 1); Pulmão `sp(+2×G)`; Sangue Ácido `hp(atacante, -1d6×G)` em `WOUND_OPENED` desarmado; Articulações `ESCAPE` +2×G; Garganta `ESCAPE` estrangulamento +2×G; Anatomia `ATTACK_HIT` localizado role TARGET −G; Couro `INCOMING_DAMAGE ENV` ×0,5 |

- [ ] **Step 1:** Testes → FAIL. **Step 2:** Classes. **Step 3:** suíte PASS.

### Task 23: DNA Assimilasse

**Files:** `trait/plugins/legendary/DnaAssimilasseTrait.java`; Test: `trait/plugins/OndaQuatroDnaTest.java`.

- [ ] **Step 1: Testes**:
  - `coletaComTesteDeConstituicao`: botão de ficha `COLETAR` com opção `<KEY>:<FRESCOR>` (só chaves de traços `PHYSICAL` de raridade ≤ Épico com plugin; frescor `QUENTE|HORA|DIA`) → `attributeTest CON` ND 12/15/18 (adv +1 / 0 / −1); sucesso → `GENE.<KEY> = 1`; falha → `physicalFatigue(+1)`; Genoteca cheia (max(3, 2+mod CON)) → indisponível.
  - `expressarConcedeTraco`: botão de combate `EXPRESSAR` (Menor; opção = gene; SP 2/4/6 por raridade; duração 4/3/2 rodadas +1 com Maturação ≥ 1) → estado de combate `GRANT.<KEY> = rodada + duração` e `RECARGA.<KEY>` (2/3/4, −1 com Maturação ≥ 2, mín. 1); máx. 2 ao mesmo tempo; Maturação 3 → SP metade.
  - `maturacaoNoFimDeLutaReal`: `COMBAT_END` REAL/LETHAL → genes expressos `GENE.<KEY> +1` até 4 (valor = maturação + 1).
- [ ] **Step 2:** FAIL. **Step 3:** Classe. **Step 4:** suíte PASS (`TEXT_ONLY` final = só os 19 da onda 0).

### Task 24: Fechamento

**Files:** `AGENTS.md` (seção nova "Traços como plugins" curta: módulo, contrato, encaixes, como criar um traço, sync/backup), `docs/superpowers/specs/2026-12-05-tracos-plugins-design.md` (marcar o que mudou na implementação, se algo mudou).

- [ ] **Step 1:** `cd backend && JAVA_HOME=~/.jdks/jbr-21.0.11 ./mvnw test` → todos verdes; anotar o novo total no AGENTS (§0 e §7/§8).
- [ ] **Step 2:** `cd frontend && npm run build && npm run lint` → sem erro.
- [ ] **Step 3:** Conferir `TraitCoverageTest.TEXT_ONLY` == as 19 chaves da §6 marcadas "0" (Acrobata, Altura Superior, Audição Melhorada, Corpo Equilibrado, Empatia Nata, Força Elevada, Inteligência Elevada, Memória Fotográfica, Olfato Melhorado, Olhar Frio, Pernas Longas, Pescoço Grosso, Sedutor, Talentoso, Visão Melhorada, Charlatão, Conhecimentos Gerais, Cópia Básica, Gene Ancestral).
- [ ] **Step 4:** Conferência visual da ficha e do combate (skill `run`): um traço AUTO, um com botão, um "Só texto", um "Fora do catálogo".
