# Limitadores editáveis (design curto)

Item 1.4 de `2026-12-14-pendencias-pos-tracos.md`. Tamanho: pequeno, só front.

## Por quê
Os Limitadores podem subir por várias fontes (recompensas, Clãs, Specs, eventos); hoje só o Mestre os mexe, por ajuste avulso.

## Decisões (propostas por Claude, aceitas pelo usuário em 15/12/2026)
- O jogador edita no **Modo edição**, digitando o **valor final** do limitador; o front envia o **delta** como
  `ADJUST_LIMITER` (o servidor continua guardando só o ajuste em `limiterAdjustments`). O Mestre aprova como os demais campos.
- Os 9 limitadores (FOR, DES, CON, INT, CAR, MEN, HP, SP, PQ) ficam num bloco "Limitadores"; TAL não tem limitador.
- Limitador anulado por traço (`noLimiter`, ex.: Físico Perfeito) aparece travado ("sem limitador").
- Entra no resumo e na aprovação já existentes (`ChangeSummary`, "Limitador FOR +3"), com motivo obrigatório do Modo edição.

## Não faz
- Sem mudança no backend: `POST /character-sheets/{sid}/change-requests` já aceita `ADJUST_LIMITER` e a aprovação já o aplica.
- Sem guarda no servidor contra ajuste de limitador anulado por traço (o valor é ignorado no cálculo; ledger: Ruling).
- Não altera as regras de crescimento "Além do Limite".

## Verificação
Front sem testes automáticos no projeto: `npm run build` + fluxo pela API (propor +3 em FOR como jogador, aprovar como Mestre:
51 → 54).
