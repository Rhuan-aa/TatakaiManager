import { useState } from 'react';

export const MAX_PINS = 8; // cabem numa tela de 720px sem rolagem

const read = (key) => {
  try {
    const v = JSON.parse(localStorage.getItem(key));
    return Array.isArray(v) ? v : [];
  } catch {
    return [];
  }
};

/**
 * NPCs fixados do Mestre, guardados neste navegador por usuário e campanha.
 * `pinned` traz só os que ainda estão na campanha; `toggle` devolve false quando o limite foi atingido.
 */
export function useNpcPins(userId, campaignId, npcs) {
  const key = `npcPins:${userId}:${campaignId}`;
  const [state, setState] = useState(() => ({ key, ids: read(key) }));
  const ids = state.key === key ? state.ids : read(key);
  const pinned = ids.map((id) => npcs.find((n) => n.id === id)).filter(Boolean);

  function toggle(id) {
    const current = pinned.map((n) => n.id); // gravar aqui também descarta quem saiu da campanha
    const has = current.includes(id);
    if (!has && current.length >= MAX_PINS) return false;
    const next = has ? current.filter((x) => x !== id) : [...current, id];
    setState({ key, ids: next });
    try { localStorage.setItem(key, JSON.stringify(next)); } catch { /* sem storage */ }
    return true;
  }

  return { pinned, toggle };
}
