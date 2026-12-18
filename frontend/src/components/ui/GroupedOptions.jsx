import { RARITY, compareTraits } from './rarity';

/** `<option>`s de traços/Specs agrupados por raridade (do mais baixo ao mais alto). `value` escolhe o que vai no valor. */
export function RarityOptions({ items, value = (x) => x.id }) {
  const groups = [];
  [...items].sort(compareTraits).forEach((x) => {
    const label = RARITY[x.rarity]?.label ?? 'Outros';
    const g = groups.find((y) => y.label === label);
    if (g) g.items.push(x); else groups.push({ label, items: [x] });
  });
  return groups.map((g) => (
    <optgroup key={g.label} label={g.label}>
      {g.items.map((x) => <option key={value(x)} value={value(x)}>{x.name}</option>)}
    </optgroup>
  ));
}

/** `<option>`s de conhecimentos agrupados por área, em ordem alfabética. */
export function AreaOptions({ items }) {
  const by = {};
  items.forEach((k) => { (by[k.area || 'Sem área'] = by[k.area || 'Sem área'] ?? []).push(k); });
  return Object.keys(by).sort((a, b) => a.localeCompare(b, 'pt-BR')).map((a) => (
    <optgroup key={a} label={a}>
      {by[a].sort((x, y) => x.name.localeCompare(y.name, 'pt-BR')).map((k) => (
        <option key={k.key} value={k.key}>{k.name}{k.restricted ? ' (R)' : ''}</option>
      ))}
    </optgroup>
  ));
}
