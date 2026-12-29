import { useEffect, useState } from 'react';
import {
  getCampaignNpc,
  setNpcVisibility,
  setNpcBookable,
  listOwnedNpcs,
  associateNpc,
  removeNpcFromCampaign,
  fetchNpcImageUrl,
  listCampaignNpcs,
} from '../../api/npcs';
import { importNpc } from '../../api/characterSheets';
import { parseApiError } from '../../api/parseApiError';
import { EmptyState } from '../../components/layout/AppShell';
import { useToast } from '../../contexts/ToastContext';
import Icon from '../ui/Icon';
import { useConfirm } from '../ui/ConfirmDialog';
import { useAuth } from '../../contexts/AuthContext';
import AffinityBar from './AffinityBar';
import CreateNpcForm from './CreateNpcForm';
import EditNpcForm from './EditNpcForm';
import NpcSheetPanel from '../sheet/NpcSheetPanel';

/** Retrato (retângulo vertical) do NPC, com placeholder quando não há imagem. */
export function NpcPortrait({ campaignId, npcId, hasImage, name, className = '' }) {
  const [imageUrl, setImageUrl] = useState(null);

  useEffect(() => {
    if (!hasImage) {
      setImageUrl(null);
      return undefined;
    }
    let url;
    let active = true;
    fetchNpcImageUrl(campaignId, npcId)
      .then((u) => {
        url = u;
        if (active) setImageUrl(u);
        else URL.revokeObjectURL(u);
      })
      .catch(() => {});
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [campaignId, npcId, hasImage]);

  if (imageUrl) {
    return (
      <img
        src={imageUrl}
        alt={name}
        className={`h-full w-full object-cover object-top ${className}`}
      />
    );
  }
  return (
    <div
      className={`flex h-full w-full items-center justify-center bg-[var(--panel-bg)] ${className}`}
    >
      <span className="select-none font-black text-[var(--text)] opacity-70">
        {name?.charAt(0)?.toUpperCase() ?? '?'}
      </span>
    </div>
  );
}

/** Sem acento e sem caixa, para a busca. */
const plain = (t) => (t ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
const DESKTOP = '(min-width: 1024px)';

/** Linha da lista: miniatura, nome e se está oculto (Mestre). */
function NpcRow({ npc, campaignId, isMaster, active, pinned, onSelect }) {
  const hidden = isMaster && !npc.visible;
  return (
    <button type="button" className={`npc-row ${hidden ? 'is-locked' : ''}`} aria-current={active ? 'true' : undefined} onClick={() => onSelect(npc.id)}>
      <span className="npc-row-img">
        <NpcPortrait campaignId={campaignId} npcId={npc.id} hasImage={npc.hasImage} name={npc.name} className="text-xl" />
      </span>
      <span className="min-w-0 flex-1">
        <span className="panel-title block truncate text-base">{npc.name}</span>
        <span className="npc-row-meta">
          {hidden && <><Icon name="lock" size={11} /> Oculto</>}
          {!hidden && (npc.combatReady ? 'Pronto p/ combate' : 'Ficha simples')}
        </span>
      </span>
      {pinned && <Icon name="pin" size={16} />}
    </button>
  );
}

/** Aba "Relação": quem é o NPC, o que ele oferece e a afinidade com cada jogador. */
function NpcRelation({ npc, campaignId, isMaster, userId }) {
  return (
    <div className="flex flex-col gap-5 sm:flex-row">
      <div className="panel w-40 shrink-0 self-start overflow-hidden sm:w-52">
        <div className="aspect-[3/4]">
          <NpcPortrait campaignId={campaignId} npcId={npc.id} hasImage={npc.hasImage} name={npc.name} className="text-6xl" />
        </div>
      </div>
      <div className="flex min-w-0 flex-1 flex-col gap-4">
        {npc.description && <p className="whitespace-pre-line text-sm">{npc.description}</p>}
        <AffinityBar campaignId={campaignId} npcId={npc.id} isMaster={isMaster} userId={userId} />
        {/* com ficha pronta, as interações ficam na Visão Geral da ficha */}
        {!npc.combatReady && npc.interactions?.length > 0 && (
          <section className="panel p-4">
            <h3 className="panel-title mb-3">Interações</h3>
            <ul className="flex flex-col gap-2">
              {npc.interactions.map((it, i) => (
                <li key={i} className="card-round text-sm">
                  <div className="flex flex-wrap items-center gap-2">
                    <strong className="panel-title">{it.name}</strong>
                    {it.type && <span className="tag">{it.type}</span>}
                    <span className="tag-accent tag">{it.idlePointCost} pts de ócio</span>
                  </div>
                  {it.description && <p className="mt-1 opacity-80">{it.description}</p>}
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>
    </div>
  );
}

export default function NpcSection({ campaignId, isMaster, npcs, setNpcs, focusNpcId, pins = [], onTogglePin }) {
  const toast = useToast();
  const { user } = useAuth();
  const [creating, setCreating] = useState(false);
  const [selectedId, setSelectedId] = useState(focusNpcId ?? null); // vindo de um card fixado
  const [editing, setEditing] = useState(false);
  const [details, setDetails] = useState({});
  const [error, setError] = useState('');
  const [confirmRemove, setConfirmRemove] = useState(false);
  const [removing, setRemoving] = useState(false);

  // Acervo — associar NPC existente
  const [associating, setAssociating] = useState(false);
  const [acervo, setAcervo] = useState([]);
  const [acervoLoading, setAcervoLoading] = useState(false);
  const [acervoError, setAcervoError] = useState('');
  const [associatingId, setAssociatingId] = useState(null);
  const [warnings, setWarnings] = useState([]);

  const [query, setQuery] = useState('');
  const [loadError, setLoadError] = useState(null); // { id, message }
  const [retry, setRetry] = useState(0);
  const [ask, confirmNode] = useConfirm();

  const selected = npcs.find((n) => n.id === selectedId) ?? null;
  const selectedDetail = selected ? details[selected.id] : null;

  // no desktop sempre há um NPC aberto; no celular a tela começa na lista
  const firstId = npcs[0]?.id;
  useEffect(() => {
    if (!selected && firstId && !creating && window.matchMedia(DESKTOP).matches) setSelectedId(firstId);
  }, [selected, firstId, creating]);

  const openId = selected?.id;
  const cached = !!selectedDetail;
  useEffect(() => {
    if (!openId || cached) return undefined;
    let active = true;
    setLoadError(null);
    getCampaignNpc(campaignId, openId)
      .then((detail) => active && setDetails((prev) => ({ ...prev, [openId]: detail })))
      .catch((err) => active && setLoadError({ id: openId, message: parseApiError(err).message }));
    return () => { active = false; };
  }, [campaignId, openId, cached, retry]);

  /** Sair de um formulário aberto descarta o que foi digitado: pergunta antes. */
  async function leaveForm() {
    if (!editing && !creating) return true;
    const ok = await ask({ title: 'Descartar alterações?', message: 'O que foi preenchido no formulário será perdido.', confirmLabel: 'Descartar', danger: true });
    if (ok) { setEditing(false); setCreating(false); }
    return ok;
  }

  async function select(id) {
    if (id === selectedId && !creating && !associating) return;
    if (!(await leaveForm())) return;
    setSelectedId(id);
    setAssociating(false);
    setError('');
    setConfirmRemove(false);
  }

  function handleUpdated(updated) {
    setDetails((prev) => ({ ...prev, [updated.id]: updated }));
    setNpcs((prev) =>
      prev.map((n) =>
        n.id === updated.id
          ? { ...n, name: updated.name, interactions: updated.interactions, hasImage: updated.hasImage, sheetId: updated.sheetId, combatReady: updated.combatReady }
          : n
      )
    );
    setEditing(false);
    toast(`NPC "${updated.name}" atualizado.`);
  }

  function handleSheetChanged(npcId, sheet) {
    const sheetId = sheet?.id ?? null;
    const combatReady = !!sheet?.combatReady;
    setDetails((prev) => ({ ...prev, [npcId]: { ...prev[npcId], sheetId, combatReady } }));
    setNpcs((prev) => prev.map((n) => (n.id === npcId ? { ...n, sheetId, combatReady } : n)));
  }

  async function toggleVisibility(npc) {
    setError('');
    try {
      const res = await setNpcVisibility(campaignId, npc.id, !npc.visible);
      setNpcs((prev) => prev.map((n) => (n.id === npc.id ? { ...n, visible: res.visible } : n)));
      toast(res.visible ? 'NPC visível aos jogadores.' : 'NPC ocultado dos jogadores.');
    } catch (err) {
      setError(parseApiError(err).message);
    }
  }

  async function toggleBookable(npc) {
    setError('');
    const bookable = npc.bookable === false;
    try {
      await setNpcBookable(campaignId, npc.id, bookable);
      setNpcs((prev) => prev.map((n) => (n.id === npc.id ? { ...n, bookable } : n)));
      toast(bookable ? 'NPC disponível na Agenda.' : 'NPC só de ficha/combate (fora da Agenda).');
    } catch (err) {
      setError(parseApiError(err).message);
    }
  }

  async function handleRemove(npc) {
    setError('');
    setRemoving(true);
    try {
      await removeNpcFromCampaign(campaignId, npc.id);
      setNpcs((prev) => prev.filter((n) => n.id !== npc.id));
      setDetails((prev) => {
        const next = { ...prev };
        delete next[npc.id];
        return next;
      });
      setSelectedId((id) => (id === npc.id ? null : id));
      setConfirmRemove(false);
      toast(`NPC "${npc.name}" removido da campanha.`);
    } catch (err) {
      setError(parseApiError(err).message);
    } finally {
      setRemoving(false);
    }
  }

  async function handleOpenAssociate() {
    if (!(await leaveForm())) return;
    setAssociating(true);
    setAcervoError('');
    setAcervoLoading(true);
    try {
      const data = await listOwnedNpcs();
      setAcervo(data);
    } catch (err) {
      setAcervoError(parseApiError(err).message);
    } finally {
      setAcervoLoading(false);
    }
  }

  async function handleAssociate(npc) {
    setAssociatingId(npc.id);
    setAcervoError('');
    try {
      await associateNpc(campaignId, npc.id);
      setNpcs((prev) => [
        ...prev,
        {
          id: npc.id,
          name: npc.name,
          visible: true,
          hasImage: npc.hasImage,
          interactions: npc.interactions,
        },
      ]);
      toast(`"${npc.name}" associado à campanha.`);
    } catch (err) {
      setAcervoError(parseApiError(err).message);
    } finally {
      setAssociatingId(null);
    }
  }

  async function onImportNpc(e) {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    try {
      const res = await importNpc(campaignId, file);
      setWarnings(res.warnings ?? []);
      toast('NPC importado (oculto dos jogadores).');
      setNpcs(await listCampaignNpcs(campaignId));
    } catch (err) {
      toast(parseApiError(err).message, 'error');
    }
  }

  function handleCreated(summary) {
    setNpcs((prev) => [...prev, summary]);
    setCreating(false);
    setSelectedId(summary.id);
    toast(`NPC "${summary.name}" criado.`);
  }

  const shown = npcs.filter((n) => plain(n.name).includes(plain(query.trim())));
  const busy = creating || associating;
  const npc = selectedDetail;
  const isPinned = (id) => pins.some((p) => p.id === id);

  return (
    <div className="grid grid-cols-[minmax(0,1fr)] gap-5 lg:grid-cols-[280px_minmax(0,1fr)]">
      {confirmNode}
      {/* ---------- lista ---------- */}
      <aside className={`no-print !flex min-w-0 flex-col gap-3 lg:sticky lg:top-4 lg:max-h-[calc(100vh-2rem)] lg:self-start ${selected || busy ? 'max-lg:!hidden' : ''}`}>
        <div className="flex items-center gap-2">
          <h2 className="panel-title flex-1 text-2xl">NPCs <span className="text-base opacity-60">{npcs.length}</span></h2>
          {isMaster && (
            <button type="button" className="btn-primary text-sm" aria-label="Adicionar NPC"
              onClick={async () => { if (creating || !(await leaveForm())) return; setAssociating(false); setCreating(true); }}>
              <Icon name="plus" size={16} /> Novo
            </button>
          )}
        </div>
        {isMaster && (
          <div className="flex gap-2">
            <button type="button" onClick={handleOpenAssociate} className="btn-secondary flex-1 text-xs">Do acervo</button>
            <label className="btn-secondary flex-1 cursor-pointer text-center text-xs">
              Importar
              <input type="file" accept=".json,application/json" className="sr-only" onChange={onImportNpc} />
            </label>
          </div>
        )}
        {npcs.length > 0 && (
          <input type="search" className="field !mt-0" placeholder="Buscar NPC pelo nome" aria-label="Buscar NPC"
            value={query} onChange={(e) => setQuery(e.target.value)} />
        )}
        <ul className="npc-list">
          {shown.map((n) => (
            <li key={n.id}>
              <NpcRow npc={n} campaignId={campaignId} isMaster={isMaster} active={!busy && n.id === selected?.id} pinned={isMaster && isPinned(n.id)} onSelect={select} />
            </li>
          ))}
        </ul>
        {npcs.length > 0 && shown.length === 0 && <p className="hint">Nenhum NPC com esse nome.</p>}
      </aside>

      {/* ---------- detalhe ---------- */}
      <div className={`npc-detail flex min-w-0 flex-col gap-4 ${selected || busy || npcs.length === 0 ? '' : 'max-lg:hidden'}`}>
        {(selected || busy) && (
          <button type="button" className="btn-ghost no-print self-start lg:hidden"
            onClick={async () => { if (!(await leaveForm())) return; setSelectedId(null); setAssociating(false); }}>
            <Icon name="back" size={18} /> NPCs
          </button>
        )}
        {warnings.length > 0 && (
          <div className="panel p-4" role="status">
            <h2 className="panel-title mb-2">Avisos da importação</h2>
            <ul className="list-disc pl-5 text-sm">{warnings.map((w, i) => <li key={i}>{w}</li>)}</ul>
            <button type="button" className="btn-ghost mt-2" onClick={() => setWarnings([])}>Dispensar</button>
          </div>
        )}
        {error && <p className="text-sm text-[var(--accent)]" role="alert">{error}</p>}

        {creating ? (
          <CreateNpcForm campaignId={campaignId} onCreated={handleCreated} onCancel={() => setCreating(false)} />
        ) : associating ? (
        <div className="panel p-4">
          <div className="flex items-center justify-between">
            <h4 className="panel-title text-xl">Associar NPC do acervo</h4>
            <button
              type="button"
              onClick={() => setAssociating(false)}
              className="btn-ghost text-sm"
            >
              Fechar
            </button>
          </div>
          {acervoLoading && <p className="mt-3 text-sm text-[var(--text)] opacity-70">Carregando acervo...</p>}
          {acervoError && <p className="mt-2 text-sm text-[var(--accent)]">{acervoError}</p>}
          {!acervoLoading && !acervoError && (() => {
            const available = acervo.filter((n) => !npcs.some((existing) => existing.id === n.id));
            if (available.length === 0) {
              return (
                <p className="mt-3 text-sm text-[var(--text)] opacity-70">
                  {acervo.length === 0
                    ? 'Você ainda não tem NPCs no acervo.'
                    : 'Todos os NPCs do acervo já estão nesta campanha.'}
                </p>
              );
            }
            return (
              <ul className="mt-3 space-y-2">
                {available.map((npc) => (
                  <li
                    key={npc.id}
                    className="flex items-center justify-between gap-3 panel px-3 py-2"
                  >
                    <div className="min-w-0">
                      <span className="text-sm font-medium text-[var(--text)]">{npc.name}</span>
                      <span className="ml-2 text-xs text-[var(--text)] opacity-70">
                        {(npc.interactions ?? []).map((i) => i.name).join(', ')}
                      </span>
                    </div>
                    <button
                      type="button"
                      disabled={associatingId === npc.id}
                      onClick={() => handleAssociate(npc)}
                      className="shrink-0 btn-primary text-xs disabled:opacity-50"
                    >
                      {associatingId === npc.id ? 'Associando...' : 'Associar'}
                    </button>
                  </li>
                ))}
              </ul>
            );
          })()}
        </div>
              ) : !selected ? (
          <EmptyState
            icon="users"
            title={npcs.length === 0 ? 'Nenhum NPC nesta campanha' : 'Escolha um NPC'}
            description={npcs.length > 0 ? 'A ficha abre aqui ao lado.'
              : isMaster ? 'Crie um novo NPC ou associe um do seu acervo para começar.' : 'O Mestre ainda não adicionou NPCs visíveis nesta campanha.'}
          />
        ) : (
          <>
            {/* nome e ações sempre à mão, mesmo rolando a ficha */}
            <div className="npc-head">
              <h2 className="panel-title min-w-[min(14rem,100%)] flex-1 truncate text-3xl">{selected.name}</h2>
              {isMaster && !editing && (
                <div className="no-print flex flex-wrap items-center gap-2">
                  <button type="button" className="btn-primary text-sm" disabled={!npc} onClick={() => setEditing(true)}>
                    <Icon name="pencil" size={16} /> Editar
                  </button>
                  <button type="button" className="btn-secondary text-sm" aria-pressed={isPinned(selected.id)} onClick={() => onTogglePin(selected.id)}
                    title="Card na lateral direita nas outras abas, com atributos e recursos">
                    <Icon name="pin" size={16} /> {isPinned(selected.id) ? 'Fixado' : 'Fixar'}
                  </button>
                  <button type="button" className="btn-secondary text-sm" aria-pressed={selected.visible} onClick={() => toggleVisibility(selected)}
                    title="Clique para alternar o que os jogadores veem">
                    {!selected.visible && <Icon name="lock" size={16} />} {selected.visible ? 'Visível' : 'Oculto'}
                  </button>
                  <button type="button" className="btn-secondary text-sm" aria-pressed={selected.bookable !== false} onClick={() => toggleBookable(selected)}
                    title="Na Agenda: os jogadores podem agendar interações">
                    <Icon name={selected.bookable !== false ? 'calendar' : 'swords'} size={16} /> {selected.bookable !== false ? 'Na Agenda' : 'Só combate'}
                  </button>
                  {confirmRemove ? (
                    <>
                      <span className="text-xs text-[var(--accent)]">Remover da campanha?</span>
                      <button type="button" className="btn-primary text-sm" disabled={removing} onClick={() => handleRemove(selected)}>
                        {removing ? 'Removendo...' : 'Remover'}
                      </button>
                      <button type="button" className="btn-ghost text-sm" onClick={() => setConfirmRemove(false)}>Cancelar</button>
                    </>
                  ) : (
                    <button type="button" className="btn-ghost text-sm" aria-label="Remover da campanha" title="Remover da campanha"
                      onClick={() => setConfirmRemove(true)}>
                      <Icon name="trash" size={18} />
                    </button>
                  )}
                </div>
              )}
            </div>
            {loadError?.id === selected.id ? (
              <div className="well flex flex-wrap items-center gap-3 p-3" role="alert">
                <span className="text-sm">{loadError.message}</span>
                <button type="button" className="btn-secondary text-sm" onClick={() => setRetry((r) => r + 1)}>Tentar de novo</button>
              </div>
            ) : !npc ? (
              <div className="skeleton h-40 w-full" />
            ) : editing ? (
              <EditNpcForm key={npc.id} npc={npc} campaignId={campaignId} onUpdated={handleUpdated} onCancel={() => setEditing(false)} />
            ) : (
              <NpcSheetPanel
                key={npc.id}
                campaignId={campaignId}
                npc={npc}
                isMaster={isMaster}
                onChanged={(sheet) => handleSheetChanged(npc.id, sheet)}
                extraTabs={[{ id: 'relation', label: 'Relação', node: <NpcRelation npc={npc} campaignId={campaignId} isMaster={isMaster} userId={user?.userId} /> }]}
              />
            )}
          </>
        )}
      </div>
    </div>
  );
}
