import { useEffect, useState } from 'react';
import { listConsumables, listEquipment, listWeapons } from '../../api/catalog';

const cache = {}; // catálogos: carregam uma vez por sessão e campanha (itens do Mestre entram junto)
let scope = null; // campanha aberta; CampaignDetail define

/** Define a campanha cujos itens personalizados entram nos catálogos; chamado ao abrir a campanha. */
export function setCatalogCampaign(campaignId) { scope = campaignId ?? null; }
/** Esquece o cache (depois de criar/editar/excluir um item do Mestre). */
export function invalidateCatalog() { Object.keys(cache).forEach((k) => delete cache[k]); }

function useCatalog(name, loader) {
  const key = `${name}:${scope}`;
  const [list, setList] = useState(cache[key] ?? []);
  useEffect(() => {
    if (cache[key]) { setList(cache[key]); return undefined; }
    let active = true;
    loader(scope).then((d) => { cache[key] = d; if (active) setList(d); }).catch(() => {});
    return () => { active = false; };
  }, [key, loader]);
  return Object.fromEntries(list.map((w) => [w.key, w]));
}

/** Catálogo de armas (§42), indexado pela chave. */
export const useWeapons = () => useCatalog('weapons', listWeapons);
/** Catálogo de consumíveis (§44), indexado pela chave. */
export const useConsumables = () => useCatalog('consumables', listConsumables);
/** Catálogo de proteções e equipamentos (§43), indexado pela chave. */
export const useEquipment = () => useCatalog('equipment', listEquipment);
