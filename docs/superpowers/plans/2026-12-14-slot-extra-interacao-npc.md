# Slot extra só para interação de NPC — Plano

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (ou subagent-driven-development). Steps usam checkbox.

**Goal:** o slot extra do dia aceita somente reserva com NPC cuja interação custe 0; solo e atividade customizada são recusados.

**Architecture:** uma guarda no ramo `slot == extra` de `BookingService.validatePlacementAndConflicts`; o front esconde as opções solo no extra; o editor do NPC ganha o tipo "Diálogo".

**Tech Stack:** Spring Boot / JUnit 5 + Mockito + AssertJ; React (Vite).

**Spec:** `docs/superpowers/specs/2026-12-14-slot-extra-interacao-npc-design.md`

## Global Constraints
- Sem commit (o usuário não pediu). Nunca `git checkout/stash/reset`: a árvore tem alterações de outros trabalhos.
- `InteractionListEditor.jsx` já está modificado e não commitado por outro trabalho: editar só `PREDEFINED_TYPES` e o `add`.
- Fala em pt-BR, código em inglês. Sem `upgrade.sql`, sem campo novo, sem exceção para o Mestre, sem migração.

## Review Focus
- Solo fixo (TREINO etc.) no slot extra → 400 (hoje já falha por custo 1; manter).
- Atividade customizada de custo 0 no extra → 400 (muda de comportamento).
- Interação de NPC custo 0 de tipo qualquer ("Conversa") no extra → ok.
- Segunda reserva no extra no mesmo dia → 400 (continua).

---

### Task 1: Guarda no BookingService (TDD)

**Files:**
- Modify: `backend/src/main/java/com/tatakai/manager/timeskip/service/BookingService.java` (ramo `slot == extra`, ~linha 253)
- Test: `backend/src/test/java/com/tatakai/manager/booking/BookingServiceTest.java` (testes das ~linhas 525–575)

**Interfaces:** consome `Booking.getNpcId()`. Não produz nada novo.

- [ ] **Step 1: testes que falham.** Em `BookingServiceTest`:
  - `book_customZeroCostActivity_inExtraSlot_rejected`: usa o setup do `festival` do teste atual `book_zeroCost_inExtraSlot_success`; espera `InvalidBookingException` e `verify(bookingRepository, never()).save(any())`.
  - Reescrever `book_zeroCost_inExtraSlot_success` e `book_secondExtraSlotSameDay_rejected` para usar interação de NPC: `aldric.getInteractions().add(new NpcInteraction("Diálogo", "Conversa", "Papo rápido", (short) 0))`, `mockPlayerMember()`, `mockVisibleAssociation()`, request `new CreateBookingRequest(aldric.getId(), (short) 3, TimeSkipDay.EXTRA_SLOT_NUMBER, "Conversa", null×7)` (mesma forma do `zeroReq` do teste `book_zeroCost_inNormalSlot_rejected`). No sucesso: `existsByTimeSkipDayIdAndUserIdAndSlotNumber(...)=false`, `findByTimeSkipDayIdAndNpcId(day3.getId(), aldric.getId())=List.of()`; asserts `slotNumber == EXTRA_SLOT_NUMBER`, `idlePointCost == 0`. No segundo: `exists...=true` → `InvalidBookingException`.
- [ ] **Step 2:** `cd backend && ./mvnw test -Dtest=BookingServiceTest` (JAVA_HOME=~/.jdks/jbr-21.0.11). Esperado: o novo teste de atividade customizada FALHA (hoje passa a reserva); os reescritos passam.
- [ ] **Step 3:** em `validatePlacementAndConflicts`, dentro de `if (slot == extra)`, antes da checagem de custo: `if (booking.getNpcId() == null) throw new InvalidBookingException("o slot extra aceita apenas interações com NPC de custo zero");`. Atualizar o javadoc do método (linha 243) para dizer "interações de NPC".
- [ ] **Step 4:** rodar `BookingServiceTest` inteiro e depois `./mvnw test`. Esperado: tudo verde.

### Task 2: Front — grade e editor do NPC

**Files:**
- Modify: `frontend/src/components/booking/SlotGrid.jsx` (linhas ~16, 491, 581–598, 686)
- Modify: `frontend/src/components/npc/InteractionListEditor.jsx` (linhas 2 e 20)

- [ ] **Step 1:** em `renderSoloSlot`, `customOptions` vira `isExtra ? [] : customActivities.filter(...)`, de modo que a célula solo do extra não abre formulário; ajustar o comentário da linha 581 e os textos das linhas 16, 433, 598 e 686 para "o slot extra aceita apenas conversa rápida com NPC (interação de custo zero)".
- [ ] **Step 2:** `InteractionListEditor.jsx`: `PREDEFINED_TYPES = ['Treino', 'Sparring', 'Negociação', 'Aprendizado', 'Diálogo']`; em `changeType`, ao escolher `'Diálogo'` definir também `idlePointCost: 0` (usar o mesmo mecanismo de `update`; se `update` só aceitar um campo, aplicar dois `update`).
- [ ] **Step 3:** `cd frontend && npm run build`. Esperado: build ok. Conferir na tela (backend/DB descartáveis da receita do documento de pendências): NPC com interação Diálogo custo 0 aparece no extra; linha solo mostra "—" no extra. Screenshot.
