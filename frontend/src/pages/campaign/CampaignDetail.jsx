import { useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { setCatalogCampaign } from '../../components/ui/useCatalog';
import { getCampaign } from '../../api/campaigns';
import { listCampaignNpcs } from '../../api/npcs';
import { parseApiError } from '../../api/parseApiError';
import AppShell, { Surface } from '../../components/layout/AppShell';
import CampaignSettings from '../../components/campaign/CampaignSettings';
import NpcSection from '../../components/npc/NpcSection';
import TimeSkipPanel from '../../components/timeskip/TimeSkipPanel';
import LogPanel from '../../components/log/LogPanel';
import CatalogManager from '../../components/catalog/CatalogManager';
import RollFeed from '../../components/rolls/RollFeed';
import CombatPanel from '../../components/combat/CombatPanel';
import SheetsSection from '../../components/sheet/SheetsSection';
import ApprovalsPanel from '../../components/approvals/ApprovalsPanel';
import { useApprovals } from '../../components/approvals/useApprovals';
import { useCampaignTopic } from '../../hooks/useWebSocket';
import NpcPins from '../../components/npc/NpcPins';
import { MAX_PINS, useNpcPins } from '../../components/npc/useNpcPins';
import { useAuth } from '../../contexts/AuthContext';
import { useToast } from '../../contexts/ToastContext';

export default function CampaignDetail() {
  const { id } = useParams();
  setCatalogCampaign(id); // itens do Mestre entram nos catálogos desta campanha
  const [campaign, setCampaign] = useState(null);
  const [npcs, setNpcs] = useState([]);
  // NPC associado, removido, editado ou com visibilidade trocada em outro cliente
  const onCampaign = useCallback((msg) => {
    if (msg?.type === 'NPCS') listCampaignNpcs(id).then(setNpcs).catch(() => {});
  }, [id]);
  useCampaignTopic(id, 'campaign', onCampaign);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [activeTab, setActiveTab] = useState('NPCs');
  const [fightSheetIds, setFightSheetIds] = useState(undefined);
  const [sheetBack, setSheetBack] = useState(null); // preenchido quando uma ficha está aberta
  const [focus, setFocus] = useState(null); // destino vindo da aba Aprovações

  useEffect(() => {
    let active = true;
    (async () => {
      setLoading(true);
      setError('');
      try {
        const [campaignData, npcData] = await Promise.all([
          getCampaign(id),
          listCampaignNpcs(id),
        ]);
        if (!active) return;
        if (!campaignData) {
          setError('Campanha não encontrada.');
        } else {
          setCampaign(campaignData);
          setNpcs(npcData);
        }
      } catch (err) {
        if (active) setError(parseApiError(err).message);
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [id]);

  const isMaster = campaign?.currentUserRole === 'MASTER';

  const { user } = useAuth();
  const toast = useToast();
  const { pinned, toggle } = useNpcPins(user?.userId, id, npcs);
  const togglePin = (npcId) => { if (!toggle(npcId)) toast(`Máximo de ${MAX_PINS} NPCs fixados.`, 'error'); };
  const openNpc = (npcId) => { setFocus({ npcId }); setActiveTab('NPCs'); };

  const goTab = (t) => { setFocus(null); setActiveTab(t); };
  const approvals = useApprovals(id, isMaster);
  // Aprovações: leva ao item (ficha/seção, log, TimeSkip) conforme o tipo da pendência
  function openApproval(item) {
    const section = { SHEET: 'approval', SHEET_CHANGES: 'changes', ART_REQUEST: 'martial', TECHNIQUE_REQUEST: 'martial', NOTEBOOK_DRAFT: 'notebook', OVERCOME: 'progress' }[item.kind];
    if (item.sheetId) { setFocus({ sheetId: item.sheetId, section }); setActiveTab('Fichas'); }
    else if (item.kind === 'LOG') { setFocus({ logId: item.logId }); setActiveTab('Logs'); }
    else if (item.kind === 'TIMESKIP_SUBMISSION') { setFocus({ timeSkipId: item.timeSkipId }); setActiveTab('Agenda'); }
    else if (item.kind === 'CREATED_ART') { setFocus(null); setActiveTab('Catálogo'); }
  }

  const sidebarItems = [
    { key: 'back', label: 'Campanhas', icon: 'back', to: '/dashboard' },
    { divider: true },
    { key: 'NPCs', label: 'NPCs', icon: 'users', active: activeTab === 'NPCs', onClick: () => goTab('NPCs') },
    { key: 'Fichas', label: 'Fichas', icon: 'sheet', active: activeTab === 'Fichas', onClick: () => { setFightSheetIds(undefined); goTab('Fichas'); } },
    { key: 'Agenda', label: 'Agenda', icon: 'calendar', active: activeTab === 'Agenda', onClick: () => goTab('Agenda') },
    { key: 'Combate', label: 'Combate', icon: 'swords', active: activeTab === 'Combate', onClick: () => goTab('Combate') },
    { key: 'Rolagens', label: 'Rolagens', icon: 'scroll', active: activeTab === 'Rolagens', onClick: () => goTab('Rolagens') },
    { key: 'Logs', label: 'Logs', icon: 'scroll', active: activeTab === 'Logs', onClick: () => goTab('Logs') },
    { key: 'Catálogo', label: 'Catálogo', icon: 'book', active: activeTab === 'Catálogo', onClick: () => goTab('Catálogo') },
    ...(isMaster
      ? [{ key: 'Aprovações', label: approvals.items.length ? `Aprovações (${approvals.items.length})` : 'Aprovações', icon: 'check', active: activeTab === 'Aprovações', onClick: () => goTab('Aprovações') }]
      : []),
    ...(isMaster
      ? [{ key: 'Configurações', label: 'Configurações', icon: 'settings', active: activeTab === 'Configurações', onClick: () => goTab('Configurações') }]
      : []),
  ];

  const TAB_META = {
    NPCs: { label: 'NPCs', hint: 'Fichas e acervo desta campanha.' },
    Fichas: { label: 'Fichas', hint: 'Fichas dos personagens dos jogadores.' },
    Agenda: { label: 'Agenda', hint: 'TimeSkips, tempo de jogo e grade de slots.' },
    Combate: { label: 'Combate', hint: 'Iniciativa, turnos, ações e condições.' },
    Rolagens: { label: 'Rolagens', hint: 'Rolagens da mesa em tempo real.' },
    Logs: { label: 'Logs', hint: 'Registro narrativo da campanha.' },
    Catálogo: { label: 'Catálogo', hint: 'Traços, clãs, artes e itens do sistema e da campanha.' },
    Aprovações: { label: 'Aprovações', hint: 'Tudo que aguarda a decisão do Mestre. Clique para ir ao item.' },
    Configurações: { label: 'Configurações', hint: 'Membros e ajustes da mesa.' },
  };
  const meta = TAB_META[activeTab] ?? TAB_META.NPCs;

  return (
    <AppShell items={sidebarItems} maxWidth={activeTab === 'NPCs' || (activeTab === 'Fichas' && sheetBack) ? 'max-w-[1800px]' : undefined}
      backAction={activeTab === 'Fichas' && sheetBack ? { label: 'Fichas', onClick: sheetBack } : undefined}>
      {loading && (
        <div className="space-y-6">
          <div className="flex items-start gap-3">
            <span className="mt-1 h-9 w-2 shrink-0 bg-[var(--line)]" />
            <div className="flex-1">
              <div className="skeleton h-7 w-64" />
              <div className="skeleton mt-2 h-4 w-40" />
            </div>
          </div>
          <Surface className="space-y-4 p-5 sm:p-6">
            <div className="skeleton h-5 w-24" />
            <div className="skeleton h-4 w-full" />
            <div className="skeleton h-4 w-5/6" />
            <div className="skeleton h-4 w-2/3" />
          </Surface>
        </div>
      )}
      {!loading && error && <p className="caption" role="alert">{error}</p>}

      {!loading && !error && campaign && (
        <div className="space-y-6">
          {/* Cabeçalho da campanha */}
          <div className="flex items-start justify-between gap-4">
            <div className="flex items-start gap-3">
              <span className="mt-1 h-9 w-2 shrink-0 bg-[var(--accent)]" />
              <div className="min-w-0">
                <h1 className="panel-title truncate text-3xl sm:text-4xl">
                  {campaign.name}
                </h1>
                {campaign.description && (
                  <p className="mt-1 text-sm opacity-80">{campaign.description}</p>
                )}
              </div>
            </div>
            <span className={`tag mt-1 shrink-0 ${isMaster ? 'tag-accent' : ''}`}>
              {isMaster ? 'Mestre' : 'Jogador'}
            </span>
          </div>

          {/* Seção ativa, dentro de uma superfície */}
          <Surface className="p-5 sm:p-6">
            {activeTab !== 'NPCs' && !(activeTab === 'Fichas' && sheetBack) && (
              <div className="mb-5 border-b-[3px] border-[var(--line)] pb-4">
                <h2 className="panel-title text-2xl">{meta.label}</h2>
                <p className="mt-0.5 text-sm opacity-80">{meta.hint}</p>
              </div>
            )}

            {activeTab === 'NPCs' && (
              <NpcSection campaignId={id} isMaster={isMaster} npcs={npcs} setNpcs={setNpcs} focusNpcId={focus?.npcId}
                pins={pinned} onTogglePin={togglePin} />
            )}
            {activeTab === 'Fichas' && <SheetsSection campaignId={id} isMaster={isMaster} fightSheetIds={fightSheetIds} focusSheetId={focus?.sheetId} focusSection={focus?.section} npcs={npcs} setNpcs={setNpcs} onSheetOpen={setSheetBack} />}
            {activeTab === 'Agenda' && (
              <TimeSkipPanel campaignId={id} isMaster={isMaster} npcs={npcs} focusTimeSkipId={focus?.timeSkipId} />
            )}
            {activeTab === 'Combate' && <CombatPanel campaignId={id} isMaster={isMaster} npcs={npcs}
              onCloseFight={(ids) => { setFightSheetIds(ids); setActiveTab('Fichas'); }} />}
            {activeTab === 'Rolagens' && <RollFeed campaignId={id} isMaster={isMaster} />}
            {activeTab === 'Logs' && (
              <LogPanel campaignId={id} isMaster={isMaster} npcs={npcs} focusLogId={focus?.logId} />
            )}
            {activeTab === 'Aprovações' && isMaster && (
              <ApprovalsPanel campaignId={id} items={approvals.items} loading={approvals.loading} onReload={approvals.reload} onOpen={openApproval} />
            )}
            {activeTab === 'Catálogo' && <CatalogManager campaignId={id} isMaster={isMaster} />}
            {activeTab === 'Configurações' && isMaster && (
              <CampaignSettings campaignId={id} isMaster={isMaster} />
            )}
          </Surface>
          {/* na aba NPCs a ficha já está na tela */}
          {isMaster && (
            <NpcPins campaignId={id} npcs={pinned} active={activeTab !== 'NPCs'} raised={activeTab === 'Combate'}
              onOpen={openNpc} onUnpin={togglePin} />
          )}
        </div>
      )}
    </AppShell>
  );
}
