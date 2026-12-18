# Afinidade com NPCs e registro único de módulos — design (05/12/2026)

Duas entregas independentes. Base: `main` com as mudanças não commitadas da árvore (consumíveis/bombas, peso,
limitadores, quebras de linha), que não são revertidas. Modo enxuto: reaproveitar o que já existe e não inventar
regra. O plano de execução, com as tarefas em ordem TDD, está em `docs/superpowers/plans/2026-12-05-afinidade-e-modulos.md`.

---

## PARTE A — Afinidade com NPCs

### A.1 Decisões (do usuário; não reabrir)

- Nível **0 a 10**, de **cada jogador com cada NPC**, mostrado numa **barra própria**.
- **Só o Mestre** ajusta, à mão.
- Na configuração de uma **interação** do NPC há uma checkbox "Exige afinidade" e o valor necessário. Abaixo do
  nível, a interação fica **bloqueada** na tela e o servidor **recusa o agendamento**.
- A interação pode **ensinar uma técnica**: quando o jogador chega no nível, a técnica fica **disponível para treinar**.

### A.2 Por membro, não por ficha

`CharacterSheet.campaignMember` é `@ManyToOne` (§52: um jogador pode ter várias fichas). A afinidade fica no
**`CampaignMember`** (o jogador na mesa), e não numa ficha, por três motivos:

1. **O agendamento não conhece ficha.** `Booking` guarda `user`, não ficha. `BookingService.book` só consegue
   verificar afinidade por membro (`campaignId` + `userId` → `CampaignMember`).
2. "De cada player com aquele NPC" é a relação do jogador com o NPC. Ela não muda quando o jogador troca de ficha.
3. O Mestre ajusta um número por jogador, não um por ficha.

**O que isso implica ao treinar numa ficha:** a técnica liberada pela afinidade pode ser aprendida em **qualquer
ficha daquele jogador** na campanha. Cada ficha aprende e treina por conta própria: aprender na ficha A não coloca a
técnica na ficha B, e o progresso de treino de uma não conta para a outra. Duas fichas do mesmo jogador podem
aprender a mesma técnica; cada uma faz o seu treino.

### A.3 Modelo

**Tabela nova `npc_affinities`** (Postgres, entidade `npc/entity/NpcAffinity`, no molde de `NpcSheetVisibility`):

| coluna | tipo | nota |
|---|---|---|
| `id` | uuid PK | `@GeneratedValue` |
| `campaign_npc_id` | uuid NOT NULL, FK `campaign_npcs` | a associação campanha↔NPC (o NPC é global, a afinidade é da campanha) |
| `campaign_member_id` | uuid NOT NULL, FK `campaign_members` | o jogador |
| `level` | smallint NOT NULL | 0..10 (validado no DTO e no service) |
| `updated_at` | timestamp | `@PrePersist`/`@PreUpdate` |

`UNIQUE (campaign_npc_id, campaign_member_id)`. Sem linha = nível **0**.

Prender a linha em `campaign_npc_id` deixa a limpeza natural: **remover o NPC da campanha zera a afinidade**,
assim como já apaga os agendamentos dele (`NpcService.removeFromCampaign`). Excluir a campanha apaga as linhas
(`CampaignDeletionService.STATEMENTS`, antes de `campaign_npcs` e `campaign_members`).

**Interação do NPC (Mongo, sem migração):** `NpcInteraction` ganha dois campos opcionais:

- `Integer affinityRequired`: `null` = sem exigência; 1..10 com a checkbox marcada.
- `TechniqueRef teaches`: `null` = não ensina. `TechniqueRef(UUID artId, MoveKind kind, String name)` é um `record`
  novo em `npc/entity/`, usado também no DTO. Ele aponta para uma técnica ou base de uma **arte do catálogo**
  (global ou da campanha), o mesmo trio que o modo "De uma arte" das avulsas já usa (`LearnLooseRequest(artId,
  kind, name)`).

  Por que não `LooseMove` nem uma técnica da ficha do NPC: `LooseMove` é da campanha e o NPC é global (acervo do
  dono, várias campanhas). A ficha do NPC pode ser "leve" e não ter técnicas. A arte do catálogo existe nos dois
  casos e já tem tela de escolha.

A técnica liberada pela afinidade tem a mesma exigência da interação: fica disponível com
`nível >= (affinityRequired ?? 0)`. Interação que ensina sem exigir afinidade ensina a qualquer jogador; é escolha do
Mestre.

`NpcInteractionDto` ganha os mesmos dois campos (`@Min(1) @Max(10) Integer affinityRequired`, `@Valid TechniqueRef
teaches`) e mantém um construtor de 4 argumentos para não quebrar os 7 usos atuais. `NpcInteraction` ganha um
construtor de 4 argumentos pelo mesmo motivo (5 usos). Os mapeamentos em `NpcService.toInteractions`/
`toInteractionDtos` e `CharacterSheetService` (linha ~958) copiam os campos novos.

### A.4 API

| Método | Rota | Body | Resposta | Regras |
|---|---|---|---|---|
| GET | `/campaigns/{cid}/affinities` | — | `AffinityResponse[]` | Membro. Mestre: todas as linhas. Jogador: só as próprias e só de NPC **visível** (NPC oculto não aparece) |
| PUT | `/campaigns/{cid}/npcs/{nid}/affinities/{uid}` | `{level: 0..10}` | `AffinityResponse` | Só o Mestre (403). NPC não associado → 404. `uid` não é PLAYER da campanha → 404 (`MemberNotFoundException`). Faz upsert e publica `NPCS` no canal `campaign` |
| POST | `/character-sheets/{sid}/techniques/npc` | `{npcId, interaction}` | `SheetMartialResponse` | Dono da ficha ou Mestre. Detalhes em A.6 |

`AffinityResponse = {npcId, userId, userName, level}`. Classes novas: `NpcAffinityService` e
`NpcAffinityController` no módulo `npc`. `SetAffinityRequest(@NotNull @Min(0) @Max(10) Integer level)` e
`LearnFromNpcRequest(@NotNull UUID npcId, @NotBlank @Size(max=100) String interaction)`.

### A.5 Agendamento bloqueado

Em `BookingService.buildNpcBooking`, **depois** de achar a interação (a ordem atual fica: associação → oculto = 404
→ `bookable` → interação inexistente = 400):

```
if (role == PLAYER && interaction.getAffinityRequired() != null) {
    int level = affinity(association.getId(), memberOf(campaignId, requesterId));
    if (level < required) throw new InvalidBookingException(
        "Afinidade insuficiente com " + npc.getName() + ": precisa " + required + ", tem " + level);
}
```

- NPC oculto continua dando **404 antes** de qualquer checagem de afinidade, para não revelar que ele existe.
- O Mestre não tem afinidade e não é bloqueado.
- 400 (`InvalidBookingException`) segue o padrão das outras recusas de regra do agendamento.
- **Se a afinidade cair depois**, os agendamentos já feitos ficam; só os novos são recusados.

Tela (`SlotGrid`): a interação com `affinityRequired > meu nível` aparece **desabilitada**, com o texto
"Afinidade N". O cliente só espelha a regra; quem decide é o servidor.

### A.6 Técnica liberada pela afinidade

**Como o Mestre liga:** no `InteractionListEditor`, junto da checkbox de afinidade, há "Ensina técnica" com o
seletor arte → técnica/base. Esse seletor é o do modo "De uma arte" do `LooseAdder` (`MartialPanel.jsx` ~335),
extraído para `components/sheet/ArtMovePicker.jsx` e usado nos dois lugares.

**Como aparece para o jogador:**
- No detalhe do NPC, a interação mostra "Ensina: <nome>", com "disponível" ou "bloqueada: afinidade N".
- Na ficha, aba Artes Marciais, o `LooseAdder` ganha o modo **"Ensinada por NPC"**. Ele lista as técnicas que os
  NPCs visíveis ensinam, calculadas no cliente a partir de `listCampaignNpcs` (que já traz as interações) e de
  `listAffinities`. As disponíveis têm o botão "Aprender"; as bloqueadas mostram o nível que falta.
  O Mestre vê a lista com a afinidade do dono da ficha.

**Como entra em treino:** `POST /character-sheets/{sid}/techniques/npc` (`NpcAffinityService.learn`):
1. A ficha existe e é de jogador (ficha de NPC → 400). O requester é o dono ou o Mestre; quem verifica é o
   `load()` do `CharacterTechniqueService`.
2. O NPC está associado à campanha da ficha. Se está oculto e o requester é jogador → 404.
3. A interação existe e tem `teaches` → senão 400 "Esta interação não ensina técnica".
4. Afinidade do **membro dono da ficha** `>= (affinityRequired ?? 0)` → senão 400 "Afinidade insuficiente".
5. Cria a avulsa direto em **`IN_TRAINING`**, sem pedido ao Mestre: ao configurar a interação, o Mestre já
   aprovou. `taughtBy` = nome do NPC; o log de atividade grava `LEARN_FROM_NPC`. Avulsa repetida → 400, como no
   `learnLoose`.

O treino segue o fluxo atual, sem nada novo: treino solo `TREINO` com alvo `TECHNIQUE` no TimeSkip
(`TrainingService` → `CharacterTechniqueService.applyTraining`) ou o `train` do Mestre. Ao completar o PT, a técnica
vira ACTIVE (ou STORED se não houver espaço).

**Reaproveitamento e bug corrigido junto:** hoje `learnLoose` com `artId` (`CharacterTechniqueService.java:278-280`)
grava a avulsa **sem a montagem**. Como `RollProfileService.catalog()` devolve `techniqueAssembly` quando
`characterArt == null`, essa técnica rola **sem nenhum módulo** (dado 1d4, sem Precisão, sem efeitos). A correção
copia a `ArtTechnique`/`ArtBase` do catálogo para `techniqueAssembly`/`baseAssembly`. A criação da avulsa vira um
método do pacote, `grantFromCatalog(Ctx, artId, kind, name, state, taughtBy, action)`, usado pelo `learnLoose` e pelo
`learn` do NPC.

**Se a afinidade cair depois:** o que **já está na ficha fica**, em treino ou aprendido, e o treino continua. Tirar
uma técnica destruiria progresso, e o Mestre pode removê-la à mão (`removeTechnique`). A queda só bloqueia **novos**
"Aprender" e **novos** agendamentos. Se o usuário preferir que a queda pause o treino, ver a pergunta Q-A1.

### A.7 Tempo real, export/import, visibilidade

- **WebSocket:** mudar a afinidade publica `CampaignUpdateMessage(campaignId, "NPCS", npcId)`, o mesmo tipo do
  `NpcService.notifyNpcs`. No front, o handler de `NPCS` do `CampaignDetail` também recarrega `listAffinities`. O
  evento leva só `{type, id}`: o jogador recarrega e recebe só as próprias linhas, então nada vaza.
- **Export/import da ficha:** a afinidade é do membro e **não entra** no `.tatakai.json`. A técnica aprendida é uma
  avulsa comum e sai como as outras.
- **Visibilidade por seção do NPC:** a afinidade não é seção da ficha do NPC. A exigência aparece na própria
  interação. Com a seção `INTERACTIONS` oculta, a ficha do NPC não mostra interações; a Agenda usa
  `NpcSummaryResponse.interactions`, que não depende da seção, como hoje. NPC oculto não aparece em `affinities` para o
  jogador e dá 404 em agendar e aprender.
- **Banco:** `CREATE TABLE IF NOT EXISTS public.npc_affinities` acrescentado à mão em `db/upgrade.sql`, no estilo do
  gerado (tabela, unique e FKs idempotentes), e também em `schema.sql`. Regenerar o arquivo pelo
  `scripts/gen_upgrade_sql.py` dá o mesmo resultado.

### A.8 Barra de afinidade

`components/npc/AffinityBar.jsx` usa o `.meter` que a ficha já usa (`CharacterSheetView.jsx:89`), com 10 divisões.
- **Jogador:** a própria barra no card do NPC e no detalhe.
- **Mestre:** no detalhe do NPC, uma linha por jogador da campanha (`listMembers`), cada uma com a barra e os botões
  −/+ (o `Stepper` da ficha). Cada clique faz o PUT.

---

## PARTE B — Módulos de técnica: auditoria e registro único

### B.1 Fontes e método

Para cada um dos 121 itens de `catalog/modules.json`, li a regra do livro
(`contexto/sistema/SISTEMA/Criação Marcial …md`, linhas 74-343; `Danos Especiais …md`) e o código que trata o item:
o caminho até o efeito, e não só o grep do nome. A coluna **Ficha** diz o que a rolagem da ficha mostra
(`RollService.testRoll` → `RollProfileService.forRequest/technique`). A coluna **Combate** diz o que o motor faz.

Atalhos de caminho (todos em `backend/src/main/java/com/tatakai/manager/`): **AS** `combat/service/AttackService.java`,
**CS** `combat/service/CombatService.java`, **VS** `combat/service/VitalService.java`, **RPS**
`roll/service/RollProfileService.java`, **MR** `catalog/service/rules/ModuleRules.java`, **ER**
`combat/service/rules/EffectRules.java`, **BR** `combat/service/rules/BaseRules.java`, **TR**
`combat/service/rules/TechniqueRules.java`, **WR** `combat/service/rules/WeaponRules.java`.

Status: **OK** (o que é automatizável funciona), **PARCIAL** (funciona em parte ou diverge do livro), **SEM EFEITO**
(nenhum código lê o módulo), **BUG** (o código tenta e erra).

Fatos que valem para várias linhas:
- **Sem grade nem distância tática.** Alcance, deslocamento, "adjacente" e "linha" não são verificados. O texto das
  regras posicionais é marcado como *posicional*.
- **Rolagem da ficha:** só **Dado Maior, Precisão, Massa, Atributo Alternativo, Golpe Pesado e a arma (Versátil/Arma
  Única)** mudam números. A base entra se o modo detalhado informar `baseId`, mas **o escopo por tipo é ignorado**,
  porque `forRequest` passa `attackType = null` (RPS:138-140). Nenhum outro módulo aparece na rolagem da ficha, nem
  como aviso.
- **Bug transversal:** a avulsa "De uma arte" (`learnLoose` com `artId`) não guarda a montagem e rola sem módulos
  (A.6).

### B.2 Tabela de auditoria (121)

#### Potência (técnica)

| # | Módulo | Livro | Ficha | Combate | Status |
|---|---|---|---|---|---|
| 1 | Dado Maior | +1 degrau de dado (0..8) | RPS:182,233 (`RollRules.diceScale`); armada: Dado Adicional RPS:230-231 | idem (via `calcFor` AS:2373) | OK |
| 2 | Atributo Alternativo | DES/INT no lugar da FOR, no dano **ou** no teste | RPS:194-215 (`MR.altAttribute` MR:64-70) | idem | PARCIAL: rótulo sem "teste/acerto" vira dano com DES (o rótulo "Atributo Alternativo" puro dos seeds); Pressão Fixa ignora o atributo trocado (ver #27) |
| 3 | Fôlego | o dano também vai ao SP | — | AS:991-1009 (`MR.breath` MR:48-56); Sequência AS:1562-1575 | OK |
| 4 | Fôlego (só no SP) | o dano vai ao SP em vez do HP | — | AS:999-1001 | OK |
| 5 | Dano Persistente | metade de novo no próximo turno; +1 turno por ponto | — | AS:1010-1011 → AS:1616-1627; VS:586-590 | OK |
| 6 | Impacto na Cabeça | +1 PQ quando o golpe já tiraria PQ | — | RPS:333-346 → `VitalRules.kpLoss` (só região de cabeça) AS:1014 | OK |
| 7 | Massa | mod. de Peso no dano **ou** metade (máx. 3) no acerto | RPS:202-203, 219-220 | idem | OK (a interação com Avanço Pesado é o bug #99) |
| 8 | Montinho | +1d4+Peso; o lutador termina no chão | — | AS:951-961, 1101; Sequência AS:1552-1556 | OK |
| 9 | Arremesso | dano de Arremesso pelo chão | — | AS:1513-1515 → AS:1521-1535 (`MR.throwDice`) | OK |
| 10 | Cravar | Arremesso sempre em chão duro | — | AS:1514, MR:143-155 | OK |

#### Execução (técnica)

| # | Módulo | Livro | Ficha | Combate | Status |
|---|---|---|---|---|---|
| 11 | Alcance Médio | sobe o alcance | — | — | SEM EFEITO (*posicional*) |
| 12 | Alcance Longo | idem | — | — | SEM EFEITO (*posicional*) |
| 13 | Alcance Muito Longo | idem | — | — | SEM EFEITO (*posicional*) |
| 14 | Precisão | +1 no teste por ponto (máx. 3) | RPS:183, 201 | idem | OK (o máximo 3 não é validado na montagem) |
| 15 | Ponto Vital | ignora a penalidade de Ataque Localizado numa região escolhida | — (RPS:630-635 aplica a penalidade sempre) | idem | SEM EFEITO |
| 16 | Técnica Rápida | Ação Menor (2 PA) | — | AS:318, 323 | OK |
| 17 | Investida | desloca até 1 Movimentação sem PA | — | só pré-requisito (Ímpeto, Avanço Pesado AS:945) | SEM EFEITO (*posicional*) |
| 18 | Ímpeto | +2 de dano a cada 1,5 m, até +6 | — | AS:1641-1642 (`MR.impetus`) | OK |
| 19 | Encadear | aborta e troca de técnica com +25% de SP | — | AS:543-575, 676 | OK |
| 20 | Contragolpe | Golpe usado como Contra-ataque | — | AS:2140-2205, 971-986 | OK |
| 21 | Sequência | 2º acerto: metade do dano, sem Efeitos | — | AS:1058-1065 → AS:1543-1584 | OK |
| 22 | Varredura | 1 teste, até 2 alvos | — | AS:409-415 (`MR.maxTargets`) | OK |
| 23 | Círculo | todos no alcance | — | AS:409-415 | OK |
| 24 | Romper Guarda (armada) | Defender não ganha os 25% garantidos | — | AS:742 (`hasModule` por prefixo) → `AttackRules.resolve` :52 | OK |
| 25 | Romper Guarda (desarmada) | idem | — | idem | OK |
| 26 | Atravessar | ignora a Redução de Dano | — | AS:822-824, 901-904 (zera o Calejamento; a Proteção (N) do equipamento é outra regra) | OK |
| 27 | Pressão Fixa | ND 10 + mod. do **atributo usado no dano ou no teste**; dois Efeitos = **um** teste | — | AS:1489-1490 (`ER.nd` ER:81-83) | PARCIAL: usa sempre a FOR; cada Efeito rola um teste próprio |
| 28 | Crítico Implacável | no crítico, Efeitos sem resistência | — | AS:1488, 1509 | OK |
| 29 | Empurrão Contínuo | +½ distância do Empurrar no 2º acerto | — | AS:1580-1582 (só registra) | PARCIAL (*posicional*: a distância é só texto) |
| 30 | Acompanhar | o lutador acompanha o Empurrar e mantém Agarrado/Clinch | — | — (o Empurrar de técnica já não desfaz o agarre) | SEM EFEITO (*posicional*) |

#### Defesa e Preparação (técnica)

| # | Módulo | Livro | Combate | Status |
|---|---|---|---|---|
| 31 | Reforço | +1 num tipo de reação por ponto (máx. 4) | TR:30-44; AS:2244-2252 | OK |
| 32 | Redução Escalonada | Defender sobe um grau | AS:893-895 (`TR.stepUp`) | OK |
| 33 | Absorção | golpe recebido: −1 PQ | AS:1017 (`rr.absorb`) | OK |
| 34 | Reposicionar | depois de Esquivar, desloca 1 quadrado | — | SEM EFEITO (*posicional*) |
| 35 | Fôlego Tático | recupera SP = mod. CON | AS:2292; CS:1082 | OK |
| 36 | Leitura | Preparação: vantagem na próxima reação | AS:2253-2257 | OK |
| 37 | Sustentação | Preparação dura mais um turno | CS:1067-1083 | OK |
| 38 | Bloqueio Punitivo | Defender: 1d4+FOR no atacante e Efeitos nele | AS:2272-2288 | OK |
| 39 | Abertura | vantagem no próximo ataque contra o atacante | AS:2289-2291, 1835-1842 | OK |
| 40 | Resposta Segura | Contra-Ataque Tardio errado não vira Falha Crítica | AS:2101-2104 | OK |
| 41 | Carga | +2 de dano no próximo golpe, por ponto | TR:54; AS:1852-1856 | OK (sem número no rótulo, vale a `qty` e não 2×qty; os seeds têm rótulo) |

Na **Ficha**, Reação e Preparação não são ataques e não têm rolagem (`RPS.attackCore` :267-269); a coluna não se aplica.

#### Efeitos (técnica) — `ER` :39-56 aplicados em AS:1481-1518 / 1656-1713

| # | Efeito | Livro | Combate | Status |
|---|---|---|---|---|
| 42 | Empurrar | 1d3+FOR m; se colidir, **+1d4** | AS:1691-1698; com `surface` AS:1511 → `wallImpact` **1d4+3** | PARCIAL: na colisão aplica Impacto (1d4+3, Danos Especiais) em vez de +1d4 (pergunta Q-B5); a distância é só texto |
| 43 | Derrubar | Derrubado + dano de Derrubada | AS:1662-1689 | OK |
| 44 | Quebrar Base | perde a base | AS:1665-1668 | OK |
| 45 | Prender | Agarrado (Golpe) / Imobilizado (Controle) | `ER.condition` ER:66-68 | OK |
| 46 | Desorientar | Desorientado até o fim do próximo turno | ER:45 | OK |
| 47 | Expor | Vulnerável até o fim do próximo turno | ER:46 | OK |
| 48 | Roubar Tempo | −PA no próximo turno (máx. 2) | AS:1699-1703 | OK |
| 49 | Sufocar | enquanto mantido: −1 PQ (sanguíneo) ou −1d6 SP (respiratório), **pelas regras de Estrangulamento** | ER:48 → condição `SUFOCANDO` (ambiente) VS:591-595 | **BUG**: usa o Sufocando de ambiente (1d6 SP sempre); não acaba quando o agarre se desfaz; não tem variante sanguínea. O certo é `GrappleRules.STRANGLED`, que o motor já processa (VS:585, `strangled`) |
| 50 | Cegar | Meio-Cego 1 rodada (Cego se repetido) | ER:49, 91-93 | OK |
| 51 | Interromper | (reação) anula a Ação Maior do alvo | `TR.reaction` → AS:896-899 | PARCIAL: funciona, mas `reactionAftermath` AS:2281-2284 também registra "Efeito Interromper: aplicar manualmente" (aviso falso) |
| 52 | Aleijar | Movimentação pela metade | CS:693 | OK |
| 53 | Enfraquecer | −2 de dano | AS:1825 | OK |
| 54 | Esmagar | com superfície: Impacto 1d4+3 e +1 PQ | AS:1505-1508, 1705-1711 | OK |
| 55 | Abrir Ferida | +1 Ferida | AS:1704 | OK |
| 56 | Aprofundar Ferida | +1 Ferida se já houver uma | AS:1504, 1704 | OK |
| 57 | Marcar | aliados +1 no acerto até o fim da rodada | AS:1826-1831 | OK |
| 58 | Atordoar | perde o próximo turno | CS:1502-1504 | OK |
| 59 | Paralisar | Paralisado até o fim do próximo turno | ER:56; AS:865-870 | OK |

#### Armado (técnica)

| # | Módulo | Livro | Ficha | Combate | Status |
|---|---|---|---|---|---|
| 60 | Desarmar | Efeito (FOR/DES): a arma cai | — | AS:1327-1332 (`armedModules`) | PARCIAL: não passa por `applyEffects`, então ignora Efeito no Dado, Pressão Fixa e Crítico Implacável |
| 61 | Puxar | Efeito (FOR): puxa 1 quadrado | — | AS:1341-1345 (só registra) | PARCIAL: mesmo desvio do #60; *posicional* |
| 62 | Mutilar | Efeito (CON): no crítico, ferimento permanente | — | AS:1021-1023 → 1314-1319 | PARCIAL: mesmo desvio do #60 (Pressão Fixa) |
| 63 | Quebrar Arma | Efeito (FOR): quebra/danifica | — | AS:1333-1340 | PARCIAL: mesmo desvio do #60 |
| 64 | Aparar | reação armada: Defender +1 grau; atacante desarmado sofre ½ do dano da arma | — | AS:905-908, 1049-1057 | OK |
| 65 | Arremessar | arremessa a arma sem desvantagem | — | AS:298-300, 760, 1145, 1183 | OK |
| 66 | Disparo Rápido | recarga depois da técnica = Livre | — | AS:1084-1100 | OK |
| 67 | Disparo Estendido | alcance +50% | — | AS:1152-1166 | OK |
| 68 | Transpassar | 2º alvo atrás com ½ dano | — | AS:917; `MR.maxTargets` | OK |
| 69 | Supressão | até 3 alvos; Mental vs acerto; falha = desvantagem na próxima ação ofensiva | — | AS:1346-1351, 1844-1850 | OK |
| 70 | Golpe Pesado | dados da arma +1 degrau (máx. 2) | RPS:229 (`WR.heavier`) | idem | OK |
| 71 | Abrangência Versátil | qualquer arma do tipo marcial | RPS:426-437 | idem | OK |
| 72 | Arma Única | só a arma nomeada | RPS:186-191, 424-435 | idem | OK |

#### Limitações (técnica)

| # | Limitação | Livro | Combate | Status |
|---|---|---|---|---|
| 73 | Exige Base | só numa base específica | AS:424-431 (`MR.requiredBase`) | OK |
| 74 | Exige Posição | exige Agarrado/Derrubado/Clinch/no chão… definido na criação | — | SEM EFEITO: nos seeds o rótulo é só "Exige Posição", sem dizer qual posição (Q-B1) |
| 75 | Gatilho | exige condição prévia comum | só listado nas opções de técnica de Reação (TR:42-43); nada nos Golpes | SEM EFEITO (texto livre; Q-B2) |
| 76 | Gatilho raro | condição prévia rara | idem (`startsWith("Gatilho")`) | SEM EFEITO (Q-B2) |
| 77 | Previsível | −2 cumulativo por uso contra o mesmo alvo | AS:1643-1651 | OK |
| 78 | Risco | errar: cai Derrubado | AS:1591-1601 | OK |
| 79 | Risco alto | errar: sofre o dano da técnica | MR:110-115; AS:1594-1598 | OK |
| 80 | Lenta | 4 PA | AS:317, `AttackRules.paCost` | OK |
| 81 | Duas Etapas | exige um agarrão ou outra ação bem-sucedida antes | — | SEM EFEITO ("outra ação" é aberto; Q-B3) |
| 82 | Desguarnecida | errar: Vulnerável até o próximo turno | AS:1602-1606 | OK |
| 83 | Exposta | sempre Vulnerável até o próximo turno | AS:1602-1606 | OK |
| 84 | Uso Restrito | 1× por combate | AS:419-423 | OK |
| 85 | Tardia | a partir da 3ª rodada | AS:417-418 (`MR.minRound` por prefixo) | OK |
| 86 | Tardia (2) | a partir da 5ª | idem | OK |
| 87 | Tardia (3) | a partir da 7ª | idem | OK |

#### Módulos de base — valor e escopo lidos do rótulo (`BR.profile` BR:188-233)

| # | Módulo | Livro | Ficha | Combate | Status |
|---|---|---|---|---|---|
| 88 | Guarda | +1 num tipo de reação (máx. 3) | — | AS:699-706 (`BR.reaction`) | OK (rótulo sem o tipo de reação = ignorado) |
| 89 | Precisão | +1 no acerto de um tipo marcial (máx. 3) | RPS:537-545, mas sem `attackType` (RPS:138-140) | AS:2374-2375 com `attackTypeOf` | PARCIAL: na ficha, o item "em Derrubada" nunca vale |
| 90 | Leitura de Estilo | vantagem **no acerto ou** num tipo de reação contra bases de um tipo marcial | — | AS:2013 (só nas reações, todas) | PARCIAL: falta o acerto; não restringe a um tipo de reação |
| 91 | Passada | +1,5 m por Movimentação | — | CS:690 (`moveMeters`) | OK |
| 92 | Alcance (base) | sobe o alcance base | — | — | SEM EFEITO (*posicional*) |
| 93 | Troca Fluida | entrar na base = Livre 1×/turno | — | CS:597 | OK |
| 94 | Atributo Alternativo (base) | uma família de golpes usa DES no dano | — | — | SEM EFEITO |
| 95 | Força do Golpe | +1 de dano num tipo marcial (máx. 3) | RPS:547-550, sem `attackType` | idem 89 | PARCIAL (como #89) |
| 96 | Enraizado | +2 por ponto contra Empurrar/Derrubar/Quebrar Base | — | AS:1757-1759 | OK |
| 97 | Tração | +2 por ponto em competições de agarre | — | CS:1293-1294 | OK |
| 98 | Punição | +1d3 contra bases de um tipo | — | AS:940-944 | OK |
| 99 | Avanço Pesado | Investida soma dano de Derrubada; **não soma com Massa no dano** | — | AS:945-949 | **BUG**: soma mesmo quando a técnica tem Massa no dano (RPS:219-220) |
| 100 | Economia | −1 SP nas técnicas de um tipo | — | AS:330-332 | OK |
| 101 | Fôlego (base) | +SP = mod. CON (mín. 1) no início do turno | — | VS:501-505 | OK |
| 102 | Calma | +2 por ponto na Vontade | — | VS:196-197 | OK |
| 103 | Absorção (base) | golpes recebidos −1 PQ ("Absorção Contínua" no livro) | — | AS:1017 → `BR.continuousAbsorb` BR:113-115 procura **"Absorção Contínua"** | **BUG**: o catálogo chama o item de "Absorção", então nunca casa |
| 104 | Calejamento | RD 1 por ponto contra **um** tipo físico; +2 = todos | — | AS:805, 823, 903, 2091, 2108 (`BR.calejo` BR:68-70) | PARCIAL: o tipo do rótulo ("contundente") é ignorado e vale contra todo dano |
| 105 | Resiliência | + em todos os testes contra Efeitos | — | AS:1763-1765 | OK |

#### Reduções de base

| # | Redução | Livro | Combate | Status |
|---|---|---|---|---|
| 106 | Exclusiva de Tipo | na base, só técnicas de um tipo marcial | — | SEM EFEITO |
| 107 | Exclusiva de Arte | só técnicas de uma arte | — | SEM EFEITO |
| 108 | Exclusiva de Técnicas | só até 3 técnicas nomeadas | — | SEM EFEITO |
| 109 | Penalidade | −1 no acerto de outros tipos, **fora de uma família** ou num tipo de reação | BR:51-54, 56-65 | PARCIAL: "fora de …" vira `Scope.OTHER` (BR:220) e é ignorado |
| 110 | Agressão Obrigatória | só reage com Contra-Ataque; sem atacar no turno, a base se desfaz | — | SEM EFEITO |
| 111 | Fraqueza | desvantagem nas reações contra bases de um tipo | AS:2012 | OK |
| 112 | Posição | só em pé ou só no chão | — (cair já tira a base: AS:1609-1613, 1665-1668) | SEM EFEITO ("só no chão" não é verificado ao entrar) |
| 113 | Pesada | −1,5 m por Movimentação | CS:690 | OK |
| 114 | Sem Recuo | afastar-se voluntariamente desfaz a base e bloqueia a volta até o fim do próximo turno | — | SEM EFEITO (*posicional*; Q-B4) |
| 115 | Reação Proibida | não usa um tipo de reação | — | SEM EFEITO |
| 116 | Exaustiva | manter a base custa 1 SP por turno | — | SEM EFEITO |

#### Módulos de base armada

| # | Módulo | Livro | Combate | Status |
|---|---|---|---|---|
| 117 | Controle de Distância | entrar no alcance provoca Ataque de Oportunidade | CS:741 (só no texto da linha do tempo) | PARCIAL (*posicional*) |
| 118 | Empunhadura Firme | +2 contra Desarmar e disputa pela arma | AS:1760-1762 | OK |
| 119 | Prontidão | sacar/guardar/trocar = Livre 1×/turno | CS:556 | OK |
| 120 | Recarga Treinada | 1 recarga/turno = Livre | CS:562 | OK |
| 121 | Mira Estável | +2 em disparos sem ter se movido | AS:1915-1917 | OK |

**Resumo: 82 OK · 15 PARCIAIS · 21 SEM EFEITO · 3 BUGS** (Sufocar #49, Avanço Pesado + Massa #99, Absorção de
base #103). Bugs fora da tabela: a avulsa "De uma arte" rola sem módulos (A.6), e a rolagem da ficha ignora o escopo
por tipo da base (#89/#95).

### B.3 O que fazer com cada não-OK

**Automatizar (regra escrita e sem grade):**

| Item | Como |
|---|---|
| #49 Sufocar | `applyEffect`: em vez de `SUFOCANDO`, `grappleHold(e, tp, GrappleRules.STRANGLED, src, tipo)`, com tipo `BLOOD` se o rótulo/nota tiver "sangu" e `AIR` nos outros casos. Isso reusa o `strangled()` (VS) e o `MAINTAIN`/soltar do agarre |
| #99 Avanço Pesado | não soma quando `MR.massDamage(items, peso) > 0` |
| #103 Absorção | o registro dá o nome certo ("Absorção", `BASE`) |
| #27 Pressão Fixa | ND = 10 + mod. do atributo da técnica (`MR.altAttribute`, senão FOR). Com dois Efeitos, um teste só: o resultado da 1ª resistência vale para as duas |
| #60-63 armados | o mesmo `implacable`/`nd`/`triggers(onDie)` de `applyEffects` entra em `armedModules` |
| #51 Interromper | `reactionAftermath` pula o efeito `Interromper` (já tratado por `rr.interrupt`) |
| #15 Ponto Vital | `RPS.localized(o, items)`: se a região de `o.region()` contém a região do rótulo ("Ponto Vital no **Fígado**"), a penalidade vira 0 e entra a parcela "Ponto Vital (Fígado): ignora a penalidade". Vale na ficha (modo detalhado) e no combate |
| #89/#95 ficha | `forRequest` preenche `attackType` com o tipo marcial da arte da técnica (`MartialRules.type(art.getMartialType())`) |
| #104 Calejamento | `BR.Profile.calejo(String damageType)`: o rótulo com "contundente/cortante/perfurante" vale só para `BLUNT/SLASH/PIERCE`; sem tipo, vale contra todo dano físico. Quem chama passa `weapon == null ? "BLUNT" : weapon.damageType()` |
| #109 Penalidade "fora de" | o rótulo "fora de <família>" lido por `MartialRules.attackSpecs`; vale no básico cuja `MartialRules.family(b)` não está no conjunto. Técnica não tem família no modelo: só aviso (Q-B6) |
| #90 Leitura de Estilo | rótulo com "acerto" → vantagem no acerto quando o tipo da base do **alvo** casa; rótulo com tipo de reação → só nessa reação; sem nada → todas as reações (como hoje) |
| #94 Atributo Alternativo (base) | família lida do rótulo (`MartialRules.attackSpecs`); no ataque básico da família, o dano usa DES no lugar da FOR. Técnicas: Q-B6 |
| #106-108 Exclusivas | em `AS.checkModules`, com a base ativa: Tipo = escopo do rótulo ≠ `attackTypeOf` → 400; Arte = rótulo não contém `techArtName` → 400; Técnicas = nome da técnica fora da lista do rótulo/nota → 400. Ataque básico não é técnica e passa (Q-B7) |
| #110 Agressão Obrigatória | `AS.options`: só `COUNTER` e `NONE` disponíveis; `CS.endTurn`: sem `PendingAttack` do participante na rodada (não cancelado) → a base cai, com registro |
| #112 Posição | `CS` `CHANGE_BASE` (:732): rótulo "no chão" e participante sem `DERRUBADO` → 400; "em pé" e Derrubado → 400 ("em pé" ao cair já funciona) |
| #115 Reação Proibida | `AS.options`: o tipo do rótulo (`BR.scope`) fica indisponível, com o motivo "Base X: Reação Proibida" |
| #116 Exaustiva | `VS.onTurnStart` (ao lado do Fôlego da base, VS:501): −1 SP por turno na base; sem SP → a base cai |
| #14/#31/#41/#88 máximos | `AssemblyRules.validateVariation`/`checkBase`: soma do item acima do `max` do registro → aviso na montagem ("Precisão no máximo 3") |

**Só aviso (posicional ou regra não escrita).** O registro dá um texto curto que entra como parcela informativa de
valor 0 (o padrão que já existe, ex.: "Abertura (vantagem)", 0) na rolagem da **ficha** e, no combate, também na
linha do tempo da declaração:

| Item | Aviso |
|---|---|
| #11-13 Alcance (técnica), #92 Alcance (base) | "Alcance Médio: o Mestre confere a distância (sem grade)" |
| #17 Investida | "Investida: desloca até uma Movimentação sem gastar PA" |
| #29 Empurrão Contínuo, #30 Acompanhar, #34 Reposicionar, #61 Puxar, #117 Controle de Distância | o texto do livro (já registrado na linha do tempo onde existe) |
| #74 Exige Posição, #75-76 Gatilho, #81 Duas Etapas | "<rótulo>: confirme a condição antes de usar" (não bloqueia; Q-B1..B3) |
| #114 Sem Recuo | "Sem Recuo: afastar-se desfaz a base" (Q-B4) |

**Itens livres (`module == null`, 122 nos seeds: "Lado", "Ginga", "Peso Morto"…):** são efeitos únicos sem regra
no catálogo de módulos. O registro **não** inventa efeito. Eles entram como aviso "<rótulo>: efeito único (o Mestre
aplica)", com a `note` do item quando houver. Os de técnica aparecem na rolagem da ficha e no combate. Os de base não
aparecem, porque vários já são lidos pelas passivas das artes (§47) e o aviso seria ruído.

### B.4 Registro único: `MartialModule`

Hoje o efeito de um módulo está espalhado em 9 classes. O nome é comparado por literal de texto, e é assim que nasceu
o bug #103: o código procura "Absorção Contínua" e o catálogo tem "Absorção".

**Desenho (o mínimo que resolve):** um `enum` com **uma constante por item de `modules.json`** em
`catalog/service/rules/MartialModule.java`. O nome `Module` colidiria com `java.lang.Module`.

```java
public enum MartialModule {
    DADO_MAIOR("Dado Maior", TECHNIQUE, Stage.DICE, 1, 8, Status.AUTO, null),
    PRECISAO("Precisão", TECHNIQUE, Stage.HIT, 1, 3, Status.AUTO, null),
    ALCANCE_MEDIO("Alcance Médio", TECHNIQUE, Stage.INFO, 0, 0, Status.INFO, "o Mestre confere a distância (sem grade)"),
    ABSORCAO_BASE("Absorção", BASE, Stage.ON_HIT, 0, 0, Status.AUTO, null),
    // ... as 121
    ;
    public enum Target { TECHNIQUE, BASE }
    /** Onde age: DECLARE (restrição na declaração), HIT, DAMAGE, DICE, SP, ON_HIT (ao acertar), REACTION,
     *  AFTER (depois do golpe), TURN (início/fim de turno), MOVE, RESIST, INFO (só aviso). */
    public enum Stage { DECLARE, HIT, DAMAGE, DICE, SP, ON_HIT, REACTION, AFTER, TURN, MOVE, RESIST, INFO }
    public enum Status { AUTO, PARTIAL, INFO }

    public final String label; public final Target target; public final Stage stage;
    public final double perUnit;   // valor por unidade (Enraizado 2, Passada 1.5, Carga 2…); 0 = não numérico
    public final int max;          // teto do valor/quantidade; 0 = sem teto
    public final Status status; public final String note; // texto do aviso (INFO/PARTIAL e rolagem da ficha)

    public static Optional<MartialModule> of(Target t, String name);
    public boolean in(Collection<AssemblyItem> items);          // substitui ModuleRules.has(items, "X")
    public AssemblyItem find(Collection<AssemblyItem> items);
    /** Número do item: o do rótulo; sem número, unidades × perUnit (unidades = (|cost| − nãoAfim) / custo do catálogo). */
    public double value(AssemblyItem i);
    public int total(Collection<AssemblyItem> items);           // soma dos value(), limitada ao max
    /** Avisos dos itens (constantes com note + itens livres) para virar parcela 0. combat=true: só INFO/PARTIAL. */
    public static List<String> notes(Target t, Collection<AssemblyItem> items, boolean combat);
}
```

Regras do desenho:
- **Numéricos viram dado:** `perUnit` e `max` substituem os números que hoje estão no código e corrigem a leitura sem
  rótulo (Carga, Enraizado, Tração e Calma valiam a metade). `BR.valueOrQty`, `TR.value` e o `qty()` de
  Precisão/Dado Maior em RPS passam a chamar `value()`/`total()`.
- **Complexos continuam no código que já existe**, chamados pela constante (`MartialModule.SEQUENCIA.in(items)`).
  O "registro" é a própria constante: o compilador impede um nome errado, e "Find usages" mostra onde o módulo age.
  **Não** viram lambdas dentro do enum: isso exigiria levar o contexto do `AttackService` (encontro, alvos, rolagens)
  para dentro do registro, com muito código mexido e risco alto, sem ganho para quem usa.
- **Ficha e combate leem a mesma lista:** `RPS.technique` (usado pela ficha e pelo `calcFor` do combate) aplica os
  numéricos. `MartialModule.notes(..., false)` entra no `forRequest` (só ficha) e `notes(..., true)` em
  `AS.withModules` (combate). As parcelas de valor 0 não mudam o total.
- **`EffectRules.EFFECTS`** continua sendo a tabela dos Efeitos, com a chave pela constante
  (`MartialModule.DERRUBAR.label`).

**Testes que travam o registro** (`catalog/MartialModuleTest`):
1. `catalogoIgualAoRegistro`: lê `catalog/modules.json` do classpath (Jackson). Todo `(name, appliesTo)` tem
   constante, e toda constante está no catálogo. Módulo novo no JSON sem constante faz o teste falhar.
2. `automaticosTemCodigo`: varre `src/main/java` (cwd do Maven = `backend/`). Toda constante `AUTO`/`PARTIAL`
   aparece como `MartialModule.<NOME>` em algum arquivo fora do enum. Constante automática sem código faz o teste
   falhar.
3. `semLiteralDeModulo`: nenhum `has(items, "…")`, `hasModule(…, "…")` ou `find(items, "…")` com literal sobra em
   `src/main/java`. Impede o bug #103 de voltar.

**Migração incremental:** (1) o enum e o teste 1, sem mudar comportamento; (2) troca dos literais pelas constantes,
arquivo por arquivo, com os 996 testes verdes a cada passo; no fim, apagar `ModuleRules.has(List, String)` e o
`hasModule(..., String prefix)` de RPS (o prefixo vira varargs de constantes: `ROMPER_GUARDA_ARMADA,
ROMPER_GUARDA_DESARMADA`); testes 2 e 3; (3) as correções e automações do B.3, uma por tarefa e com teste antes.

### B.5 Fora do escopo

Grade/distância tática; alcance verificado; texto livre de Gatilho, Exige Posição e Duas Etapas transformado em
regra; efeito automático para itens únicos. Tudo isso fica como aviso até haver regra escrita ou grade.

---

## Perguntas que só o usuário responde

- **Q-A1** Afinidade que cai depois de liberar a técnica: mantenho o que já está na ficha e o treino continua
  (padrão escolhido). Ou o treino deve **pausar** enquanto a afinidade estiver abaixo?
- **Q-A2** Afinidade de 10 é o teto da barra; a interação pode exigir de 1 a 10. Uma interação deve poder exigir
  **0**, ou seja, só ensinar a técnica sem exigir afinidade? Hoje: sem a checkbox, ensina a todos.
- **Q-B1 Exige Posição:** os seeds só dizem "Exige Posição". Escrevo a posição no rótulo ("Exige Posição: alvo
  Derrubado") e passo a bloquear (Agarrado, Derrubado, Clinch, "no chão") ou fica só aviso?
- **Q-B2 Gatilho / Gatilho raro:** os rótulos são livres ("após Defender", "corrida de 4 m", "Adrenalina"). Fica
  aviso, ou automatizo uma lista fechada (ex.: "após Defender/Esquivar" = a última reação do lutador foi sucesso;
  "Adrenalina" = patamar ≥ X)? Se sim, quais gatilhos e qual patamar?
- **Q-B3 Duas Etapas:** "um agarrão ou outra ação bem-sucedida antes". Posso exigir "o lutador acertou um ataque ou
  agarrou o alvo neste turno ou no anterior"? Ou fica aviso?
- **Q-B4 Sem Recuo:** sem grade, "afastar-se" pode ser só a ação Desengajar. Automatizo assim (Desengajar desfaz a
  base e ela fica bloqueada até o fim do próximo turno) ou fica aviso?
- **Q-B5 Empurrar com colisão:** a tabela de Efeitos diz "+1d4"; o motor aplica o Impacto de Danos Especiais (1d4+3)
  quando o Mestre marca a parede. Qual vale?
- **Q-B6 Atributo Alternativo e Penalidade de base por família:** o modelo não sabe a família (soco, chute…) de uma
  técnica. Aplico só aos ataques básicos, ou leio a família do nome da técnica?
- **Q-B7 Exclusiva de Técnicas:** na base, os ataques básicos continuam liberados (padrão) ou também ficam proibidos?
- **Q-B8 Alcance x Clinch:** a regra de Ataques Básicos proíbe golpe de alcance Médio no Clinch (AS:279, só o
  Chute). Estendo para técnicas com "Alcance Médio" ou maior? (Seria dedução; não implemento sem o sim.)
- **Q-B9 Sufocar sem tipo no rótulo:** uso respiratório (1d6 SP, igual ao de hoje) ou sanguíneo?
