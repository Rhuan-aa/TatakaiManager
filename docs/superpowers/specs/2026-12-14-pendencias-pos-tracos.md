# Pendências depois dos Traços como plugins (14/12/2026)

Lista do que o usuário pediu em 14/12/2026 e do que sobrou do trabalho dos traços. **Nada aqui foi implementado.**
Cada item traz o que já existe no código (verificado em 14/12), o que falta e o que ainda precisa de decisão.
Antes de codar qualquer item: `superpowers:brainstorming` → spec → `superpowers:writing-plans` (a regra do projeto).

Regras do RPG: buscar em `contexto/` (`contexto/sistema/SISTEMA/*.md`, `contexto/traço/TRAÇOS/`) antes de perguntar ao usuário.
Convenções: `AGENTS.md` (pt-BR na fala, código em inglês, Conventional Commits sem `Co-Authored-By`, nunca
`git checkout/stash/reset` na árvore).

---

## 1. Pedidos do usuário

### 1.1 Afinidade com NPCs (barra 0–10)

> **Feito em 15/12/2026 (v1, decidida com o usuário):** só barra + visibilidade, sem efeito de regra. `NpcAffinity` (`npc_affinities`: campanha, usuário, NPC, nível 0–10),
> `CampaignNpc.affinityVisible` (o Mestre libera por NPC; o jogador vê só a própria barra de NPC visível), `NpcAffinityService`,
> `GET /campaigns/{cid}/npc-affinities`, `PUT .../npcs/{nid}/affinity/{uid}`, `PATCH .../npcs/{nid}/affinity-visibility`; barra no detalhe do NPC (`AffinityBar`). `upgrade.sql` atualizado.
> **Fica para depois (spec antiga):** "Exige afinidade" na interação com bloqueio de agendamento, técnica liberada pela afinidade; limpar linhas ao remover o NPC da campanha.

**Pedido.** Barra de afinidade por NPC, de 1 a 10, para o Mestre ver o quanto cada jogador tem com cada NPC.
Pode ficar **invisível ou visível** para os jogadores no site. Ainda não é sistemática (sem efeito de regra obrigatório).

**Já existe.** Um design e um plano completos, **nunca aprovados**:
`docs/superpowers/specs/2026-12-05-afinidade-e-modulos-design.md` (Parte A) e
`docs/superpowers/plans/2026-12-05-afinidade-e-modulos.md`. Decisões já registradas ali: nível 0–10 **por membro da campanha**
(`CampaignMember`, não por ficha), só o Mestre ajusta, interação do NPC com "Exige afinidade" + valor, servidor recusa o
agendamento abaixo do nível, técnica liberada pela afinidade, barra própria (A.8).

**Falta / decidir.**
- O pedido novo diz "ainda não sistemática" e "visível ou não aos jogadores". A spec antiga **bloqueia agendamento** e
  libera técnica. Perguntar se isso fica (sistemático) ou se a v1 é só a barra + visibilidade.
- Visibilidade: por NPC, por jogador ou global da campanha? (A.7 da spec trata de visibilidade; conferir.)
- Escala: o usuário disse "um a dez"; a spec diz 0–10. Confirmar se 0 existe.
- A Parte B da mesma spec (registro único de módulos, 121 módulos auditados) é **outra entrega**; não confundir.
- Atenção: a Parte A mexe nos mesmos métodos do `AttackService`/`BookingService`; não implementar junto com os itens 1.5 e 1.6.

### 1.2 Didática do instrutor + Sensei em outros treinos e estudos

> **Entrega 1 feita em 15/12/2026:** `Npc.didactics` (`NONE|EDUCATOR|SAGE`) e `temperament` (só o Mestre vê); interação do tipo "Aula" agenda
> um treino de técnica com o NPC (`BookingService.buildNpcBooking` exige `trainingTarget=TECHNIQUE` + `techniqueId`); ao avançar o dia,
> `TrainingService.train` soma o bônus (Educador +1, Sábio +2, Sem Aptidão d100 no servidor: 41+ vale +1) só em técnica/base `IN_TRAINING`
> (maestria não recebe). Decisões: Bases recebem o bônus; só os tipos "Aula"/"Sensei" contam (Treino/Aprendizado antigos não mudam).
> **Entrega 2 feita em 15/12/2026:** interação "Sensei" (treino de graduação, `trainingTarget=GRADUATION` + `characterArtId`): Educador 2 pontos, Sábio 3, Sem Aptidão não oferece; o instrutor precisa ter graduação superior na mesma arte (ficha do NPC) e vale uma vez por graduação do aluno (`character_arts.sensei_npc_ids`, zerada em `graduate`; coluna em `upgrade.sql`). Treino inválido vira `LOST` com a razão na nota.
> **Falta:** Entrega 3 (Conhecimento na ficha, Specs e Traços).

**Pedido.** Adicionar **didática** ao NPC. O Sensei deve poder afetar outros treinos e estudos (por exemplo o sistema de
Conhecimento) nas interações com ele. Se o NPC não puder ser Sensei, integrar com a agenda: usar uma interação com o
professor soma o bônus do nível de ensino nas interações de treino (Specs, artes marciais, traços e conhecimentos).

**Já existe.**
- `Npc` tem `martialArtId` e `martialGraduation` (`npc/entity/Npc.java`). **Não** tem didática nem temperamento.
- O bônus do instrutor hoje é **ajuste manual** (`CharacterTechniqueService`, comentário "instrutor Educador +1 / Sábio +2").
- Regra do livro (`contexto/sistema/SISTEMA/Artes Marciais ...md`, seção INSTRUTORES e linha 292 "Sensei"):
  didática = Sem Aptidão (d100 a cada treino: 1–40 → 0, 41–100 → +1), Educador (+1 por treino, Sensei 2 pontos),
  Sábio (+2 por treino, Sensei 3 pontos). Só vale para **técnicas** (bases não). Sensei exige instrutor de graduação superior
  à do aluno; cada instrutor só uma vez por graduação do aluno. Temperamento (d10): Comerciante, Comunitário, Rigoroso,
  Reservado… (tabela no mesmo arquivo).
- Ganhando Grana: aula particular soma "bônus da didática" e o Modificador de Fama.

**Falta / decidir.**
- Campos novos no NPC: `didactics` (enum `NONE|EDUCATOR|SAGE`) e `temperament` (opcional). Front: editor do NPC.
- Como o bônus entra no treino: na interação do NPC com o jogador (tipo de interação "Aula"/"Treino com instrutor") que o
  agendamento (`Booking`) reconhece e passa ao `TrainingService`.
- **O livro só cobre técnica e graduação.** O usuário quer também Specs, Traços e Conhecimentos. Decidir a regra de cada um
  (o mesmo +1/+2? em pontos de treino ou em dias?) e onde fica o estudo de Conhecimento no código
  (`contexto/sistema/SISTEMA/Conhecimento ...md`; achar a entidade/serviço de estudo antes de projetar).
- Sem Aptidão rola d100: a rolagem precisa ser feita no servidor e registrada (não confiar no cliente).

### 1.3 Aba "Social" para os jogadores

> **Feito em 15/12/2026 (menos export/import e visibilidade por seção):** colunas `fame`/`underworld_fame` (`FameLevel`), ajustes e `heat` em `CharacterSheet`;
> modificadores derivados em `SocialRules` (+0/+1/+2/+3/+5; Calor Visado+ = +2 nos NDs de crime) mais ajuste manual; `GmAction.SET_SOCIAL` (campo FAME,
> FAME_ADJ, UNDERWORLD_FAME, UNDERWORLD_FAME_ADJ, HEAT, HEAT_ADJ; valor final) pelo mesmo fluxo de pedido/aprovação dos limitadores; `known_npcs`
> (`KnownNpc`, anotação privada do dono/Mestre, `POST|PUT|DELETE /character-sheets/{sid}/known-npcs`); aba `SocialPanel` com os Rivais movidos do `ProgressPanel`.
> **Falta:** `Calor` cai sozinho 1/semana (hoje manual), seção `SOCIAL` em `SheetSection`/visibilidade, conferir com screenshot. (Fama/Calor no `.tatakai.json`: feito em 16/12/2026.)

**Pedido.** Aba nova na ficha: **fama**, **modificador de fama**, **calor**, **modificador de calor**, **rivais** (movidos
para lá) e **NPCs conhecidos** com anotações do jogador.

**Já existe.**
- Rivais: entidade `progression/entity/Rival` (nome, `npcId`, arte, lutas), `RivalRequest`, `SheetProgressionResponse.RivalView`,
  UI no `ProgressPanel.jsx`. O traço Treino Sombra Superior lista os rivais pela tela (`getProgression`).
- **Fama e Calor não existem no código** (nenhum campo, nenhuma entidade).
- Regras no livro: `contexto/sistema/SISTEMA/Ganhando Grana ...md`, seção "FAMA E PATROCÍNIO" (linhas ~85–105: Fama pelo
  maior circuito com 3 vitórias, tabela com Modificador de Fama, Alcance, Patrocínio; **Fama do submundo** separada) e a seção de
  **Crime** (Calor, "somam +2 de Calor", sucesso por 5 ou mais dá Calor −1). Ler a tabela inteira antes de modelar.

**Falta / decidir.**
- Modelar Fama (por circuito + submundo), Calor, e se os modificadores são **derivados** (preferível: calculados da Fama/Calor)
  ou digitados pelo Mestre. Quem edita: Mestre, jogador, ou os dois com aprovação.
- "NPCs conhecidos" com anotação: entidade nova ligada à ficha (ou ao membro) com `npcId` + texto livre do jogador.
  Relação com a afinidade (1.1) e com a visibilidade de NPC ao jogador.
- Mover rivais do `ProgressPanel` para a aba, sem quebrar a API de progressão nem o botão do traço.
- Aba nova segue o estilo brutalista (ver memória `feedback_ui_brutalist_style`): ícones SVG sem emoji, `.label/.hint/.well`,
  conferir com screenshot.

### 1.4 Limitadores editáveis

> **Feito em 15/12/2026** (sem commit): `2026-12-15-limitadores-editaveis-design.md`. Bloco "Limitadores" do Modo edição (`LimiterEditor` em `SheetEditMode.jsx`); backend sem mudança. O texto abaixo é o levantamento original.

**Pedido.** Os Limitadores devem poder ser editados.

**Já existe.**
- Só o **Mestre**, por ajuste (`GmAdjustmentRequest`, tipo `ADJUST_LIMITER`, chaves `STR DEX CON INT CHA MEN HP SP KP`,
  guardado em `CharacterSheet.limiterAdjustments`, `CharacterSheetService:589`).
- O **modo edição** do jogador (`SheetEditMode.jsx`, commit `90858ee`) **não** inclui Limitador.
- Traços podem zerar Limitador (`TraitMods.noLimiter`, Físico Perfeito: FOR/DES/CON/HP/SP).

**Falta / decidir.**
- Quem edita: só o Mestre no modo edição, ou o jogador com aprovação (como atributos/máximos)?
- Editar o **valor** ou o **ajuste** (delta sobre o calculado)? Hoje é ajuste. Mostrar o calculado, o ajuste e o final.
- Respeitar `noLimiter`: o campo de um limitador zerado por traço deve aparecer travado, não editável.
- Entra no resumo de mudanças (`ChangeSummary`) e na aprovação, como os demais campos.

### 1.5 Rolagens afetadas também pelos módulos de **reação**

> **Entrega 1 feita em 15/12/2026:** levantamento mostrou que no combate quase todos os módulos de reação já rolavam. Corrigido: (1) técnica de Reação ganha perfil de teste de reação na
> ficha (`RollProfileService.reactionTechnique`: CON/DES + Reforço + maestria Acerto + Guarda da base, sem dano); (2) maestria "Acerto" da técnica de Reação soma no combate e na
> prévia (`TechniqueRules.reactionParts`, fonte única); (3) Contragolpe esboçado perde 1 de vantagem; (4) Contra-Ataque Tardio soma Guarda/Penalidade da base e Reforço da Preparação;
> (5) a prévia das opções soma o Reforço da Preparação. Testes novos cobrem (1) e (2); (3)–(5) só passam pela suíte existente.
> **Entrega 2 feita em 16/12/2026:** `declare` recusa técnica de núcleo Reação/Preparação (400); Agressão Obrigatória (só Contra-Ataque; sem atacar no turno a base se desfaz ao fim
> dele, `attacked_this_turn`) e Reação Proibida (veta o tipo do rótulo) valem nas opções, no `respond` e nas técnicas de Reação (`BaseRules.forbids`); "Absorção" passa a valer como
> "Absorção Contínua". Leitura de Estilo: já vale por tipo marcial do atacante (o tipo vem no rótulo, ex. "contra Derrubada"); o livro também admite "no acerto" ou "em um tipo de
> reação", mas o catálogo não guarda essa escolha, então segue valendo em todas as reações. Histeria no Contragolpe fica como está (só reação).

**Pedido.** As rolagens devem ser afetadas pelos módulos de reação também.

**Já existe.** O perfil de rolagem de **ataque** lê os módulos da técnica (`RollProfileService.technique`: Dado Maior,
Precisão, Massa, Atributo Alternativo, Golpe Pesado, bônus de maestria, base). Reações (esquiva, defesa, contra-ataque) são
resolvidas no `AttackService` com regras próprias; o auditório de módulos está na spec da afinidade, Parte B
(categoria "Defesa e Preparação" e "Efeitos").

**Falta / decidir.**
- Listar quais módulos são de **reação** (a tabela B.2 "Defesa e Preparação (técnica)" da spec 2026-12-05 é o ponto de partida)
  e qual rolagem cada um deve alterar (teste de reação, mitigação, vantagem?).
- Verificar onde a reação rola hoje (`AttackService.respond`, `RollProfileService`) e se passa pelo perfil.
- Cuidado: os plugins de traço também opinam em `Query.Kind.REACTION`; a ordem e o empilhamento precisam ficar definidos.
- Mesmos métodos do `AttackService` do item 1.1; fazer em sequência, não em paralelo.

### 1.6 Slot extra só com interação de diálogo com NPC

> **Feito em 15/12/2026** (sem commit): spec `2026-12-14-slot-extra-interacao-npc-design.md`, plano `plans/2026-12-14-slot-extra-interacao-npc.md`. A regra vale só no Período Ocioso (interação de NPC de custo 0); o TimeSkip comum não mudou, e passou a nascer com 2 pontos/dia (14/semana, livro; Período Ocioso = 4). Não precisou de `upgrade.sql` (interação é documento Mongo). O texto abaixo é o levantamento original.

**Pedido.** O slot extra só pode ser usado em interações de diálogo com NPC (criar esse tipo de interação de NPC).

**Já existe.**
- Slot extra: `TimeSkip.extraSlotNumber()` (5 até 4 slots; senão `slotsPerDay + 1`), `TimeSkipDay.EXTRA_SLOT_NUMBER`.
  `BookingService` (~linha 243–252): ações de **custo 0** usam **exclusivamente** o slot extra, no máximo uma por jogador por dia.
- Tipos de atividade solo: `SoloActivityType` = `TREINO, ESTUDO, ACAO_GERAL, REPOUSO, FORJA`. Interação de NPC:
  `NpcInteraction` (editor `InteractionListEditor.jsx`).
- Hoje o slot extra aceita qualquer ação de custo 0 (inclusive solo).

**Falta / decidir.**
- Novo **tipo de interação** "Diálogo" no `NpcInteraction` (campo `kind`/flag) e no editor do NPC.
- Regra no `BookingService`: o slot extra só aceita reserva **com NPC cujo tipo seja Diálogo**; recusar solo e outros tipos
  (mensagem clara). Decidir o que acontece com reservas já existentes no slot extra (migração) e se o Mestre pode forçar.
- `upgrade.sql` idempotente para a coluna nova (o backend aplica o upgrade a cada boot, commit `0df5773`).
- Conferir o front `SlotGrid` (coluna do slot extra) e a mensagem de erro.

### 1.7 Respondido, sem tarefa (para constar)

- Time skip "dia normal a cada dia": já existe (`IDLE_PERIOD`, 4 slots + 1 extra por dia). **Não** há +ócio extra por dia
  ou por jogador: `slotsPerDay` (1–12) vale para o TimeSkip inteiro. Se o usuário quiser ócio extra num dia específico,
  é item novo (campo por `TimeSkipDay` ou concessão por jogador/dia).
- Quebra de linha: `p, li, dd { white-space: pre-line }` e `.log-body { white-space: pre-wrap }` (`index.css`). Texto em
  `div`/`span` pode colapsar; auditar telas de descrição se aparecer caso concreto. O backend não corta "ㅤ" (U+3164).
- Físico Perfeito: sem Limitador de FOR/DES/CON/HP/SP (implementado); INT/CHA/MEN/PQ mantêm o seu.

---

## 2. Pendências dos Traços como plugins

Estado: 24 tarefas + revisão final feitas, suíte do backend 1109 testes verdes, front `npm run build` ok.
Spec/plano: `docs/superpowers/{specs,plans}/2026-12-05-tracos-plugins*.md`. Ledger com todos os `Ruling:` e `minor`:
`.superpowers/sdd/2026-12-05-tracos-plugins/progress.md` (não é versionado; manter a pasta).

### 2.1 Coquilha (provável erro herdado)
O texto diz "Golpes nos Genitais causam só a perda de SP, sem o Teste de Vontade". O código converte o **dano do golpe** em
perda de SP (`AttackService`, ramo `groinGuarded`). Pela tabela de Ataques Localizados a perda é de **5 SP fixos**, sem
Teste de Vontade, e provavelmente sem dano de HP. Corrigir com teste (ler `Combate ...md`, tabela "ATAQUES LOCALIZADOS").
O efeito de Genitais (5 SP, Vontade ND 14, Vulnerável até o fim do próximo turno; crítico falha sozinho) já está feito e a
Tolerância à Dor o ignora (`ToleranciaADorTrait`); só dispara se o golpe causar dano > 0.

### 2.2 Ataques Localizados — feito em 16/12/2026 (`AttackService.localizedStrike`)
Olhos, Ouvido, Garganta, Diafragma, Têmpora/Queixo/Nuca, Fígado, Mão/Pulso, Joelho e Coxa aplicam o efeito e o do crítico.
Testado: Olhos, Diafragma, Têmpora, Coxa e Joelho. Sem teste: Ouvido, Garganta (1d6), Fígado, Mão/Pulso.
Ficou manual (só log): Colapso Pulmonar (SP máximo pela metade, +2 SP), Coxa cumulativa (−1,5 m por acerto), mão sem segurar no crítico,
mudo da Garganta; no Joelho o crítico do teste de Destreza não evita os dois efeitos.

### 2.3 Traços base sem plugin (19, "Só texto")
Comuns: Acrobata, Altura Superior, Audição Melhorada, Corpo Equilibrado, Empatia Nata, Força Elevada, Inteligência Elevada,
Memória Fotográfica, Olfato Melhorado, Olhar Frio, Pernas Longas, Pescoço Grosso, Sedutor, Talentoso, Visão Melhorada.
Raros: Charlatão, Conhecimentos Gerais. Épico: Cópia Básica. Lendário: Gene Ancestral.
Quase todos são bônus de perícia/sentido; decidir quais viram plugin com bônus em teste (a lista está em
`TraitCoverageTest.TEXT_ONLY`; ao criar plugin, tirar a chave da lista).

### 2.4 Partes ainda manuais dentro de traços com plugin
Mandíbula de Ferro (só −1 PQ), Nanismo e Extensão do Corpo (partes), Monstrificação (Sangue Ácido, Anatomia Deslocada,
desvantagens de Estágio, negar perfuração, Espinhos no Clinch), DNA Assimilasse (genes "Só texto" gastam SP sem efeito).

### 2.5 Menores (todos no ledger)
- Ferida aberta por arma/traço não dispara `WOUND_OPENED` (Biologia Vampírica não cura).
- Ataque encadeado perde as opções de traço; ataque defendido não conta como acerto/erro para os traços.
- ~~Opções de ataque não checam `masterOnly`; efeito de combate usado fora de combate dá 500~~ — corrigido em 16/12/2026 (`AttackService.traitOptions` passa o papel real; `TraitUseService` devolve 400). O teste novo cobre só o 400.
- Plugin que falha no meio mantém o estado parcial. Ficha de NPC não publica evento depois de usar traço.
- `BombState` é alterado no próprio objeto em `TrainingService.train` (trabalho §55, fora do plano dos traços).
- Faltam testes de serviço: espaço extra de técnica, limitador ignorado, PA/Respirar/Movimento/Adrenalina/SP negativo/Repouso,
  a maioria dos ganchos do núcleo, ordem dos eventos do turno, ação TRAIT (403/400), treino/luta/envio da Construção,
  repetir e segurar a queda.
- Pré-requisitos e "Evolui para" que citam traços fora do catálogo novo (Fogo Contido, Instinto Crítico, Treino Sombra,
  Foco Absoluto, Coração Inquebrável, Ossatura Titânica…).

### 2.6 Verificado em 14/12 (para não repetir)
Backend subiu limpo contra Postgres/Mongo descartáveis, carregou 93 traços, ficha gerada tem coberturas/notas/contadores/botões;
Mutação da Monstrificação funciona; a tela mostra as etiquetas, Marcas/Estágio e o botão de Mutação com a lista de opções.
Não verificado em combate real: o efeito de Genitais com Tolerância à Dor (só teste unitário).
O `upgrade.sql` e o sync do catálogo **nunca rodaram num banco real do usuário** (fazer backup antes do primeiro boot).

Como repetir a verificação sem tocar nos dados do usuário:
```
docker run -d --rm --name tatakai-check-pg -e POSTGRES_DB=tatakai -e POSTGRES_PASSWORD=postgres -p 55432:5432 postgres:16-alpine
docker run -d --rm --name tatakai-check-mongo -p 57017:27017 mongo:7
cd backend && DB_URL=jdbc:postgresql://localhost:55432/tatakai MONGO_URI=mongodb://localhost:57017/tatakai \
  DDL_AUTO=update SERVER_PORT=8090 JAVA_HOME=~/.jdks/jbr-21.0.11 ./mvnw spring-boot:run
cd frontend && VITE_API_URL=http://localhost:8090 VITE_WS_URL=http://localhost:8090/ws npx vite --port 5173 --strictPort
```
(o CORS só libera `http://localhost:5173`; ao entrar por script, gravar `token` **e** `user` no `localStorage`).
Parar só o que você subiu, por PID.

---

## 3. Ordem sugerida
1. Commit dos traços (feito junto deste documento, ver `git log`).
2. 1.6 slot extra (pequeno, isolado) → 1.4 limitadores editáveis (pequeno).
3. 1.2 didática/Sensei (precisa de decisão sobre Specs/Traços/Conhecimentos) → 1.3 aba Social.
4. 1.1 afinidade e 1.5 reação (ambos no `AttackService`/`BookingService`; em sequência).
5. 2.1 Coquilha (correção) a qualquer momento; 2.2–2.5 por demanda.
