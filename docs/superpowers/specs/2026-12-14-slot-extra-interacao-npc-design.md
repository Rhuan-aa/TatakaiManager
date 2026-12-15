# Slot extra só para interação de NPC (design curto)

Item 1.6 de `2026-12-14-pendencias-pos-tracos.md`. Tamanho: pequeno.

## Intenção
O slot extra do dia (`TimeSkip.extraSlotNumber()`) é um momento curto, de conversa rápida com um NPC, não tempo para
treinar ou agir sozinho. Hoje qualquer ação de custo 0 entra nele, inclusive atividade solo e atividade customizada do Mestre.

## Regra (decidida com o usuário)
- O slot extra aceita **somente reserva com NPC cuja interação tenha custo 0**, de qualquer tipo.
- Solo (`SoloActivityType`) e atividade customizada (`timeSkipActivityId`) são recusados no extra (400, mensagem clara).
- Continua valendo: uma por jogador por dia no extra; custo > 0 não entra no extra; custo 0 não entra em slot normal.
- Novo tipo **"Diálogo"** na lista de tipos do editor do NPC (`PREDEFINED_TYPES`). É só um tipo a mais:
  o servidor não o trata de forma especial. O editor sugere custo 0 ao escolher Diálogo.

## Fora de escopo
- Sem exceção para o Mestre (ele cria uma interação de custo 0 se precisar).
- Sem migração: reservas antigas no extra ficam; a regra só vale ao criar.
- Sem `upgrade.sql`, sem campo novo: a interação é documento Mongo embutido e o tipo é texto livre.

## Abordagens
A) tipo textual "Diálogo" sem lógica no servidor (escolhida). B) campo booleano `dialogue` na interação: descartada,
mais código (entidade, DTO, resposta, editor) para um efeito que a regra de custo 0 já entrega.

## Mudanças
1. `BookingService.validatePlacementAndConflicts`: no ramo `slot == extra`, exigir `booking.getNpcId() != null`.
2. `SlotGrid.jsx`: no extra, oferecer apenas interações de NPC de custo 0 (esconder solo/atividades); legenda do extra.
3. `InteractionListEditor.jsx`: "Diálogo" em `PREDEFINED_TYPES`; ao escolher, custo inicial 0. (Arquivo já tem alterações
   não commitadas de outro trabalho: editar só esse trecho.)

## Testes (TDD, `BookingServiceTest`)
- extra + solo → 400; extra + atividade customizada de custo 0 → 400 (o teste `book_zeroCost_inExtraSlot_success` atual
  usa atividade customizada: passa a usar interação de NPC de custo 0).
- extra + interação de NPC custo 0 → ok; segunda no mesmo dia → 400; extra + custo > 0 → 400 (já existe).
