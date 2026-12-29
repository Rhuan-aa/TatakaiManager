import { useContext, useEffect, useMemo, useState } from 'react';
import SheetTabs, { SheetTabPanel } from './SheetTabs';
import SheetImagePicker from './SheetImagePicker';
import LimiterRadar from './LimiterRadar';
import InjuryBoard from './InjuryBoard';
import FighterPlaceholder from './FighterPlaceholder';
import SheetVisibilityPanel from './SheetVisibilityPanel';
import NpcVisibilityButton from './NpcVisibilityButton';
import { exportSheet, getSheet, getSheetImageUrl, peekSheetImage, getNpcSheetMartial, listChangeRequests, runTraitAction, setNpcTracking } from '../../api/characterSheets';
import { getProgression } from '../../api/progression';
import { GRADS, lab } from '../catalog/artLabels';
import { listTraits } from '../../api/catalog';
import { Effects, Variations } from '../catalog/CatalogManager';
import { approveSheet, updateResources } from '../../api/characterSheets';
import { reopenBuild } from '../../api/characterBuild';
import { parseApiError } from '../../api/parseApiError';
import { useAuth } from '../../contexts/AuthContext';
import { useToast } from '../../contexts/ToastContext';
import CharacterSheetForm from './CharacterSheetForm';
import GmAdjustmentPanel from './GmAdjustmentPanel';
import { DeleteSheetBlock, ChangeRequestsBlock } from './SheetManagePanels';
import { IdentityEditor, SpecAdder, ChangedTag, EditBar, EditCtx, EditField, LimiterEditor, PendingBar, TraitAdder, changedParts, readOnlyCtl, useEditDraft } from './SheetEditMode';
import RollsPanel from './RollsPanel';
import ActivityLogPanel from './ActivityLogPanel';
import MartialPanel from './MartialPanel';
import TrainingPanel from './TrainingPanel';
import ProgressPanel from './ProgressPanel';
import SocialPanel from './SocialPanel';
import NotebookPanel from './NotebookPanel';
import { ATTRS, ALL_BODY_TYPES, DOMINANCES, BAND_LABELS, FATIGUE_LABELS, KEIKEN, KEIKEN_MIN, label } from './sheetRules';
import { RARITY, rarityTagStyle } from '../ui/rarity';
import RichText from '../ui/RichText';
import DetailCard from '../ui/DetailCard';
import InventoryGrid from './InventoryGrid';

const DOSE_LABELS = { ANALGESICO: 'Analgésico', CALMANTE: 'Calmante', POMADA: 'Pomada', TERMOGENICO: 'Termogênico', ENERGETICO: 'Energético',
  PRE_TREINO: 'Pré-Treino', ANFETAMINA: 'Anfetamina', ESTIMULANTE: 'Estimulante de Combate', ADRENALINA_SINTETICA: 'Adrenalina Sintética' };
import Icon from '../ui/Icon';
import PressurePanel from './PressurePanel';
import { KnowledgeAdder, KnowledgeList, RarityGroups, SpecItem, SpecKnowledgeAdder, useRefCatalogs } from './SpecsKnowledgeBlocks';
import { gmAdjust } from '../../api/characterSheets';
import BleedEdge from '../ui/BleedEdge';
import AuraLayers from '../ui/AuraLayers';
import ConditionFx from '../ui/ConditionFx';
import useSheetConditions from './useSheetConditions';
import { themeFor } from '../combat/conditionThemes';

const kg = (v) => (Math.round((v ?? 0) * 10) / 10).toString().replace('.', ',');

const STATUS = { DRAFT: 'Rascunho', PENDING_APPROVAL: 'Aguardando aprovação', COMPLETED: 'Aprovada', IN_BUILD: 'Em construção' };

const Hidden = ({ name }) => (
  <p className="caption inline-block">Seção oculta{name ? `: ${name}` : ''}</p>
);

// V-11: clique no número edita; Enter ou sair do campo salva, Esc cancela.
function InlineNumber({ value, label: lbl, onSave }) {
  const [draft, setDraft] = useState(null);
  function commit() {
    if (draft !== '' && Number(draft) !== value) onSave(Number(draft));
    setDraft(null);
  }
  if (!onSave) return <strong className="text-base">{value}</strong>;
  if (draft == null) {
    return (
      <button type="button" className="text-base font-bold underline decoration-dotted" title={`Editar ${lbl}`}
        aria-label={`${lbl} atual ${value}, clique para editar`} onClick={() => setDraft(String(value))}>
        {value}
      </button>
    );
  }
  return (
    <input type="number" min={0} autoFocus aria-label={`${lbl} atual`} className="field m-0 inline-block w-20 px-1 py-0 text-base"
      value={draft} onChange={(e) => setDraft(e.target.value)} onBlur={commit}
      onKeyDown={(e) => {
        if (e.key === 'Escape') setDraft(null);
        if (e.key === 'Enter') commit();
      }} />
  );
}

function Meter({ name, value, max, color, onSave, maxEdit }) {
  const ed = useContext(EditCtx);
  const pct = max > 0 ? Math.min(100, Math.round((value / max) * 100)) : 0;
  return (
    <div>
      <div className="flex items-baseline justify-between text-xs uppercase">
        <span className="font-bold">{name}</span>
        <span><InlineNumber value={value} label={name} onSave={onSave} /> / {ed && maxEdit
          ? <EditField label={`${name} máximo`} min={1} before={maxEdit.before} after={ed.draft.max[maxEdit.key] ?? maxEdit.before}
            onChange={(n) => ed.setMax(maxEdit.key, n)} readOnly={ed.readOnly} />
          : max}</span>
      </div>
      <div className="meter" role="meter" aria-label={name} aria-valuenow={value} aria-valuemin={0} aria-valuemax={max}>
        <div className="meter-fill" style={{ width: `${pct}%`, '--meter-color': color }} />
      </div>
    </div>
  );
}

const FATIGUE_MAX = 12;
// Barra de desgaste: enche de 0 a 12 (>= 12 = Colapso); cor interpola from->to pelo nível.
function FatigueMeter({ name, points, bandKey, kind, onSave }) {
  const pct = Math.round((Math.min(points, FATIGUE_MAX) / FATIGUE_MAX) * 100);
  const from = `var(--fatigue-${kind}-from)`;
  const to = `var(--fatigue-${kind}-to)`;
  return (
    <div>
      <div className="flex items-baseline justify-between text-xs uppercase">
        <span className="font-bold">Desgaste {name.toLowerCase()}</span>
        <span><InlineNumber value={points} label={`Desgaste ${name.toLowerCase()}`} onSave={onSave} /> / {FATIGUE_MAX} · {FATIGUE_LABELS[bandKey]}</span>
      </div>
      <div className="meter relative" role="meter" aria-label={`Desgaste ${name.toLowerCase()}`}
        aria-valuenow={Math.min(points, FATIGUE_MAX)} aria-valuemin={0} aria-valuemax={FATIGUE_MAX}
        aria-valuetext={`${points} pontos, ${FATIGUE_LABELS[bandKey]}`}>
        <div className="meter-fill" style={{ width: `${pct}%`, '--meter-color': `color-mix(in oklab, ${from} ${100 - pct}%, ${to})` }} />
        {[3, 6, 9].map((m) => (
          <span key={m} aria-hidden="true" className="absolute top-0 h-full"
            style={{ left: `${(m / FATIGUE_MAX) * 100}%`, borderLeft: '2px solid var(--line)' }} />
        ))}
      </div>
      <div className="relative mt-0.5 h-3 text-[10px] opacity-70" aria-hidden="true">
        {[3, 6, 9, 12].map((m) => (
          <span key={m} className="absolute -translate-x-full" style={{ left: `${(m / FATIGUE_MAX) * 100}%` }}>{m}</span>
        ))}
      </div>
    </div>
  );
}

function ProgressChip({ title, value, color, bar }) {
  const pct = bar ? (bar.max > 0 ? Math.min(100, (100 * bar.value) / bar.max) : 100) : 0;
  return (
    <div className="panel flex min-w-20 flex-col items-center px-3 py-1" style={{ borderColor: color }}>
      <span className="panel-title text-3xl leading-none" style={{ color }}>{value}</span>
      <span className="text-[10px] uppercase">{title}</span>
      {bar && (
        <div className="meter mt-1 w-full" style={{ height: 8, borderWidth: 2 }} role="meter" aria-label={`${title} até a próxima patente`}
          aria-valuenow={bar.value} aria-valuemin={0} aria-valuemax={bar.max}>
          <div className="meter-fill" style={{ width: `${bar.value > 0 ? Math.max(pct, 6) : 0}%`, '--meter-color': color }} />
        </div>
      )}
    </div>
  );
}

const svgProps = { width: 20, height: 20, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 2, 'aria-hidden': true };
const ICON = {
  ruler: <svg {...svgProps}><rect x="3" y="8" width="18" height="8" /><path d="M7 8v3M11 8v4M15 8v3M19 8v4" /></svg>,
  scale: <svg {...svgProps}><path d="M12 4v16M6 20h12M5 7h14M5 7l-3 7a3 3 0 006 0zM19 7l-3 7a3 3 0 006 0z" /></svg>,
  hand: <svg {...svgProps}><path d="M8 13V5a1.5 1.5 0 013 0v6M11 11V4a1.5 1.5 0 013 0v7M14 11V6a1.5 1.5 0 013 0v8c0 4-2 6-5 6-3 0-4-2-6-5l-1-2a1.5 1.5 0 012-2l2 2" /></svg>,
  belt: <svg {...svgProps}><path d="M2 10h20v4H2zM12 14l-3 7M12 14l3 7" /><rect x="10" y="9" width="4" height="6" /></svg>,
  pack: <svg {...svgProps}><path d="M6 8a6 6 0 0112 0v12H6zM9 14h6" /></svg>,
};
// Silhueta varia pela largura do tronco: ecto estreito, meso médio, endo largo.
function BodyIcon({ type }) {
  const w = { ECTOMORPH: 3, MESOMORPH: 5, ENDOMORPH: 7, PERFECT: 6 }[type] ?? 5;
  return (
    <svg {...svgProps}>
      <circle cx="12" cy="5" r="2.5" />
      <path d={`M${12 - w} 21c0-5 1-10 ${w}-10s${w} 5 ${w} 10z`} />
    </svg>
  );
}

function IdentityChip({ icon, title, value, color, corner }) {
  return (
    <div className="panel relative flex items-center gap-2 px-3 py-1.5" style={color ? { borderColor: color } : undefined}>
      {corner != null && (
        <span className="tag absolute right-1 top-1 px-1 text-[10px]" title="Modificador de peso" aria-label={`Modificador de peso ${corner}`}>{corner}</span>
      )}
      {icon}
      <div className="leading-tight">
        <div className="text-[10px] uppercase opacity-70">{title}</div>
        <div className="text-sm font-bold">{value}</div>
      </div>
    </div>
  );
}

const fmtMod = (m) => (m == null ? '—' : m > 0 ? `+${m}` : m < 0 ? `−${Math.abs(m)}` : '0');

const INAPT_BANDS = ['COLLAPSE', 'INEPT', 'DEFICIENT', 'UNTRAINED'];

/** Soma o que traços e clãs deram a um atributo: { traits: [[nome, flat]], flat, pct }. */
function gainsFor(sheet, en) {
  const out = { items: [], flat: 0, pct: 0 };
  [...(sheet.traits ?? []), ...(sheet.clans ?? [])].forEach((x) => {
    const g = x.buildGains;
    const f = g?.attributeFlat?.[en] ?? 0;
    const p = g?.attributePercent?.[en] ?? 0;
    if (f || p) { out.items.push(`${x.name}: ${f ? `${f > 0 ? '+' : ''}${f}` : ''}${p ? ` ${p > 0 ? '+' : ''}${p}%` : ''}`.trim()); out.flat += f; out.pct += p; }
  });
  return out;
}

function AttributeCard({ a, v, m, lim, bandKey, gains }) {
  const ed = useContext(EditCtx);
  const inapt = INAPT_BANDS.includes(bandKey);
  const pct = lim > 0 ? Math.min(100, Math.round((v / lim) * 100)) : 0;
  return (
    <div className="panel attr-tile">
      <div className="attr-tile-head">
        <span>{a.label}</span>
        <span className="tag" style={inapt && m != null ? { borderColor: 'var(--accent)', color: 'var(--accent)' } : undefined}
          title={m == null ? 'Estado crítico (valor 0)' : 'Modificador'}
          aria-label={m == null ? 'Modificador crítico' : `Modificador ${fmtMod(m)}`}>
          {fmtMod(m)}
        </span>
      </div>
      <div className="flex flex-col gap-1 p-2">
        {ed ? (
          <EditField label={a.label} before={v} after={ed.draft.attrs[a.enumName] ?? v}
            onChange={(n) => ed.setAttr(a.enumName, n)} className="text-2xl" readOnly={ed.readOnly} />
        ) : <div className="panel-title text-4xl leading-none">{v}</div>}
        {gains && gains.items.length > 0 && (
          <div className="flex flex-wrap gap-1 text-[10px]" title={gains.items.join('\n')}>
            {gains.flat !== 0 && <span className="tag-accent">{gains.flat > 0 ? '+' : ''}{gains.flat} traços</span>}
            {gains.pct !== 0 && <span className="tag-accent">{gains.pct > 0 ? '+' : ''}{gains.pct}%</span>}
          </div>
        )}
        {lim != null && (
          <div>
            <div className="meter" style={{ height: 8, borderWidth: 2 }} role="meter" aria-label={`${a.label} em relação ao limitador`}
              aria-valuenow={v} aria-valuemin={0} aria-valuemax={lim}>
              <div className="meter-fill" style={{ width: `${pct}%`, '--meter-color': inapt ? 'var(--accent)' : 'var(--text)' }} />
            </div>
            <div className="mt-0.5 text-[10px] uppercase opacity-70">Lim {lim}</div>
          </div>
        )}
        <div className={`text-[10px] uppercase ${inapt ? 'font-bold text-[var(--accent)]' : 'opacity-70'}`}>{BAND_LABELS[bandKey]}</div>
      </div>
    </div>
  );
}

function Block({ id, title, aside, collapsible, defaultOpen = false, changed, children }) {
  const [open, setOpen] = useState(!collapsible || defaultOpen);
  return (
    <section id={id} className={`panel scroll-mt-4 p-4${changed ? ' block-changed' : ''}`}>
      <div className={`flex flex-wrap items-start gap-2 ${open ? 'mb-4' : ''}`}>
        {collapsible ? (
          <button type="button" className="flex flex-1 items-start gap-2 text-left" aria-expanded={open}
            onClick={() => setOpen((o) => !o)}>
            <h3 className="panel-title ribbon">{title}</h3>
            <span aria-hidden="true" className="ml-auto text-xs">{open ? '▲' : '▼'}</span>
          </button>
        ) : <h3 className="panel-title ribbon">{title}</h3>}
        {changed && <ChangedTag />}
        {aside && <span className="ml-auto">{aside}</span>}
      </div>
      <div className={`collapsible-body${open ? '' : ' is-collapsed'}`}>{children}</div>
    </section>
  );
}

const COVERAGE = { AUTO: 'Automático', PARTIAL: 'Parcial', TEXT: 'Só texto' };

// V-13: recolhido mostra nome + tags; ao abrir, busca efeitos/variações no catálogo (versão atual, não o snapshot).
function TraitItem({ t, campaignId, isNpc, sheetId, canUse, isMaster, onChange }) {
  const toast = useToast();
  const [chosen, setChosen] = useState({});
  const [rivals, setRivals] = useState([]);
  const needsRivals = (t.actions ?? []).some((a) => a.options?.[0]?.id === '@RIVALS');
  useEffect(() => {
    if (!needsRivals) return undefined;
    let active = true;
    getProgression(sheetId).then((p) => active && setRivals((p.rivals ?? []).map((r) => ({ id: r.id, label: r.name }))))
      .catch(() => {});
    return () => { active = false; };
  }, [needsRivals, sheetId]);
  const optionsOf = (a) => (a.options?.[0]?.id === '@RIVALS' ? rivals : a.options ?? []);
  const buttons = canUse
    ? (t.actions ?? []).filter((a) => a.kind === 'BUTTON' && !a.combat && (!a.masterOnly || isMaster)) : [];
  async function run(a) {
    try {
      const option = chosen[a.id] ?? optionsOf(a)[0]?.id;
      onChange?.(await runTraitAction(sheetId, t.id, { action: a.id, ...(option ? { option } : {}) }));
      toast(`${a.label}: feito`, 'success');
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }
  const ed = useContext(EditCtx);
  const [full, setFull] = useState();
  async function load() {
    if (full !== undefined) return;
    try {
      setFull((await listTraits(campaignId)).find((c) => c.id === t.traitId) ?? null);
    } catch {
      setFull(null);
    }
  }
  // a impressão leva o texto completo, mesmo sem o pop-up ter sido aberto
  useEffect(() => {
    window.addEventListener('beforeprint', load);
    return () => window.removeEventListener('beforeprint', load);
  });
  const removed = ed?.draft.remove.includes(t.id);
  return (
    <li className={`flex items-stretch gap-2${removed ? ' edit-changed' : ''}`}>
      <DetailCard title={t.name} color={RARITY[t.rarity]?.color} preview={t.description} onOpen={load} className={removed ? 'edit-removed' : ''}
        tags={<>
          <span className="tag" style={rarityTagStyle(t.rarity)}>{RARITY[t.rarity]?.label ?? t.rarity}</span>
          {/* origem na ficha (não no catálogo); NPC não passa pela Construção, então a etiqueta não diz nada */}
          {!isNpc && <span className="tag">{t.acquiredIn === 'CAMPAIGN' ? 'Ganho em jogo' : 'Construção'}</span>}
          <span className="tag">{COVERAGE[t.coverage] ?? COVERAGE.TEXT}</span>
          {full === null && <span className="tag">Fora do catálogo</span>}
        </>}>
        <div className="mt-2 flex flex-col gap-2">
          {t.note && <p className="hint">{t.note}</p>}
          {t.counters?.map((k) => (
            <div key={k.key} className="flex items-center gap-2">
              <span className="label">{k.label}</span>
              <div className="meter flex-1" role="meter" aria-label={k.label} aria-valuenow={k.value} aria-valuemin={0} aria-valuemax={k.max}>
                <div className="meter-fill" style={{ width: `${k.max > 0 ? Math.min(100, (k.value / k.max) * 100) : 0}%` }} />
              </div>
              <span className="tag">{k.value}/{k.max}</span>
            </div>
          ))}
          {buttons.map((a) => (
            <div key={a.id} className="flex flex-wrap items-center gap-2">
              {optionsOf(a).length > 0 && (
                <select className="field !mt-0 !w-auto" aria-label={`Opção de ${a.label}`}
                  value={chosen[a.id] ?? optionsOf(a)[0].id} onChange={(e) => setChosen({ ...chosen, [a.id]: e.target.value })}>
                  {optionsOf(a).map((o) => <option key={o.id} value={o.id}>{o.label}</option>)}
                </select>
              )}
              <button type="button" className="btn-ghost" disabled={!a.available} title={a.reason ?? undefined}
                onClick={() => run(a)}>
                {a.label}{a.maxUses ? ` (${a.usesLeft}/${a.maxUses})` : ''}
              </button>
              {!a.available && a.reason && <span className="hint">{a.reason}</span>}
            </div>
          ))}
          {t.description && <RichText text={t.description} />}
          {full && <Effects effects={full.effects} />}
          {full && <Variations variations={full.variations} />}
        </div>
      </DetailCard>
      {ed && !ed.readOnly && (
        <button type="button" className="btn-ghost shrink-0" onClick={() => ed.toggleRemove(t.id)}>
          {removed ? 'Manter' : 'Remover'}
        </button>
      )}
      {removed && ed.readOnly && <span className="tag-accent tag shrink-0 self-start m-1">será removido</span>}
    </li>
  );
}

/** Imagem autenticada da ficha como blob; revoga o object URL ao trocar/desmontar. */
function useSheetImage(sheet, kind, has) {
  const [, loaded] = useState(null);
  useEffect(() => {
    if (!has) return undefined;
    let active = true;
    getSheetImageUrl(sheet.id, kind).then((x) => active && loaded(x)).catch(() => {});
    return () => { active = false; };
  }, [sheet.id, sheet.version, kind, has]);
  // lido do cache na renderização: nunca mostra a imagem da ficha anterior
  return has ? peekSheetImage(sheet.id, kind) : null;
}

/** Artes/bases/técnicas do NPC liberadas ao jogador (o servidor já filtra por ARTS/BASES/TECHNIQUES). */
const npcMartialCache = new Map(); // voltar à aba não pisca o skeleton
function NpcMartialView({ campaignId, npcId }) {
  const key = `${campaignId}:${npcId}`;
  const [m, setRaw] = useState(() => npcMartialCache.get(key) ?? null);
  useEffect(() => {
    let active = true;
    const setM = (x) => { npcMartialCache.set(key, x); if (active) setRaw(x); };
    getNpcSheetMartial(campaignId, npcId).then(setM).catch(() => setM({ arts: [], techniques: [] }));
    return () => { active = false; };
  }, [campaignId, npcId, key]);
  if (!m) return <div className="flex flex-col gap-4" aria-busy="true"><div className="skeleton h-24 w-full" /><div className="skeleton h-24 w-full" /></div>;
  const list = (kind) => m.techniques.filter((t) => t.kind === kind);
  const group = (title, items) => items.length > 0 && (
    <Block title={title}>
      <ul className="flex flex-wrap gap-2">
        {items.map((t) => (
          <li key={t.id} className="bubble p-2 text-sm">
            <strong className="panel-title">{t.name}</strong> <span className="tag">{lab(GRADS, t.graduation)}</span>
          </li>
        ))}
      </ul>
    </Block>
  );
  const empty = m.arts.length === 0 && m.techniques.length === 0;
  return (
    <div className="flex flex-col gap-4">
      {empty && <p className="text-sm">Nada liberado.</p>}
      {m.arts.length > 0 && (
        <Block title="Artes">
          <ul className="flex flex-wrap gap-2">
            {m.arts.map((a) => (
              <li key={a.id} className="bubble p-2 text-sm">
                <strong className="panel-title">{a.artName}</strong> <span className="tag">{lab(GRADS, a.graduation)}</span>
              </li>
            ))}
          </ul>
        </Block>
      )}
      {group('Bases', list('BASE'))}
      {group('Técnicas', list('TECHNIQUE'))}
    </div>
  );
}

/** Nome no topo da ficha; o Mestre renomeia ali mesmo (o jogador pede pelo Modo edição). */
function SheetTitle({ name, onRename }) {
  const [draft, setDraft] = useState(null);
  if (draft == null) {
    return (
      <div className="flex flex-1 flex-wrap items-center gap-2">
        <h2 className="panel-title text-2xl">{name}</h2>
        {onRename && <button type="button" className="btn-ghost no-print text-sm" onClick={() => setDraft(name)}>Renomear</button>}
      </div>
    );
  }
  return (
    <form className="flex flex-1 flex-wrap items-center gap-2" onSubmit={async (e) => {
      e.preventDefault();
      const next = draft.trim();
      if (next && next !== name) await onRename(next);
      setDraft(null);
    }}>
      <input autoFocus required maxLength={100} pattern="[^<>]*" className="field !mt-0 min-w-0 flex-1" aria-label="Nome do personagem"
        value={draft} onChange={(e) => setDraft(e.target.value)} onKeyDown={(e) => { if (e.key === 'Escape') { e.stopPropagation(); setDraft(null); } }} />
      <button type="submit" className="btn-primary">Salvar</button>
      <button type="button" className="btn-ghost" onClick={() => setDraft(null)}>Cancelar</button>
    </form>
  );
}

function InteractionsBlock({ items }) {
  return (
    <Block title="Interações">
      {items.length === 0 ? <p className="text-sm">Nenhuma interação.</p> : (
        <ul className="flex flex-col gap-2">
          {items.map((it, i) => (
            <li key={i} className="bubble p-2 text-sm">
              <div className="flex flex-wrap items-center gap-2">
                <strong className="panel-title">{it.name}</strong>
                {it.type && <span className="tag">{it.type}</span>}
                <span className="tag tag-accent">{it.idlePointCost} pts de ócio</span>
              </div>
              {it.description && <p className="mt-1 opacity-80">{it.description}</p>}
            </li>
          ))}
        </ul>
      )}
    </Block>
  );
}

export default function CharacterSheetView({ sheet, isMaster: isCampaignMaster, campaignId, refreshKey = 0, onChange, onBack, onDeleted, focusSection, interactions, extraTabs }) {
  const embedded = !!extraTabs; // dentro da tela de NPC: o nome e as ações ficam no cabeçalho dela
  const { user } = useAuth();
  const toast = useToast();
  const ref = useRefCatalogs(campaignId);
  const [editing, setEditing] = useState(false);
  const [editMode, setEditMode] = useState(false);
  const editCtl = useEditDraft();
  // Pedido de alteração pendente (dono e Mestre veem; os outros jogadores não).
  const [pendingReq, setPendingReq] = useState(null);
  const [pendingRev, setPendingRev] = useState(0);
  const tracksChanges = sheet.npcId == null && sheet.buildStatus === 'COMPLETED'
    && (sheet.ownerUserId === user?.userId || isCampaignMaster);
  useEffect(() => {
    if (!tracksChanges) { setPendingReq(null); return undefined; }
    let active = true;
    listChangeRequests(sheet.id)
      .then((list) => active && setPendingReq(list.find((r) => r.status === 'PENDING') ?? null))
      .catch(() => active && setPendingReq(null));
    return () => { active = false; };
  }, [tracksChanges, sheet.id, sheet.version, refreshKey, pendingRev]);
  const pendingCtl = useMemo(() => (pendingReq ? readOnlyCtl(sheet, pendingReq.changes) : null), [pendingReq, sheet]);
  const [addingItem, setAddingItem] = useState(false);
  const condFx = useSheetConditions(campaignId, sheet.id);
  const [reason, setReason] = useState('');
  const isOwner = sheet.ownerUserId === user?.userId;
  const isNpc = sheet.npcId != null;
  // Ficha de NPC: o dono age como Mestre; o Mestre da campanha só lê.
  const isMaster = isNpc ? isOwner : isCampaignMaster;
  const draft = isNpc || sheet.buildStatus === 'DRAFT';

  const FOCUS_TAB = { martial: 'martial', notebook: 'martial', progress: 'progress', approval: 'settings', changes: 'overview' };
  const tabKey = `sheetTab:${sheet.id}`;
  const [tab, setTab] = useState(() => {
    if (FOCUS_TAB[focusSection]) return FOCUS_TAB[focusSection];
    try { return sessionStorage.getItem(tabKey) || 'overview'; } catch { return 'overview'; }
  });
  const [printing, setPrinting] = useState(false);
  function selectTab(id) {
    setTab(id);
    try { sessionStorage.setItem(tabKey, id); } catch { /* sem storage */ }
  }
  useEffect(() => {
    const on = () => setPrinting(true);
    const off = () => setPrinting(false);
    window.addEventListener('beforeprint', on);
    window.addEventListener('afterprint', off);
    return () => { window.removeEventListener('beforeprint', on); window.removeEventListener('afterprint', off); };
  }, []);

  // Âncora vinda da aba Aprovações: abre a aba certa e rola até o bloco (de novo quando os painéis assíncronos mudam a altura).
  useEffect(() => {
    if (!focusSection) return undefined;
    if (FOCUS_TAB[focusSection]) setTab(FOCUS_TAB[focusSection]);
    const go = () => document.getElementById(`sheet-${focusSection}`)?.scrollIntoView({ block: 'start' });
    const t0 = setTimeout(go, 50);
    const t = setTimeout(go, 600);
    return () => { clearTimeout(t0); clearTimeout(t); };
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [focusSection]);

  const portraitUrl = useSheetImage(sheet, 'PORTRAIT', sheet.hasPortrait);
  const bodyUrl = useSheetImage(sheet, 'FULL_BODY', sheet.hasFullBody);

  const [reopenReason, setReopenReason] = useState('');
  async function reopen(e) {
    e.preventDefault();
    try {
      await reopenBuild(sheet.id, { reason: reopenReason.trim() });
      toast('Construção reaberta.');
      setReopenReason('');
      onChange({ ...sheet, buildStatus: 'IN_BUILD' });
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  async function decide(approved) {
    try {
      onChange(await approveSheet(sheet.id, { approved, reason: reason.trim() || null }));
      toast(approved ? 'Ficha aprovada.' : 'Ficha devolvida para ajustes.');
      setReason('');
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  if (editing && isOwner && draft) {
    return (
      <div className="panel p-4">
        <h2 className="panel-title mb-3">Editar ficha</h2>
        <CharacterSheetForm
          campaignId={campaignId}
          npcId={sheet.npcId}
          sheet={sheet}
          onSaved={(s) => { setEditing(false); onChange(s); }}
          onCancel={() => setEditing(false)}
        />
      </div>
    );
  }

  const { resources: r, fatigue: f, progress: p, derived: d } = sheet;
  const canEditResources = isOwner || isMaster;
  // Modo edição: só o dono (não Mestre) de ficha pronta; o Mestre já ajusta direto.
  const canEditMode = !isNpc && isOwner && !isMaster && sheet.buildStatus === 'COMPLETED';
  const ed = pendingCtl ?? (editMode && canEditMode ? editCtl : null);
  const parts = changedParts(sheet, ed);
  const saveResource = (key) => canEditResources ? async (n) => {
    try {
      onChange(await updateResources(sheet.id, { [key]: n }));
      toast('Recursos atualizados.');
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  } : undefined;

  const vitals = r ? [
    ['HP', r.currentHp, r.effectiveHpMax, 'var(--meter-hp)', 'currentHp', 'HP', r.hpMax],
    ['SP', r.currentSp, r.spMax, 'var(--meter-sp)', 'currentSp', 'SP', r.spMax],
    ['PQ', r.currentKp, r.kpMax, 'var(--meter-kp)', 'currentKp', 'KP', r.kpMax],
  ].filter((v) => v[1] != null) : [];
  const meters = vitals.length > 0 && vitals.map(([name, value, max, color, field, key, before]) => (
    <Meter key={name} name={name} value={value} max={max} color={color} onSave={saveResource(field)} maxEdit={{ key, before }} />
  ));

  const rev = refreshKey + sheet.version;
  const seesPrivate = isOwner || isMaster;
  // Jogador vendo ficha de NPC: o servidor manda as seções liberadas e zera o resto; seção oculta some da tela.
  const npcView = sheet.visibleSections != null;
  const show = (has) => has || !npcView;
  // Eixos sem valor (recurso oculto) saem do gráfico; com menos de 3 não há polígono.
  const axes = sheet.attributes && d?.limiters ? [
    ...ATTRS.filter((a) => a.key !== 'tal').map((a) => ({ key: a.key, label: a.label, value: sheet.attributes[a.enumName], limit: d.limiters[a.enumName] })),
    { key: 'hp', label: 'HP', value: r?.hpMax, limit: d.hpLimiter },
    { key: 'sp', label: 'SP', value: r?.spMax, limit: d.spLimiter },
    { key: 'kp', label: 'PQ', value: r?.kpMax, limit: d.kpLimiter },
  ].filter((a) => a.limit != null).filter((a) => a.value != null && a.limit != null) : [];
  const radarAxes = axes.length >= 3 ? axes : null;

  const attrBlock = show(sheet.attributes) && (
      <Block title="Atributos" changed={parts.attrs}>
        {!sheet.attributes ? <Hidden name="atributos" /> : (
          <div className="sheet-attrs">
            {ATTRS.map((a) => (
              <AttributeCard key={a.key} a={a} v={sheet.attributes[a.enumName]} m={d?.mods?.[a.enumName]} lim={d?.limiters?.[a.enumName]}
                bandKey={d?.bands?.[a.enumName]} gains={gainsFor(sheet, a.enumName)} />
            ))}
          </div>
        )}
      </Block>
  );
  // NPC separa TRAITS de CLANS; no jogador as duas vêm juntas.
  const traitsBlock = show(sheet.traits || sheet.clans) && (
      <Block title="Traços" changed={parts.traits}>
        {!sheet.traits && !sheet.clans ? <Hidden name="traços" /> : (
          <div className="flex flex-col gap-3">
            {sheet.traits && (sheet.traits.length === 0 ? <p className="text-sm">Nenhum traço.</p> : (
              <ul className="sheet-traits">
                {sheet.traits.filter((t) => t.kind !== 'SPEC').map((t) => <TraitItem key={t.id} t={t} campaignId={campaignId} isNpc={isNpc} sheetId={sheet.id}
                  canUse={isOwner || isMaster} isMaster={isMaster} onChange={onChange} />)}
              </ul>
            ))}
            {ed && <TraitAdder ctl={ed} campaignId={campaignId ?? sheet.campaignId} />}
            {(sheet.clans ?? []).map((c) => (
              <div key={c.id} className="bubble p-2 text-sm">
                <strong>Clã {c.name}</strong>
                {c.heritage?.length > 0 && (
                  <ul className="mt-1 list-disc pl-5">
                    {c.heritage.map((h) => <li key={h}><RichText text={h} /></li>)}
                  </ul>
                )}
              </div>
            ))}
          </div>
        )}
      </Block>
  );

  const specList = (sheet.traits ?? []).filter((t) => t.kind === 'SPEC');
  const knowList = sheet.knowledge ?? [];
  async function gm(body, msg) {
    try { onChange?.(await gmAdjust(sheet.id, { reason: 'Ajuste do Mestre', ...body })); toast(msg, 'success'); }
    catch (err) { toast(parseApiError(err).message, 'error'); }
  }
  const specsBlock = show(sheet.traits) && (specList.length > 0 || isMaster || ed) && (
    <Block title="Specs" changed={parts.specs}>
      {specList.length === 0 ? <p className="text-sm">Nenhuma Spec.</p> : (
        <RarityGroups items={specList} render={(t) => <SpecItem key={t.id} t={t} specs={ref.specs} canRemove={isMaster}
          onRemove={(x) => gm({ action: 'REMOVE_TRAIT', targetId: x.id }, 'Spec removida')}
          ed={ed} />} />
      )}
      {ed && <SpecAdder ctl={ed} specs={ref.specs} have={new Set(specList.map((t) => t.name))} />}
    </Block>
  );
  const knowledgeBlock = show(sheet.knowledge) && (knowList.length > 0 || isMaster || ed) && (
    <Block title="Conhecimentos" changed={parts.knowledge}>
      <div className="flex flex-col gap-3">
        <KnowledgeList items={knowList} defs={ref.knowledge} canEdit={isMaster} ed={ed}
          onSet={(key, level) => gm({ action: 'SET_KNOWLEDGE', field: key, value: level }, 'Nível atualizado')}
          onRemove={(k) => gm({ action: 'REMOVE_KNOWLEDGE', field: k.key }, 'Conhecimento removido')} />
        {ed && <KnowledgeAdder ctl={ed} knowledge={ref.knowledge} have={new Set(knowList.map((k) => k.key))} />}
        {isMaster && <SpecKnowledgeAdder sheetId={sheet.id} specs={ref.specs} knowledge={ref.knowledge} onChange={onChange}
          have={{ specs: new Set(specList.map((t) => t.name)), knowledge: new Set(knowList.map((k) => k.key)) }} />}
      </div>
    </Block>
  );

  const overview = (
    <div className="sheet-overview">
      <div className="sheet-col">
        {/* NPC: o retrato já aparece no detalhe do NPC; a ficha fica enxuta */}
        {!isNpc && (
          <div className="portrait-frame cond-host">
            <AuraLayers keys={condFx.map((c) => c.key)} />
            {portraitUrl
              ? <img src={portraitUrl} alt={`Retrato de ${sheet.name}`} />
              : <FighterPlaceholder className="portrait-ph" />}
          </div>
        )}
        <div className="panel hero-card p-3">
          <div className="grid grid-cols-2 gap-2" aria-label="Identidade">
            <IdentityChip icon={ICON.ruler} title="Altura" value={`${sheet.heightM} m`} />
            <IdentityChip icon={<BodyIcon type={sheet.bodyType} />} title="Tipo corporal" value={label(ALL_BODY_TYPES, sheet.bodyType)} />
            <IdentityChip icon={ICON.hand} title="Dominância" value={label(DOMINANCES, sheet.dominance)} />
            <IdentityChip icon={ICON.scale} title="Peso" value={`${sheet.weightKg} kg`} corner={d?.weightMod} />
            {d && <IdentityChip icon={ICON.pack} title="Carga" value={`${kg(d.carriedKg)} / ${d.carryKg} kg`} />}
            {p && <IdentityChip icon={ICON.belt} title="Keiken" value={KEIKEN[p.keiken]} color="var(--keiken)" />}
          </div>
          {ed && <IdentityEditor sheet={sheet} ctl={ed} />}
        </div>
        {/* NPC não tem retrato aqui: os atributos sobem para baixo da identidade */}
        {isNpc && attrBlock}
      </div>

      <div className="sheet-col">
        {isNpc && interactions && <InteractionsBlock items={interactions} />}
        {condFx.length > 0 && (
          <div className="panel flex flex-wrap items-center gap-2 p-2" aria-label="Condições em combate">
            <span className="caption">Em combate</span>
            {condFx.map((c) => {
              const t = themeFor(c.key, c.name);
              return (
                <span key={c.id} className="cond-chip" style={{ '--fx-color': t.color }}>
                  <Icon name={t.icon} size={16} />{t.word} {c.name}
                </span>
              );
            })}
          </div>
        )}
        {show(r || f) && !(embedded && r?.openWounds == null && !f && !p) && <Block title={embedded ? 'Desgaste e feridas' : 'Recursos'} changed={parts.resources}>
          {!r && !f ? <Hidden name="recursos" /> : (
            <>
              {!embedded && meters && <div className="flex flex-col gap-3">{meters}</div>}
              {r?.openWounds != null && (
                <p className="mt-3 text-sm">
                  Feridas abertas: <strong>{r.openWounds}</strong>
                  {r.effectiveHpMax !== r.hpMax && ` · HP máx. base ${r.hpMax}`}
                </p>
              )}
              {f && (
                <div className="mt-3 flex flex-col gap-2">
                  <p className="caption">Desgaste (cansaço)</p>
                  <FatigueMeter name="Físico" points={f.physical} bandKey={f.physicalBand} kind="physical" onSave={saveResource('physicalFatigue')} />
                  <FatigueMeter name="Mental" points={f.mental} bandKey={f.mentalBand} kind="mental" onSave={saveResource('mentalFatigue')} />
                  {f.doses?.length > 0 && (
                    <p className="hint" title="Valem até o próximo Repouso; repetir a mesma dose dobra o Colateral">
                      Doses até o Repouso: {f.doses.map((x) => `${DOSE_LABELS[x.key] ?? x.key}${x.count > 1 ? ` ×${x.count}` : ''}`
                        + (x.masked > 0 ? ` (esconde ${x.masked})` : '')).join(' · ')}
                    </p>
                  )}
                  <PressurePanel sheetId={sheet.id} bombs={f.bombs} isMaster={isMaster} onChange={onChange} />
                </div>
              )}
              {p && (
                <div className="mt-3 flex flex-wrap gap-2">
                  <ProgressChip title="EL" value={p.fightExperience} color="var(--chip-el)"
                    bar={{ value: p.fightExperience - (KEIKEN_MIN[p.keiken] ?? 0), max: p.nextKeikenAt == null ? 0 : p.nextKeikenAt - (KEIKEN_MIN[p.keiken] ?? 0) }} />
                  <ProgressChip title="PS pendentes" value={p.pendingOvercomePoints} color="var(--chip-ps)" />
                  {ed && (!ed.readOnly || ed.draft.el != null || ed.draft.ps != null) && (
                    <div className="flex items-end gap-3">
                      <label className="label">EL (só aumenta)
                        <EditField label="EL" min={p.fightExperience} before={p.fightExperience} after={ed.draft.el ?? p.fightExperience} onChange={ed.setEl} readOnly={ed.readOnly} />
                      </label>
                      <label className="label">PS pendentes
                        <EditField label="PS pendentes" before={p.pendingOvercomePoints} after={ed.draft.ps ?? p.pendingOvercomePoints} onChange={ed.setPs} readOnly={ed.readOnly} />
                      </label>
                    </div>
                  )}
                </div>
              )}
            </>
          )}
        </Block>}
        {show(radarAxes) && <Block title="Limitadores" changed={parts.limiters}>
          {!radarAxes ? <Hidden name="atributos ou recursos" /> : (
            <div className="flex flex-col items-center gap-2">
              <LimiterRadar axes={radarAxes} />
              <p className="hint">Vértice destacado = acima do limitador.</p>
              {ed && (
                <div className="w-full">
                  <p className="hint mb-1">Os limitadores podem subir (recompensas, Clãs, Specs). Digite o valor final; o Mestre aprova.</p>
                  <LimiterEditor sheet={sheet} ctl={ed} />
                </div>
              )}
            </div>
          )}
        </Block>}
      </div>

      <div className="sheet-col">
        {show(sheet.injuries) && <Block title="Ferimentos">
          {!sheet.injuries ? <Hidden name="ferimentos" /> : (
            <InjuryBoard sheet={sheet} isMaster={isMaster} onChange={onChange} conditions={condFx.map((c) => c.key)} />
          )}
        </Block>}
        {!isNpc && attrBlock}
      </div>
    </div>
  );

  const martial = seesPrivate && (
    <div className="flex flex-col gap-4">
      <Block id="sheet-martial" title="Artes marciais">
        <MartialPanel sheetId={sheet.id} campaignId={campaignId} isMaster={isMaster} isOwner={isOwner} refreshKey={rev} />
      </Block>
      {!isNpc && (
        <>
          <Block id="sheet-notebook" title="Caderno Marcial e Forja">
            <NotebookPanel sheetId={sheet.id} isMaster={isMaster} isOwner={isOwner} refreshKey={rev} />
          </Block>
        </>
      )}
    </div>
  );

  const training = seesPrivate && !isNpc && (
    <Block id="sheet-training" title="Treinos">
      <TrainingPanel sheetId={sheet.id} isMaster={isMaster} refreshKey={rev} />
    </Block>
  );

  const inventory = (
    <Block title="Inventário" changed={parts.inventory} aside={isMaster && sheet.inventory && (
      <button type="button" className={addingItem ? 'btn-ghost' : 'btn-primary'} aria-expanded={addingItem}
        onClick={() => setAddingItem((v) => !v)}>
        {addingItem ? 'Fechar' : <><Icon name="plus" size={16} /> Adicionar item</>}
      </button>
    )}>
      {addingItem && (
        <div className="well mb-4 p-3">
          <GmAdjustmentPanel sheet={sheet} campaignId={campaignId} only="ADD_ITEM" onDone={(u) => { setAddingItem(false); onChange(u); }} />
        </div>
      )}
      {sheet.money == null || !sheet.inventory ? <Hidden name="inventário" /> : (
        <InventoryGrid items={sheet.inventory} money={sheet.money} derived={d} artUrl={isNpc ? null : bodyUrl ?? portraitUrl} campaignId={campaignId ?? sheet.campaignId}
          sheetId={sheet.id} canUse={seesPrivate && sheet.combatReady} canMove={seesPrivate} sheet={sheet} onChange={onChange} />
      )}
    </Block>
  );

  const hasProgress = seesPrivate && !isNpc && p;
  const progress = hasProgress && (
    <Block id="sheet-progress" title="Progresso">
      <ProgressPanel sheetId={sheet.id} progress={p} campaignId={campaignId} isMaster={isMaster} isOwner={isOwner} refreshKey={rev} />
    </Block>
  );

  const social = seesPrivate && !isNpc && sheet.social && (
    <Block id="sheet-social" title="Social" changed={parts.social}>
      <SocialPanel sheet={sheet} ctl={ed} campaignId={campaignId} isMaster={isMaster} isOwner={isOwner} refreshKey={rev} />
      {isMaster && !ed && <GmAdjustmentPanel sheet={sheet} campaignId={campaignId} only="SET_SOCIAL" onDone={onChange} />}
    </Block>
  );

  const rolls = seesPrivate && (
    <Block title="Rolagens">
      <RollsPanel sheetId={sheet.id} campaignId={campaignId} isMaster={isMaster} isNpc={isNpc} refreshKey={rev} />
    </Block>
  );

  const canEditDraft = isOwner && draft;
  const showVisibility = !isNpc && seesPrivate && sheet.campaignId && sheet.ownerUserId;
  const showReopen = !isNpc && isMaster && ['COMPLETED', 'PENDING_APPROVAL'].includes(sheet.buildStatus);
  const pendingApproval = !isNpc && isMaster && sheet.buildStatus === 'PENDING_APPROVAL';
  const npcSettings = isNpc && isOwner;
  async function toggleTracking(enabled) {
    try {
      onChange(await setNpcTracking(sheet.npcId, enabled));
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }
  // Configurações: aprovação, imagens, visibilidade, Cansaço/PS (NPC), edição e ferramentas do Mestre.
  const hasSettings = canEditDraft || seesPrivate || isMaster;
  const settings = hasSettings && (
    <div className="flex flex-col gap-4">
      {!isNpc && isMaster && sheet.buildStatus === 'PENDING_APPROVAL' && (
        <Block id="sheet-approval" title="Aprovação">
          <label className="label">
            Motivo (opcional)
            <input className="field mt-1 w-full" maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)} />
          </label>
          <div className="mt-3 flex gap-2">
            <button type="button" className="btn-primary" onClick={() => decide(true)}>Aprovar</button>
            <button type="button" className="btn-secondary" onClick={() => decide(false)}>Devolver</button>
          </div>
        </Block>
      )}
      {seesPrivate && (
        <Block title="Imagens do lutador">
          <SheetImagePicker sheet={sheet} onChange={onChange} />
        </Block>
      )}
      {npcSettings && (
        <Block title="NPC">
          <div className="flex flex-col gap-3">
            <label className="flex min-h-[44px] items-center gap-2 text-sm">
              <input type="checkbox" checked={!!sheet.npcTracking} onChange={(e) => toggleTracking(e.target.checked)} />
              Acompanhar Cansaço e PS deste NPC
            </label>
            <p className="hint">Desligado, a ficha não mostra desgaste nem pontos de superação.</p>
            {isCampaignMaster && campaignId && <NpcVisibilityButton campaignId={campaignId} npcId={sheet.npcId} />}
          </div>
        </Block>
      )}
      {canEditDraft && (
        <button type="button" className="btn-secondary self-start" onClick={() => setEditing(true)}>Editar ficha</button>
      )}
      {isMaster && (
        <Block title="Ajustes do Mestre">
          <GmAdjustmentPanel sheet={sheet} campaignId={campaignId} onDone={onChange} />
        </Block>
      )}
      {!isNpc && sheet.buildStatus === 'COMPLETED' && (isOwner || isMaster) && (
        <Block title="Histórico de pedidos de alteração" collapsible>
          <ChangeRequestsBlock sheet={sheet} refreshKey={pendingRev + rev} />
        </Block>
      )}
      {!isNpc && (isOwner || isMaster) && onDeleted && (
        <Block title="Excluir ficha">
          <DeleteSheetBlock sheet={sheet} onDeleted={onDeleted} />
        </Block>
      )}
      {showReopen && (
        <Block title="Reabrir construção">
          <form onSubmit={reopen} className="flex flex-col gap-2 sm:flex-row sm:items-end">
            <label className="flex-1 text-xs uppercase">
              Motivo (obrigatório)
              <input required maxLength={500} className="field mt-1 w-full" value={reopenReason} onChange={(e) => setReopenReason(e.target.value)} />
            </label>
            <button type="submit" className="btn-secondary" disabled={!reopenReason.trim()}>Reabrir construção</button>
          </form>
        </Block>
      )}
      {showVisibility && (
        <Block title="Visível para os outros jogadores" collapsible>
          <SheetVisibilityPanel campaignId={sheet.campaignId} ownerUserId={sheet.ownerUserId} isMaster={isMaster} />
        </Block>
      )}
      {seesPrivate && (
        <Block title="Atividade da ficha" collapsible>
          <ActivityLogPanel sheetId={sheet.id} refreshKey={rev} />
        </Block>
      )}
    </div>
  );

  const tabs = [
    { id: 'overview', label: 'Visão Geral', alert: parts.overview, node: <div className="flex flex-col gap-4">{overview}{traitsBlock}{specsBlock}{knowledgeBlock}</div> },
    seesPrivate && { id: 'martial', label: 'Artes Marciais', node: martial },
    npcView && ['ARTS', 'BASES', 'TECHNIQUES'].some((s) => sheet.visibleSections.includes(s))
      && { id: 'martial', label: 'Artes Marciais', node: <NpcMartialView campaignId={campaignId} npcId={sheet.npcId} /> },
    seesPrivate && !isNpc && { id: 'training', label: 'Treinos', node: training },
    show(sheet.inventory) && { id: 'inventory', label: 'Inventário', alert: parts.inventory, node: inventory },
    hasProgress && { id: 'progress', label: 'Progressão', node: progress },
    seesPrivate && !isNpc && sheet.social && { id: 'social', label: 'Social', alert: parts.social, node: social },
    seesPrivate && { id: 'rolls', label: 'Rolagens', node: rolls },
    hasSettings && { id: 'settings', label: 'Configurações', node: settings, alert: pendingApproval },
  ].filter(Boolean);
  if (extraTabs) tabs.splice(1, 0, ...extraTabs);
  const current = tabs.find((t) => t.id === tab) ?? tabs[0];

  const fileBtn = `${embedded ? 'btn-ghost text-sm' : 'btn-secondary'} no-print`;
  const fileActions = (
    <>
        {seesPrivate && (
          <button type="button" className={fileBtn} onClick={async () => {
            try { await exportSheet(sheet.id, sheet.name); } catch (err) { toast(parseApiError(err).message, 'error'); }
          }}>Exportar JSON</button>
        )}
        <button type="button" className={fileBtn} onClick={() => {
          // abre os traços antes para dar tempo de carregar efeitos/variações
          window.dispatchEvent(new Event('beforeprint'));
          setTimeout(() => window.print(), 600);
        }}>Imprimir / PDF</button>
    </>
  );

  return (
    <EditCtx.Provider value={ed}>
    <div className="page-gutter flex flex-col">
      {r && <BleedEdge wounds={r.openWounds} page />}
      <ConditionFx entries={[...(r?.openWounds > 0 ? [{ id: `w${r.openWounds}`, anchorId: null, key: 'FERIDA', name: `Feridas abertas ${r.openWounds}` }] : []), ...condFx]} />
      <div className={embedded && !d?.criticalState && !pendingReq ? 'hidden' : 'flex flex-wrap items-center gap-3'}>
        {onBack && <button type="button" className="btn-ghost" onClick={onBack}><Icon name="back" size={18} /> Fichas</button>}
        {embedded ? <span className="flex-1" /> : <SheetTitle name={sheet.name} onRename={isMaster && !isNpc ? (text) => gm({ action: 'SET_IDENTITY', field: 'NAME', text }, 'Nome alterado') : undefined} />}
        {!isNpc && <span className="tag-accent tag">{STATUS[sheet.buildStatus]}</span>}
        {d?.criticalState && <span className="tag">Estado crítico</span>}
        {!embedded && fileActions}
        {canEditMode && !pendingReq && (
          <EditBar sheet={sheet} ctl={editCtl} on={editMode} setOn={setEditMode} onSent={() => setPendingRev((n) => n + 1)} />
        )}
        {pendingReq && (
          <PendingBar sheet={sheet} request={pendingReq} isMaster={isMaster} onDone={async () => {
            setPendingRev((n) => n + 1);
            try { onChange(await getSheet(sheet.id)); } catch { /* o WS recarrega */ }
          }} />
        )}
      </div>
      {!isNpc && <p className="caption self-start">Jogador · {sheet.ownerName}</p>}
      {embedded && meters && <div className="panel my-2 grid gap-4 p-3 sm:grid-cols-3" aria-label="Recursos">{meters}</div>}
      {printing ? (
        <div className="flex flex-col gap-6">
          {tabs.map((t) => (
            <section key={t.id} className="flex flex-col gap-3">
              <h2 className="panel-title text-xl">{t.label}</h2>
              {t.node}
            </section>
          ))}
        </div>
      ) : (
        <>
          <SheetTabs tabs={tabs} active={current.id} onChange={selectTab} idBase={`sheet-${sheet.id}`} />
          <SheetTabPanel id={current.id} index={tabs.indexOf(current)} idBase={`sheet-${sheet.id}`}>
            {current.node}
          </SheetTabPanel>
        </>
      )}
      {embedded && <div className="no-print mt-3 flex flex-wrap justify-end gap-2">{fileActions}</div>}
    </div>
    </EditCtx.Provider>
  );
}
