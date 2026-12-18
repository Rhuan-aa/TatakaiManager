# Plano — Afinidade com NPCs e registro único de módulos (05/12/2026)

Spec: `docs/superpowers/specs/2026-12-05-afinidade-e-modulos-design.md` (decisões, auditoria dos 121 módulos e
perguntas abertas). As partes A e B são independentes e podem ir em ramos separados.

**Comandos**
- Todos os testes: `cd backend && JAVA_HOME=$HOME/.jdks/jbr-21.0.11 ./mvnw -q test` (hoje: 996 verdes)
- Uma classe: `cd backend && JAVA_HOME=$HOME/.jdks/jbr-21.0.11 ./mvnw -q test -Dtest=NomeDoTest`
- Front: `cd frontend && npm run build && npm run lint`

**Regras do ciclo** (todas as tarefas): escrever o teste e vê-lo **falhar**; implementar o mínimo; rodar a classe;
rodar a suíte inteira antes de fechar a tarefa. Os testes são Mockito, como os vizinhos. Domínio e mensagens em
pt-BR. Commits: Conventional Commits em português, **sem trailer `Co-Authored-By`** (AGENTS §10). Não reverter as
mudanças não commitadas da árvore.

Caminhos curtos: `main/` = `backend/src/main/java/com/tatakai/manager/`, `test/` =
`backend/src/test/java/com/tatakai/manager/`.

---

## PARTE A — Afinidade

### A1. Interação com exigência de afinidade e técnica ensinada (Mongo)

Arquivos: `main/npc/entity/TechniqueRef.java` (novo), `main/npc/entity/NpcInteraction.java`,
`main/npc/dto/request/NpcInteractionDto.java`, `main/npc/service/NpcService.java` (`toInteractions` ~353,
`toInteractionDtos` ~361), `main/sheet/service/CharacterSheetService.java` (~958), `test/npc/NpcServiceTest.java`.

1. **Teste** (`NpcServiceTest`):
   - `criarNpcGuardaAfinidadeETecnica`: `CreateNpcRequest` com uma interação
     `new NpcInteractionDto("Treino","Kata",null,(short)1, 3, new TechniqueRef(artId, MoveKind.TECHNIQUE, "Oi-Zuki"))`.
     O `Npc` salvo (captor no `npcRepository.save`) tem `affinityRequired == 3` e `teaches` igual ao enviado; o
     `NpcResponse.interactions().get(0)` devolve os dois campos.
   - `interacaoSemAfinidadeContinuaValida`: o construtor de 4 argumentos dá `affinityRequired == null` e
     `teaches == null`.
2. Implementar:
   ```java
   // npc/entity/TechniqueRef.java
   public record TechniqueRef(@NotNull UUID artId, @NotNull MoveKind kind,
                              @NotBlank @Size(max = 100) @Pattern(regexp = "^[^<>]*$") String name) {}
   ```
   `NpcInteraction`: os campos `Integer affinityRequired` e `TechniqueRef teaches`, e o construtor explícito
   `NpcInteraction(String type, String name, String description, short idlePointCost)` (para os 5 usos atuais).
   `NpcInteractionDto`: os componentes `@Min(1) @Max(10) Integer affinityRequired` e `@Valid TechniqueRef teaches`,
   e o construtor de 4 argumentos que delega com `null, null`. Os três mapeamentos copiam os campos novos.
3. Rodar `-Dtest=NpcServiceTest`, depois a suíte.

### A2. Tabela `npc_affinities` e limpeza

Arquivos: `main/npc/entity/NpcAffinity.java`, `main/npc/repository/NpcAffinityRepository.java` (novos),
`main/npc/service/NpcService.java` (construtor e `removeFromCampaign` ~200),
`main/campaign/service/CampaignDeletionService.java` (`STATEMENTS`), `backend/src/main/resources/db/upgrade.sql`,
`backend/src/main/resources/schema.sql`, `test/npc/NpcServiceTest.java`.

1. **Teste** `removerNpcDaCampanhaApagaAfinidades`: depois de `removeFromCampaign`,
   `verify(affinityRepository).deleteByCampaignNpcId(assoc.getId())`, antes do `campaignNpcRepository.delete`
   (`InOrder`).
2. Implementar:
   - `NpcAffinity`, no molde de `sheet/entity/NpcSheetVisibility`: `@ManyToOne CampaignNpc campaignNpc`,
     `@ManyToOne CampaignMember campaignMember`, `@Column(nullable=false) short level`, `Instant updatedAt`
     (`@PrePersist @PreUpdate`), `@UniqueConstraint(columnNames={"campaign_npc_id","campaign_member_id"})`.
   - Repositório: `List<NpcAffinity> findByCampaignNpc_Campaign_Id(UUID campaignId)`,
     `Optional<NpcAffinity> findByCampaignNpcIdAndCampaignMemberId(UUID cnId, UUID memberId)`,
     `void deleteByCampaignNpcId(UUID cnId)`.
   - `NpcService` injeta o `NpcAffinityRepository` (atualizar o `new NpcService(...)` do teste) e chama
     `deleteByCampaignNpcId` antes de apagar a associação.
   - `CampaignDeletionService.STATEMENTS`: acrescentar
     `"delete from npc_affinities where campaign_npc_id in (select id from campaign_npcs where campaign_id = :c)"`
     **antes** de `delete from campaign_npcs …` e de `delete from campaign_members …`.
   - `upgrade.sql` (antes do `COMMIT`, no estilo do arquivo) e `schema.sql`:
     ```sql
     CREATE TABLE IF NOT EXISTS public.npc_affinities (
         id uuid NOT NULL, campaign_npc_id uuid NOT NULL, campaign_member_id uuid NOT NULL,
         level smallint NOT NULL, updated_at timestamp(6) with time zone,
         CONSTRAINT npc_affinities_pkey PRIMARY KEY (id),
         CONSTRAINT uk_npc_affinity UNIQUE (campaign_npc_id, campaign_member_id),
         CONSTRAINT fk_npc_affinity_cnpc FOREIGN KEY (campaign_npc_id) REFERENCES public.campaign_npcs(id),
         CONSTRAINT fk_npc_affinity_member FOREIGN KEY (campaign_member_id) REFERENCES public.campaign_members(id));
     ```
3. Suíte verde.

### A3. Listar e ajustar a afinidade (Mestre)

Arquivos: `main/npc/service/NpcAffinityService.java`, `main/npc/controller/NpcAffinityController.java`,
`main/npc/dto/request/SetAffinityRequest.java`, `main/npc/dto/response/AffinityResponse.java` (novos),
`test/npc/NpcAffinityServiceTest.java` (novo).

Assinaturas:
```java
public record SetAffinityRequest(@NotNull @Min(0) @Max(10) Integer level) {}
public record AffinityResponse(UUID npcId, UUID userId, String userName, int level) {}

@Service public class NpcAffinityService {
    NpcAffinityService(NpcAffinityRepository affinities, CampaignNpcRepository campaignNpcs,
                       CampaignMemberRepository members, NpcRepository npcs, CharacterSheetRepository sheets,
                       CharacterTechniqueService techniques, ApplicationEventPublisher events);
    @Transactional(readOnly = true) List<AffinityResponse> list(UUID campaignId, UUID requesterId);
    @Transactional AffinityResponse set(UUID campaignId, UUID npcId, UUID userId, int level, UUID requesterId);
    /** Nível do membro com o NPC da associação; 0 sem linha. */
    public int levelOf(UUID campaignNpcId, UUID memberId);
}
```
Controller: `GET /campaigns/{campaignId}/affinities` e `PUT /campaigns/{campaignId}/npcs/{npcId}/affinities/{userId}`
(`@Valid SetAffinityRequest`, 200).

1. **Testes** (`NpcAffinityServiceTest`):
   - `mestreAjustaCriaLinhaEPublicaNpcs`: sem linha → `save` com `level 4`; `events.publishEvent` recebe
     `CampaignUpdateMessage(cid, "NPCS", npcId)`; a resposta traz `level 4` e o nome do usuário.
   - `mestreAjustaAtualizaLinhaExistente`: com a linha em 2 → a mesma entidade vai a 7 (upsert, sem duplicar).
   - `jogadorNaoAjusta`: requester PLAYER → `AccessDeniedException`.
   - `alvoQueNaoEJogador`: `userId` do Mestre ou de quem não é membro → `MemberNotFoundException`.
   - `npcNaoAssociado`: → `NpcNotFoundException`.
   - A faixa 0..10 fica no DTO (`@Min/@Max`, 400 pelo `MethodArgumentNotValidException`), sem guarda duplicada no
     service e sem teste unitário para ela.
   - `mestreListaTodas`: duas linhas de jogadores diferentes → as duas.
   - `jogadorListaSoAsSuasESoNpcVisivel`: linhas dele (NPC visível e NPC oculto) e de outro jogador → só a dele do
     NPC visível.
   - `levelOfSemLinhaEZero`.
2. Implementar. Para o nome: `member.getUser().getName()`. O `requireMembership`/`requireCampaignMaster` é uma
   cópia local, como nos outros services (AGENTS §4.1).
3. Suíte verde.

### A4. Agendamento respeita a afinidade

Arquivos: `main/timeskip/service/BookingService.java` (`buildNpcBooking` ~133-168, construtor),
`test/booking/BookingServiceTest.java` (setup ~83 e casos).

1. **Testes**:
   - `jogadorAbaixoDaAfinidadeNaoAgenda`: interação com `affinityRequired 5`, `levelOf → 3` →
     `InvalidBookingException` com "Afinidade insuficiente"; `bookingRepository.save` nunca chamado.
   - `jogadorNoNivelAgenda`: `levelOf → 5` → salva.
   - `interacaoSemExigenciaNaoConsultaAfinidade`: `verifyNoInteractions(affinityService)`.
   - `mestreIgnoraAfinidade`: role MASTER, nível 0 → salva.
   - `npcOcultoContinua404AntesDaAfinidade`: NPC oculto, jogador → `NpcNotFoundException`, sem consultar a afinidade.
2. Implementar: injetar o `NpcAffinityService` (atualizar o `new BookingService(...)` do teste). Depois de achar a
   interação:
   ```java
   Integer need = interaction.getAffinityRequired();
   if (need != null && role == Role.PLAYER) {
       UUID memberId = memberRepository.findByCampaignIdAndUserId(campaignId, requesterId).orElseThrow().getId();
       int level = affinityService.levelOf(association.getId(), memberId);
       if (level < need) throw new InvalidBookingException(
               "Afinidade insuficiente com " + npc.getName() + ": precisa " + need + ", tem " + level);
   }
   ```
   (Usar o repositório de membros que o `BookingService` já tem; se ele não tiver, injetar o
   `CampaignMemberRepository`.)
3. Suíte verde.

### A5. Corrigir a avulsa "De uma arte" (rolava sem módulos) e extrair `grantFromCatalog`

Arquivos: `main/martial/service/CharacterTechniqueService.java` (`learnLoose` 272-309),
`test/sheet/CharacterTechniqueServiceTest.java`.

1. **Testes**:
   - `avulsaDeUmaArteGuardaAMontagem`: `learnLoose(sid, new LearnLooseRequest(artId, TECHNIQUE, "Oi-Zuki"))` → a
     `CharacterTechnique` salva tem `techniqueAssembly` com as mesmas variações do catálogo (mesmo `name`, mesmos
     itens).
   - `baseAvulsaDeUmaArteGuardaAMontagem`: idem com `BASE` → `baseAssembly`.
   - Os testes de `learnLoose` que já existem continuam verdes.
2. Implementar:
   ```java
   /** Avulsa copiada do catálogo, com a montagem (sem ela a rolagem perde os módulos). */
   SheetMartialResponse grantFromCatalog(Ctx c, UUID artId, MoveKind kind, String name, TechniqueState state,
                                         String taughtBy, String action) { ... }
   ```
   Ela faz `findMove`, procura a `ArtTechnique`/`ArtBase` de mesmo nome na `MartialArt`, checa a duplicata avulsa
   (400) e salva com `techniqueAssembly`/`baseAssembly` = a peça do catálogo. O ramo `artId` de `learnLoose` passa a
   chamar `grantFromCatalog(c, req.artId(), req.kind(), req.name(), c.master() ? IN_TRAINING : REQUESTED, null,
   c.master() ? "ADD_LOOSE_TECHNIQUE" : "REQUEST_LOOSE_TECHNIQUE")`. Para o A6, expor
   `public SheetMartialResponse grantFromNpc(UUID sheetId, UUID requesterId, UUID artId, MoveKind kind, String name,
   String npcName)`, que faz `load` e chama `grantFromCatalog(..., IN_TRAINING, npcName, "LEARN_FROM_NPC")`.
3. Suíte verde.

### A6. Aprender a técnica ensinada pelo NPC

Arquivos: `main/npc/service/NpcAffinityService.java` (`learn`), `main/npc/controller/NpcAffinityController.java`
(`POST /character-sheets/{sheetId}/techniques/npc`), `main/npc/dto/request/LearnFromNpcRequest.java` (novo),
`test/npc/NpcAffinityServiceTest.java`.

```java
public record LearnFromNpcRequest(@NotNull UUID npcId, @NotBlank @Size(max = 100) String interaction) {}
@Transactional public SheetMartialResponse learn(UUID sheetId, LearnFromNpcRequest req, UUID requesterId);
```
1. **Testes**:
   - `aprendeNoNivelEntraEmTreino`: ficha do jogador, interação `affinityRequired 3` com `teaches`, nível 3 →
     `techniques.grantFromNpc(sheetId, requesterId, artId, TECHNIQUE, "Oi-Zuki", "Sensei")` chamado.
   - `abaixoDoNivelRecusa`: nível 2 → `InvalidCharacterSheetException` ("Afinidade insuficiente"); `grantFromNpc`
     nunca chamado.
   - `interacaoSemTecnica`: → 400 "Esta interação não ensina técnica".
   - `npcOcultoParaJogador404`: → `NpcNotFoundException`.
   - `mestreUsaAfinidadeDoDonoDaFicha`: requester Mestre; o nível consultado é o do `sheet.getCampaignMember()`.
   - `fichaDeNpcRecusa`: `sheet.isNpcSheet()` → 400.
   - `outraFichaDoMesmoJogadorTambemAprende`: duas fichas do mesmo membro, nível suficiente → as duas chamadas
     passam (a afinidade é do membro; a duplicata é checada por ficha no `grantFromCatalog`).
2. Implementar: carregar a ficha (`CharacterSheetNotFoundException`), a campanha pela ficha, a associação,
   `Npc` no Mongo, a interação pelo nome (400 se não existir) e `levelOf(association.getId(),
   sheet.getCampaignMember().getId())`. A checagem de dono/Mestre fica com o `load` dentro de `grantFromNpc`.
3. Suíte verde.

### A7. Front

Arquivos: `frontend/src/api/npcs.js`, `frontend/src/api/characterTechniques.js`,
`frontend/src/components/sheet/ArtMovePicker.jsx` (novo, extraído do `LooseAdder` de `MartialPanel.jsx` ~335-385),
`frontend/src/components/sheet/MartialPanel.jsx`, `frontend/src/components/npc/InteractionListEditor.jsx`,
`frontend/src/components/npc/AffinityBar.jsx` (novo), `frontend/src/components/npc/NpcSection.jsx`,
`frontend/src/components/booking/SlotGrid.jsx` (~405-450), `frontend/src/pages/campaign/CampaignDetail.jsx` (~25).

1. API: `listAffinities(cid)` → `GET /campaigns/${cid}/affinities`; `setAffinity(cid, nid, uid, level)` → `PUT`;
   `learnFromNpc(sheetId, body)` → `POST /character-sheets/${sheetId}/techniques/npc`.
2. `ArtMovePicker({ catalog, onPick })`: os dois `<select>` (arte → técnica/base) que hoje estão no `LooseAdder`;
   `onPick({artId, kind, name})`. O `LooseAdder` passa a usá-lo, sem mudar o comportamento.
3. `InteractionListEditor`: para cada interação, a checkbox **"Exige afinidade"** (marcada → `<input type=number
   min=1 max=10>`, padrão 1; desmarcada → `affinityRequired: null`) e **"Ensina técnica"** com o `ArtMovePicker`
   (o catálogo vem de `listArts(campaignId)`) e um botão "remover" (`teaches: null`).
4. `AffinityBar({ level, onChange })`: o `.meter` com `aria-valuenow`, de 0 a 10, mais o texto "Afinidade N/10".
   Com `onChange`, mostra −/+ (desabilitados em 0 e 10). Ícones SVG, sem emoji.
5. `CampaignDetail`: guarda `affinities` (estado), carrega com os NPCs e recarrega no handler de `NPCS`. Repassa ao
   `NpcSection`, ao `SlotGrid` e às fichas.
6. `NpcSection`: no card, o jogador vê a própria barra. No modal de detalhe, o Mestre vê uma linha por jogador
   (`listMembers`, só os PLAYER), cada uma com `AffinityBar` editável (`setAffinity`). Cada interação mostra "Exige
   afinidade N" e "Ensina: <nome>", com "disponível" ou "bloqueada".
7. `SlotGrid`: a interação com `affinityRequired > meuNivel` sai **desabilitada** com o rótulo "Afinidade N" (o
   Mestre não é bloqueado).
8. `MartialPanel` → `LooseAdder`: o modo novo **"Ensinada por NPC"** lista `npcs.flatMap(n => n.interactions
   .filter(i => i.teaches))` com nível = afinidade do dono da ficha. Disponível → botão "Aprender"
   (`learnFromNpc`); bloqueada → "precisa afinidade N (tem M)".
9. `npm run build && npm run lint` verdes. Conferir com screenshot (memória "UI brutalista": `.label/.hint/.well`).

### A8. Documentação

`AGENTS.md`: nova seção curta "Afinidade com NPCs" (tabela, rotas, regra do agendamento, aprender, por membro) e as
linhas da tabela "Colunas novas sem migração" (`npc_affinities`). `PLANO_FICHA_DIGITAL.md`: o contrato numa seção
nova (§56).

---

## PARTE B — Registro único de módulos e correções

Ordem: B1-B3 montam o registro sem mudar comportamento (exceto o bug #103, que sai de graça e tem teste próprio).
B4-B16 são as correções e automações, cada uma com teste antes. Os números `#n` são as linhas da tabela da spec.

### B1. Enum `MartialModule` com as 121 constantes + teste catálogo ↔ registro

Arquivos: `main/catalog/service/rules/MartialModule.java` (novo), `test/catalog/MartialModuleTest.java` (novo).

1. **Teste** `catalogoIgualAoRegistro`: `new ObjectMapper().readTree(getClass().getResourceAsStream(
   "/catalog/modules.json"))`. Para cada nó, `MartialModule.of(Target.valueOf(appliesTo), name)` está presente. O
   número de constantes é 121. Não há duas constantes com o mesmo `(target, label)`.
2. **Teste** `valorPeloRotuloOuPorUnidade`:
   - `ENRAIZADO.value(item("Enraizado +4", qty 2, cost 2))` = 4.
   - `ENRAIZADO.value(item(label null, qty 2, cost 2))` = 4 (2 unidades × 2).
   - `CARGA.value(item(null, qty 3, cost 3))` = 6.
   - `CALEJAMENTO.value(item("Calejamento 2 contundente", 2, 4))` = 2.
   - `CALEJAMENTO.value(item(null, 2, 4))` = 2 (custo 2 por ponto).
   - `PRECISAO.total([qty 2, qty 2])` = 3 (teto).
   - Item não afim: `GUARDA.value(item(null, qty 3, cost 3, nonAffine=true))` = 2.
3. Implementar o enum como na spec B.4: campos `label, target, stage, perUnit, max, status, note`.
   - **Sem `note`:** as 82 constantes OK usam `Status.AUTO`, salvo os avisos de ficha da regra seguinte.
   - **`Status.INFO`:** #11-13, 17, 30, 34, 74-76, 81, 92, 114.
   - **`Status.PARTIAL`:** #29, 61, 117.
   - **Os demais** viram `AUTO` à medida que B4-B16 fecham.
   - **`note` de ficha:** os módulos de stage `ON_HIT/AFTER/REACTION/DECLARE/TURN/RESIST` têm uma frase curta tirada
     da tabela do livro (ex.: Derrubar: "ao acertar: FOR ou DES do alvo contra o teste; Derrubado + dano de
     Derrubada").
   - **`value`:** número do rótulo (`BaseRules.value`, mover para cá e manter um delegate). Sem número:
     `units × perUnit`, com `units = max(1, (|cost| − (nonAffine?1:0)) / max(1, |custo do catálogo|))`.
     O custo do catálogo também entra na constante (`catalogCost`).
4. `-Dtest=MartialModuleTest` verde; suíte verde (nada mais usa o enum ainda).

### B2. Trocar os literais pelas constantes (comportamento igual)

Arquivos: `main/catalog/service/rules/ModuleRules.java`, `main/catalog/service/rules/AssemblyRules.java`
(`REQUIRES` e os `names.contains("…")`), `main/combat/service/rules/BaseRules.java`,
`main/combat/service/rules/TechniqueRules.java`, `main/combat/service/rules/EffectRules.java` (chaves do mapa
`MartialModule.X.label`), `main/roll/service/RollProfileService.java`, `main/combat/service/AttackService.java`,
`main/combat/service/CombatService.java`, `main/combat/service/VitalService.java`.

1. **Teste** `MartialModuleTest.semLiteralDeModulo` (falha agora): varre `Path.of("src/main/java")`. Nenhuma linha
   casa a regex `(has|hasModule|find|startsWith)\([^)]*"(<nomes do catálogo, com Pattern.quote, unidos por |>)"`,
   fora de `MartialModule.java`.
2. Trocar, arquivo por arquivo, rodando a suíte a cada um:
   - `ModuleRules.has(items, "X")` → `MartialModule.X.in(items)`; `find(items, "X")` → `X.find(items)`.
   - `profiles.hasModule(s, t, var, "X")` → `profiles.hasModule(s, t, var, MartialModule... ms)`. O "começa com"
     vira lista explícita: `ROMPER_GUARDA_ARMADA, ROMPER_GUARDA_DESARMADA`; `TARDIA, TARDIA_2, TARDIA_3` em
     `minRound`; `IMPACTO_NA_CABECA` em `headImpactAndPower`.
   - `BaseRules.Profile`: `hasModule("X")`/`sum("X", …)` recebem a constante. `Item.module` vira `MartialModule`
     (`profile()` resolve com `MartialModule.of(BASE, nome)` e descarta o que não é módulo).
   - `TechniqueRules.has(items, "X")` → constantes; `"Gatilho"` → `GATILHO.in || GATILHO_RARO.in`.
   - `ModuleRules.breath`: `FOLEGO_SO_SP` e `FOLEGO` (o alias "Golpe no Fôlego" fica como `label.startsWith`
     documentado, porque é nome antigo de seed, não constante).
3. Apagar `ModuleRules.has(List, String)` e o `hasModule(..., String prefix)`; o compilador acusa as sobras.
4. **Atenção:** em `BaseRules.continuousAbsorb()`, a constante `ABSORCAO_BASE` tem `label = "Absorção"`. O
   comportamento muda (bug #103) e o teste da B3 cobre isso.
5. Suíte verde, com `semLiteralDeModulo` passando.

### B3. Teste de uso e bug #103 (Absorção de base)

Arquivos: `test/catalog/MartialModuleTest.java`, `test/combat/BaseRulesTest.java`.

1. **Teste** `BaseRulesTest.absorcaoDoCatalogoReduzPq`: `BaseRules.profile("Bunker", List.of(item("Absorção")),
   false).continuousAbsorb()` é `true`. **Escrever este teste antes de começar a B2** e vê-lo falhar; ele passa
   quando a B2 troca o literal pela constante. Não usar `git stash`: a árvore tem mudanças não commitadas que não
   são nossas.
2. **Teste** `MartialModuleTest.automaticosTemCodigo`: toda constante com `status != INFO` aparece como
   `MartialModule.<NOME>` (ou `import static … .<NOME>`) em algum `.java` de `src/main/java` fora do enum. Se
   faltar alguma, a mensagem lista as constantes. Esperado: verde depois da B2, salvo as constantes ainda SEM EFEITO
   (#15, 94, 106-108, 110, 112, 115, 116), que ficam `Status.INFO` até a sua tarefa e então viram `AUTO`.
3. Suíte verde.

### B4. Máximos na montagem (#14, #31, #88 e demais com `max`)

Arquivos: `main/catalog/service/rules/AssemblyRules.java`, `test/catalog/AssemblyRulesTest.java`.

1. **Testes**: variação com `Precisão` qty 4 → issue "Precisão no máximo 3"; base com `Guarda +4 em Defender` →
   issue "Guarda no máximo +3"; Precisão 3 → sem issue.
2. Implementar: em `validateVariation` e `checkBase`, para cada constante com `max > 0`, se `total` sem teto
   (`rawTotal`) passa do `max` → issue. **Não** recusar seeds: `checkTechnique` só avisa (já é assim), e o envio de
   arte do jogador já bloqueia com issues.
3. Rodar também o seed: `python3 scripts/notion_seed.py` não muda nada (só confere). Os testes do catálogo seguem
   verdes.

### B5. Bug #99 — Avanço Pesado não soma com Massa no dano

Arquivos: `main/combat/service/AttackService.java` (945-949), `test/combat/AttackServiceTest.java`.

1. **Teste** `avancoPesadoNaoSomaComMassaNoDano`: base com `Avanço Pesado`, técnica com `Investida` e `Massa`
   (rótulo "Massa no dano") que acerta → nenhum evento "Avanço Pesado" e o dano não inclui `takedownDamage`. Com
   "Massa no acerto" → soma (caso de controle).
2. Implementar: `ModuleRules.massOnDamage(List<AssemblyItem>)` = tem `MASSA` e o rótulo/nota não diz "acerto".
   É a mesma leitura de `massDamage`, mas olha a presença do módulo, não o valor (Peso 0 também conta). No
   AttackService, somar o Avanço Pesado só se `!ModuleRules.massOnDamage(items)`. Teste unitário extra em
   `test/combat/ModuleRulesTest.java`: `massOnDamage` com "Massa no dano" = true e com "Massa no acerto" = false.
3. Suíte verde.

### B6. Bug #49 — Sufocar vira Estrangulado

Arquivos: `main/combat/service/rules/EffectRules.java` (entrada `Sufocar`), `main/combat/service/AttackService.java`
(`applyEffect` 1656-1713), `test/combat/AttackServiceTest.java`, `test/combat/EffectRulesTest.java`.

1. **Testes**:
   - `EffectRulesTest.sufocarTipoPeloRotulo`: `EffectRules.strangleType(item("Sufocar sanguíneo"))` = `BLOOD`;
     sem tipo = `AIR` (padrão de Q-B9).
   - `AttackServiceTest.sufocarAplicaEstrangulado`: técnica de Controle com `Sufocar` que acerta e o alvo não resiste →
     condição `ESTRANGULADO` no alvo com `sourceParticipantId` = atacante, `note` = `AIR`, expiração `MANUAL`.
     Nenhum `SUFOCANDO`.
2. Implementar: `Kind.STRANGLE` novo no `EffectRules` (`Effect(Kind.STRANGLE, null, Attribute.CON, null, null)`).
   No `applyEffect`, `case STRANGLE -> grappleHold(e, tp, GrappleRules.STRANGLED, src, EffectRules.strangleType(it)
   .name())`, mais o registro. O resto (perda por turno, manter, soltar, desmaio) já está em `VitalService.strangled`
   e no `CombatService` (`MAINTAIN`/`RELEASE`).
3. Suíte verde.

### B7. #27 Pressão Fixa: atributo da técnica e teste único

Arquivos: `main/combat/service/rules/EffectRules.java` (`nd`), `main/combat/service/AttackService.java`
(`applyEffects` 1481-1518), `test/combat/EffectRulesTest.java`, `test/combat/AttackServiceTest.java`.

1. **Testes**:
   - `EffectRulesTest.pressaoFixaUsaAtributoDaTecnica`: `nd(18, true, modDex = 3)` com o atributo passado → 13.
   - `AttackServiceTest.pressaoFixaComAtributoAlternativo`: técnica com `Atributo Alternativo` (DES no teste) e
     `Pressão Fixa` → o motivo da rolagem de resistência traz "vs 10 + mod(DES)".
   - `AttackServiceTest.pressaoFixaDoisEfeitosUmTeste`: técnica com `Derrubar` e `Desorientar` → **uma** chamada de
     `rollCalc` de resistência. Se o alvo resiste, nenhum dos dois entra; se falha, os dois entram.
2. Implementar:
   - `nd(int attackTotal, boolean fixed, int attrMod)`: quem chama passa o mod. de
     `ModuleRules.altAttribute(items)?.attribute()`, ou FOR.
   - Com `fixed` e mais de um Efeito com resistência, resolver `resists` uma vez, com o atributo do 1º Efeito (ou
     o efeito nomeado no rótulo da Pressão Fixa), e reusar o booleano.
3. Suíte verde.

### B8. #60-63 Efeitos armados pelo mesmo caminho

Arquivos: `main/combat/service/AttackService.java` (`armedModules` 1322-1352; chamadas em 985 e 1048).

1. **Testes**:
   - `desarmarNoDadoSoComDezessete`: item `Desarmar` com `onDie = true` e natural 12 → a arma do alvo continua em
     mãos, sem rolagem de resistência.
   - `desarmarComCriticoImplacavelNaoResiste`: crítico + `Crítico Implacável` → `DROPPED` sem rolagem.
   - `quebrarArmaComPressaoFixa`: ND = 10 + FOR no motivo da resistência.
2. Implementar: `armedModules` recebe `boolean implacable, int nd` (calculados como em `applyEffects`; extrair um
   helper `EffectCtx effectCtx(attSheet, tech, variation, atk, items)` usado pelos dois) e checa
   `EffectRules.triggers(it.isOnDie(), atk.naturalD20(), atk.critical())` por item.
3. Suíte verde.

### B9. #51 Interromper sem o aviso falso

Arquivos: `main/combat/service/AttackService.java` (`reactionAftermath` 2279-2288).

1. **Teste** `interromperNaoPedeAplicacaoManual`: reação com técnica que tem `Interromper` e sucesso → nenhum evento
   com "aplicar manualmente".
2. Implementar: `if (MartialModule.INTERROMPER.label.equals(it.getModule())) continue;` antes do `EffectRules.of`.
3. Suíte verde.

### B10. #15 Ponto Vital

Arquivos: `main/roll/service/RollProfileService.java` (`localized` 630-635, chamada em 206),
`test/roll/RollProfileServiceTest.java`.

1. **Testes**:
   - `pontoVitalZeraPenalidadeNaRegiao`: técnica (catálogo mockado) com o item "Ponto Vital no Fígado"; `Opts` com
     `region "Fígado"`, `regionPenalty -4` → parcela "Ponto Vital (Fígado): ignora a penalidade" de valor 0, e
     nenhuma parcela −4.
   - `pontoVitalOutraRegiaoMantemPenalidade`: `region "Têmpora"` → −4.
   - `basicoNaoTemPontoVital`: Soco com região → −4 (o básico não muda).
2. Implementar: `localized(Opts o, List<AssemblyItem> items)`. A região do rótulo é o texto depois de "Ponto Vital"
   e de "no/na/em"; a comparação usa `VitalRules.normalizeRegion(...).contains(...)`. O básico e a arma passam
   `List.of()`.
3. Constante `PONTO_VITAL` → `Status.AUTO`. Suíte verde.

### B11. #89/#95 Escopo por tipo na rolagem da ficha

Arquivos: `main/roll/service/RollProfileService.java` (`forRequest` 136-160), `test/roll/RollProfileServiceTest.java`.

1. **Teste** `fichaAplicaPrecisaoDaBasePorTipo`: base com "Precisão +1 em Derrubada"; técnica de uma arte com
   `martialType "Derrubada"`; `RollTestRequest` DETAILED com `baseId` → parcela "Precisão (base: …)" +1.
2. Implementar: para `TECHNIQUE` no modo detalhado, `attackType = MartialRules.type(art.getMartialType())` da arte
   da técnica (`t.getCharacterArt()` → `martialArtRepository.findById`). Avulsa → `null`, como hoje.
3. Suíte verde.

### B12. #104 Calejamento por tipo de dano

Arquivos: `main/combat/service/rules/BaseRules.java` (`calejo`, `scope`), `main/roll/service/RollProfileService.java`
(`calejo(sheet, baseId)` 585), `main/combat/service/AttackService.java` (805, 823, 903, 2091, 2108),
`test/combat/BaseRulesTest.java`.

1. **Testes** (`BaseRulesTest`):
   - "Calejamento 3 contundente": `calejo("BLUNT")` = 3 e `calejo("SLASH")` = 0.
   - "Calejamento 2" sem tipo: vale 2 para BLUNT, SLASH e PIERCE.
   - "Calejamento 1 cortante": `calejo("SLASH")` = 1.
   - `calejo("FIRE")` = 0 sempre (não é dano físico).
2. Implementar: `Item` ganha `String damageType` (do rótulo: contundente→BLUNT, cortante→SLASH, perfurante→PIERCE;
   null = todos). `calejo(String type)` soma os que casam. RPS: `calejo(sheet, baseId, type)`. Nas chamadas do
   AttackService, `type = weapon == null ? "BLUNT" : weapon.damageType()`; no contra-ataque, a arma de quem
   contra-ataca (`defenderWeapon(rsh)`), ou BLUNT.
3. Suíte verde.

### B13. #109 Penalidade "fora de", #94 Atributo Alternativo de base, #90 Leitura de Estilo no acerto

Arquivos: `main/combat/service/rules/BaseRules.java`, `main/roll/service/RollProfileService.java` (`basic` 349-370,
`baseHit` 537-545), `main/combat/service/AttackService.java` (reação 2012-2013 e `withSituation`),
`test/combat/BaseRulesTest.java`, `test/roll/RollProfileServiceTest.java`, `test/combat/AttackServiceTest.java`.

1. **Testes**:
   - `BaseRulesTest.penalidadeForaDaFamilia`: "Penalidade −2 fora de socos e chutes" → `basicPenalty(SOCO)` = 0 e
     `basicPenalty(JOELHADA)` = −2.
   - `RollProfileServiceTest.atributoAlternativoDeBaseNoBasico`: base "Atributo Alternativo: chutes", DES 40, FOR 20
     → Chute com dano "DES (base: …)" no lugar de "FOR"; Soco continua FOR.
   - `AttackServiceTest.leituraDeEstiloNoAcerto`: base do atacante "Leitura de Estilo no acerto contra Derrubada",
     alvo com base de arte de Derrubada → vantagem +1 no ataque. Rótulo "Leitura de Estilo contra Derrubada em
     Esquiva" → só na Esquiva.
2. Implementar:
   - `Item` ganha `Set<MartialRules.Family> families`: quando o rótulo tem "fora de" ou o módulo é Atributo
     Alternativo, `MartialRules.attackSpecs(List.of(label))`.
   - `Profile.basicPenalty(Family f)`: Penalidade com famílias e `f` fora delas.
   - `Profile.altDexFamilies()`: as famílias do Atributo Alternativo.
   - RPS `basic`: troca a parcela FOR por DES se `MartialRules.family(b)` estiver nas famílias; soma `basicPenalty`
     em `baseHit` quando for básico.
   - `Profile.readsOnHit(MartialType defender)` e `readsAgainst(MartialType, ReactionType)`.
   - **Técnicas ficam fora** até a resposta da Q-B6; a constante fica `PARTIAL`, com o aviso "na técnica, o Mestre
     aplica".
3. Suíte verde.

### B14. Reduções de base: #116 Exaustiva, #115 Reação Proibida, #110 Agressão Obrigatória, #112 Posição

Arquivos: `main/combat/service/rules/BaseRules.java`, `main/combat/service/VitalService.java` (`onTurnStart` ~501),
`main/combat/service/AttackService.java` (`options` 689-708, `techReason` 2146), `main/combat/service/CombatService.java`
(`CHANGE_BASE` ~732, `endTurn` 1413), `test/combat/VitalServiceTest.java`, `test/combat/AttackServiceTest.java`,
`test/combat/CombatServiceTest.java`, `test/combat/BaseRulesTest.java`.

1. **Testes**:
   - `VitalServiceTest.exaustivaCobraUmSpPorTurno`: na base Exaustiva, SP 5 → 4 no início do turno, com evento.
     SP 0 → a base cai (`activeBaseId` null) e o registro diz "sem fôlego para manter a base".
   - `BaseRulesTest.reacaoProibidaPeloRotulo`: "Reação Proibida: Esquiva" → `forbidden()` = {DODGE}.
   - `AttackServiceTest.reacaoProibidaFicaIndisponivel`: opções do alvo → DODGE `available=false`, com o motivo
     "Base X: Reação Proibida". Responder DODGE → 400.
   - `AttackServiceTest.agressaoObrigatoriaSoContra`: só COUNTER e NONE disponíveis.
   - `CombatServiceTest.agressaoSemAtacarPerdeBase`: `next-turn` sem `PendingAttack` do participante na rodada → a base
     cai. Com um ataque declarado (não cancelado) → a base fica.
   - `CombatServiceTest.baseNoChaoExigeEstarNoChao`: CHANGE_BASE para base "Posição: no chão" em pé → 400; Derrubado →
     ok. "Posição: em pé" Derrubado → 400.
2. Implementar:
   - `Profile.exhausting()`, `forbidden()` (`BaseRules.scope` do rótulo → `ReactionType`), `mandatoryAggression()`,
     `position()` (`STANDING|GROUND|null`).
   - `options` junta as restrições ao `available`/motivo de cada `Option`; `respond` já recusa opção indisponível.
     Confirmar e, se não recusar, acrescentar a checagem.
   - `endTurn`: busca `attacks.findByEncounterIdAndAttackerIdAndStatus` (ou o equivalente com o round) para a
     Agressão.
3. As constantes viram `AUTO`. Suíte verde.

### B15. #106-108 Exclusivas de base

Arquivos: `main/combat/service/rules/BaseRules.java`, `main/combat/service/AttackService.java` (`checkModules` 406-432),
`test/combat/AttackServiceTest.java`, `test/combat/BaseRulesTest.java`.

1. **Testes**:
   - "Exclusiva de Tipo: Trocação": técnica de arte de Derrubada → 400 "Base X: só técnicas de Trocação"; técnica de
     Trocação → ok; Soco básico → ok.
   - "Exclusiva de Arte: Boxe": técnica de Muay Thai → 400; técnica emprestada que o Boxe hospeda
     (`borrowedFrom` + arte Boxe) → ok.
   - "Exclusiva de Técnicas: Jab, Cruzado, Gancho" (rótulo ou nota): "Uppercut" → 400; "Jab" → ok.
2. Implementar: `Profile.exclusiveType()` (escopo), `exclusiveArt()` (texto após ":"), `exclusiveTechniques()`
   (separado por vírgula ou "e"). `checkModules` recebe a base (`profiles.baseProfile`) e, **só para
   `RollSourceType.TECHNIQUE`**, compara com `attackTypeOf`, `techArtName` (+ `borrowedFrom` hospedado) e o nome. O
   básico passa (Q-B7).
3. Suíte verde.

### B16. Avisos: rolagem da ficha e do combate mostram os módulos

Arquivos: `main/catalog/service/rules/MartialModule.java` (`notes`), `main/roll/service/RollProfileService.java`
(`forRequest`), `main/combat/service/AttackService.java` (`withModules` 1637-1653, `declare` ~372),
`test/roll/RollProfileServiceTest.java`, `test/catalog/MartialModuleTest.java`, `test/combat/AttackServiceTest.java`.

1. **Testes**:
   - `MartialModuleTest.notasDaFicha`: itens [Derrubar, Precisão, Alcance Médio, livre "Ginga" com nota "x"] → em
     `notes(TECHNIQUE, items, false)` entram "Derrubar: …", "Alcance Médio: …" e "Ginga: efeito único (o Mestre
     aplica) — x"; Precisão não entra (é numérica). Em `notes(..., true)` entram só "Alcance Médio: …" e "Ginga…".
   - `RollProfileServiceTest.rolagemDaFichaMostraAvisos`: `forRequest` de uma técnica com Derrubar → `hit` contém a
     parcela de valor 0 com "Derrubar:" e o total não muda.
   - `AttackServiceTest.declaracaoRegistraAvisoDeExigePosicao`: técnica com "Exige Posição" → evento na linha do tempo
     "Exige Posição: confirme a condição antes de usar"; a declaração não é recusada.
2. Implementar:
   - `forRequest` (só ficha): para TECHNIQUE, `calc.with(..., hit + notes.map(n -> part("HIT", n, 0)), ...)`.
   - `withModules` (combate): `notes(..., true)` como parcelas 0.
   - `declare`: um `log` para cada nota de `DECLARE` com `Status.INFO`.
   - **Front:** nada novo. A parcela 0 já aparece no detalhamento (mesmo padrão de "Abertura (vantagem)").
     Conferir em `RollReveal` que parcelas 0 com texto longo quebram linha (screenshot).
3. Suíte verde. `npm run build && npm run lint`.

### B17. Documentação

`AGENTS.md`:
- §4.1 "Receitas": "módulo novo = constante em `MartialModule` + código que a usa; o `MartialModuleTest` acusa o que
  faltar".
- §11: uma linha na lista de armadilhas: "módulo por literal de texto → usar a constante".
- Atualizar §21-§24 onde citam `ModuleRules.has`.

`PLANO_FICHA_DIGITAL.md`: seção nova (§57) com a tabela final da auditoria. Quem resolver as perguntas Q-B* atualiza
a linha correspondente.

---

## Verificação final

1. `cd backend && JAVA_HOME=$HOME/.jdks/jbr-21.0.11 ./mvnw -q test`: os 996 testes anteriores + os novos, todos verdes.
2. `cd frontend && npm run build && npm run lint`: verdes.
3. Manual (dev, `scripts/dev_fixtures.py`):
   - O Mestre põe "Exige afinidade 3" + "Ensina: Oi-Zuki" no NPC.
   - O jogador1, com afinidade 2, vê a interação bloqueada e o servidor recusa o agendamento (400 por curl).
   - O Mestre sobe a afinidade para 3; a tela do jogador atualiza sozinha (WS `NPCS`).
   - O jogador agenda; na ficha, "Ensinada por NPC" → Aprender → a técnica entra em treino; um TREINO no TimeSkip
     soma progresso.
4. Rolar pela ficha uma técnica com Ponto Vital e região: a penalidade some. Uma técnica com Derrubar mostra o aviso.
   Em combate, uma base com Absorção tira 1 PQ a menos.
