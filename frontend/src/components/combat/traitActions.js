/** Ações de traço do participante (o backend só manda `traits` ao Mestre e ao dono). */
export function traitActions(p, kind) {
  return (p.traits ?? []).flatMap((t) => (t.actions ?? []).filter((a) => a.kind === kind && a.combat).map((a) => {
    // traço concedido por outro: "CHAVE/ID"
    const [key, id] = a.id.includes('/') ? a.id.split('/') : [t.traitKey, a.id];
    return { ...a, trait: t, optionKey: `${key}.${id}` };
  }));
}
