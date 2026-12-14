import { useState } from 'react';
import { gmAdjust } from '../../api/characterSheets';
import { parseApiError } from '../../api/parseApiError';
import { useToast } from '../../contexts/ToastContext';

const BOMBS = {
  CICLO_LEVE: 'Oral Leve', CICLO_PESADO: 'Injetável Pesado', HORMONIO: 'Hormônio de Crescimento',
  SANGUE_TURBINADO: 'Sangue Turbinado', QUEIMADOR: 'Queimador', BOMBA_VETERINARIO: 'Bomba de Veterinário',
  ANFETAMINA: 'Anfetamina', ESTIMULANTE: 'Estimulante de Combate', ADRENALINA_SINTETICA: 'Adrenalina Sintética',
};
const EFFECTS = {
  PAVIO_CURTO: 'Pavio Curto: provocado, testa Mental ND 12',
  INSONIA: 'Insônia: Repousos até Simples',
  DISTENSAO: 'Distensão: sem treino',
  CORACAO_FORCADO: 'Coração Forçado: SP máximo reduzido até a Pressão zerar',
  TENDAO: 'Tendão Rompido: Membro Inútil',
  FIGADO: 'Fígado Sobrecarregado',
  CREATINA: 'Creatina',
};
const ATTR = { STR: 'FOR', DEX: 'DES', CON: 'CON' };
const CHOICES = {
  DISTENSAO: [['STR', 'Força'], ['DEX', 'Destreza'], ['CON', 'Constituição']],
  TENDAO: [['LEFT_ARM', 'Braço esquerdo'], ['RIGHT_ARM', 'Braço direito'], ['LEFT_LEG', 'Perna esquerda'], ['RIGHT_LEG', 'Perna direita']],
};

/** Pressão, Ciclos e efeitos das Bombas (§55); o Mestre ajusta a Pressão, encerra e resolve as escolhas. */
export default function PressurePanel({ sheetId, bombs, isMaster, onChange }) {
  const toast = useToast();
  const [value, setValue] = useState('');
  const [choices, setChoices] = useState({});
  const [busy, setBusy] = useState(false);
  const cycles = bombs?.cycles ?? [];
  const fight = bombs?.fight ?? [];
  const effects = bombs?.effects ?? [];
  const pending = bombs?.pending ?? [];
  const pressure = bombs?.pressure ?? 0;
  if (!isMaster && !pressure && !cycles.length && !fight.length && !effects.length) return null;

  async function adjust(body) {
    setBusy(true);
    try {
      onChange?.(await gmAdjust(sheetId, body));
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    } finally {
      setBusy(false);
    }
  }

  const endButton = (id, label) => isMaster && (
    <button type="button" className="btn-secondary !py-0.5 text-xs" disabled={busy} aria-label={`Encerrar ${label}`}
      onClick={() => adjust({ action: 'END_BOMB_ENTRY', targetId: id, reason: `Encerrado: ${label}` })}>Encerrar</button>
  );

  return (
    <div className="well flex flex-col gap-2 p-2">
      <p className="flex flex-wrap items-center gap-2">
        <span className="caption">Pressão {pressure}</span>
        {pressure >= 10 && <span className="tag tag-accent">uso visível</span>}
        {pressure > 0 && <span className="tag tag-accent">antidoping: positivo</span>}
      </p>
      <ul className="flex flex-col gap-1 text-sm">
        {cycles.map((c) => {
          const label = `${BOMBS[c.key] ?? c.key}${c.choice ? ` (${ATTR[c.choice]})` : ''}`;
          return (
            <li key={c.id} className="flex flex-wrap items-center justify-between gap-2">
              <span>Ciclo: {label}, {c.daysLeft} dia(s){c.trained ? '' : ', ainda sem treino'}{c.adulterated ? ', adulterado' : ''}</span>
              {endButton(c.id, label)}
            </li>
          );
        })}
        {fight.map((x, i) => <li key={`${x.key}-${i}`}>{BOMBS[x.key] ?? x.key}: Dado de Risco ao fim da luta ou no Repouso</li>)}
        {effects.map((e) => {
          const label = EFFECTS[e.kind] ?? e.kind;
          return (
            <li key={e.id} className="flex flex-wrap items-center justify-between gap-2">
              <span>{label}{e.target ? ` (${ATTR[e.target] ?? e.target})` : ''}{e.daysLeft != null ? `, ${e.daysLeft} dia(s)` : ''}</span>
              {endButton(e.id, label)}
            </li>
          );
        })}
        {pending.map((x) => {
          const options = CHOICES[x.kind] ?? [];
          const chosen = choices[x.id] ?? options[0]?.[0];
          return (
            <li key={x.id} className="flex flex-wrap items-center gap-2">
              <span>{x.kind === 'TENDAO' ? 'Tendão Rompido' : 'Distensão'}: escolha do narrador pendente</span>
              {isMaster && (
                <>
                  <select className="field !mt-0 !w-auto !py-0.5 text-xs" aria-label="Escolha do narrador" value={chosen}
                    onChange={(e) => setChoices({ ...choices, [x.id]: e.target.value })}>
                    {options.map(([k, v]) => <option key={k} value={k}>{v}</option>)}
                  </select>
                  <button type="button" className="btn-primary !py-0.5 text-xs" disabled={busy}
                    onClick={() => adjust({ action: 'RESOLVE_BOMB_PENDING', targetId: x.id, field: chosen, reason: 'Escolha do narrador' })}>
                    Resolver
                  </button>
                </>
              )}
            </li>
          );
        })}
      </ul>
      {isMaster && (
        <form className="no-print flex flex-wrap items-end gap-2" onSubmit={(e) => {
          e.preventDefault();
          if (value === '') return;
          adjust({ action: 'SET_PRESSURE', value: Number(value), reason: 'Ajuste manual de Pressão' }).then(() => setValue(''));
        }}>
          <label className="label">Definir Pressão
            <input type="number" min="0" className="field !w-24" value={value} onChange={(e) => setValue(e.target.value)} />
          </label>
          <button type="submit" className="btn-secondary" disabled={busy || value === ''}>Aplicar</button>
        </form>
      )}
    </div>
  );
}
