import { useState } from 'react';

// Variáveis oferecidas (valor vem do servidor); a ordem é a do seletor
const VARS = [
  ['STR', 'FOR'], ['DEX', 'DES'], ['CON', 'CON'], ['INT', 'INT'], ['CHA', 'CAR'], ['MEN', 'MEN'], ['TAL', 'TAL'],
  ['WEIGHT', 'Peso'], ['FAME', 'Fama'], ['UNDERWORLD_FAME', 'Fama do submundo'], ['HEAT', 'Calor'],
  ['FATIGUE_PHYSICAL', 'Desgaste Físico'], ['FATIGUE_MENTAL', 'Desgaste Mental'], ['ADRENALINE', 'Adrenalina'],
];
const SIDES = [2, 3, 4, 6, 8, 10, 12, 20];
const signed = (n) => (n >= 0 ? `+${n}` : `${n}`);

/** Texto de um ajuste (para a lista e a prévia). */
export function adjustmentText(a, variables) {
  if (a.kind === 'VALUE') return `${a.label} ${signed(a.value)}`;
  if (a.kind === 'VARIABLE') {
    const name = VARS.find(([k]) => k === a.variable)?.[1] ?? a.variable;
    const mult = a.value ?? 1;
    return `${mult === 1 ? '' : `${mult}× `}${name} (${signed((variables?.[a.variable] ?? 0) * mult)})`;
  }
  if (a.kind === 'DICE') return `${a.value < 0 ? '-' : '+'}${Math.abs(a.value)}d${a.sides}`;
  return `${a.label} removido`;
}

/**
 * Editor de equação (acerto ou dano): mostra as parcelas atuais, deixa tirar uma parcela e somar variável, número ou dado.
 * `parts` = parcelas fixas do perfil; `adj` = ajustes desta parte; `onChange` devolve a lista nova.
 */
export default function EquationEditor({ part, parts, adj, variables, onChange }) {
  const [kind, setKind] = useState('VARIABLE');
  const [variable, setVariable] = useState('STR');
  const [mult, setMult] = useState(1);
  const [label, setLabel] = useState('');
  const [num, setNum] = useState(1);
  const [count, setCount] = useState(1);
  const [sides, setSides] = useState(4);

  const removed = new Set(adj.filter((a) => a.kind === 'REMOVE').map((a) => a.label));
  const add = (a) => onChange([...adj, { part, ...a }]);

  function addCurrent() {
    if (kind === 'VARIABLE') add({ kind, variable, value: mult === 1 ? null : mult });
    else if (kind === 'VALUE') {
      if (!label.trim()) return;
      add({ kind, label: label.trim(), value: num });
      setLabel('');
    } else add({ kind, value: count, sides });
  }

  return (
    <div className="eq-editor">
      <p className="label">{part === 'HIT' ? 'Equação de acerto' : 'Equação de dano'}</p>
      <ul className="eq-list">
        {parts.map((p, i) => (
          <li key={`${p.source}-${i}`} className={removed.has(p.source) ? 'eq-row eq-off' : 'eq-row'}>
            <span>{p.source}</span>
            <span className="pick-tag">{signed(p.value)}</span>
            {p.value !== 0 && (
              <button type="button" className="eq-x" aria-label={removed.has(p.source) ? `Voltar ${p.source}` : `Tirar ${p.source}`}
                onClick={() => onChange(removed.has(p.source)
                  ? adj.filter((a) => !(a.kind === 'REMOVE' && a.label === p.source))
                  : [...adj, { part, kind: 'REMOVE', label: p.source }])}>
                {removed.has(p.source) ? '↺' : '×'}
              </button>
            )}
          </li>
        ))}
        {adj.map((a, i) => a.kind !== 'REMOVE' && (
          <li key={`a${i}`} className="eq-row eq-added">
            <span>{adjustmentText(a, variables)}</span>
            <button type="button" className="eq-x" aria-label="Remover ajuste" onClick={() => onChange(adj.filter((_, j) => j !== i))}>×</button>
          </li>
        ))}
      </ul>
      <div className="eq-add">
        <select className="field" aria-label="Tipo de ajuste" value={kind} onChange={(e) => setKind(e.target.value)}>
          <option value="VARIABLE">Variável</option>
          <option value="VALUE">Número</option>
          <option value="DICE">Dado</option>
        </select>
        {kind === 'VARIABLE' && (
          <>
            <select className="field" aria-label="Variável" value={variable} onChange={(e) => setVariable(e.target.value)}>
              {VARS.filter(([k]) => variables?.[k] !== undefined || k === 'ADRENALINE').map(([k, l]) => (
                <option key={k} value={k}>{l}{variables?.[k] !== undefined ? ` (${signed(variables[k])})` : ''}</option>
              ))}
            </select>
            <select className="field !w-20" aria-label="Multiplicador" value={mult} onChange={(e) => setMult(Number(e.target.value))}>
              {[-3, -2, -1, 1, 2, 3].map((m) => <option key={m} value={m}>{m}×</option>)}
            </select>
          </>
        )}
        {kind === 'VALUE' && (
          <>
            <input className="field" aria-label="Rótulo" placeholder="Rótulo (ex.: Posição alta)" maxLength={60}
              value={label} onChange={(e) => setLabel(e.target.value)} />
            <input type="number" className="field !w-20" aria-label="Valor" min={-99} max={99} value={num}
              onChange={(e) => setNum(Math.max(-99, Math.min(99, Number(e.target.value))))} />
          </>
        )}
        {kind === 'DICE' && (
          <>
            <input type="number" className="field !w-20" aria-label="Quantidade de dados" min={part === 'HIT' ? -10 : 1} max={10}
              value={count} onChange={(e) => setCount(Number(e.target.value) || 1)} />
            <select className="field !w-24" aria-label="Faces" value={sides} onChange={(e) => setSides(Number(e.target.value))}>
              {SIDES.map((s) => <option key={s} value={s}>d{s}</option>)}
            </select>
          </>
        )}
        <button type="button" className="btn-secondary" onClick={addCurrent}>Adicionar</button>
      </div>
    </div>
  );
}
