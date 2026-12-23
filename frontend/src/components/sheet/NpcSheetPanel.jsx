import { useCallback, useEffect, useState } from 'react';
import { exportSheet, importIntoNpc, getNpcSheet, getCampaignNpcSheet, gmAdjust } from '../../api/characterSheets';
import { listTraits } from '../../api/catalog';
import { KnowledgeList, RarityGroups, SpecItem, SpecKnowledgeAdder, useRefCatalogs } from './SpecsKnowledgeBlocks';
import NpcVisibilityButton from './NpcVisibilityButton';
import { parseApiError } from '../../api/parseApiError';
import { useAuth } from '../../contexts/AuthContext';
import { useToast } from '../../contexts/ToastContext';
import { useCampaignTopic } from '../../hooks/useWebSocket';
import CharacterSheetForm from './CharacterSheetForm';
import CharacterSheetView from './CharacterSheetView';
import MartialPanel from './MartialPanel';

// Ficha leve: os atributos crus (se houver) pré-preenchem o formulário de ficha completa.
const PREFILL = (a) => (a ? {
  str: a.STR || 10, dex: a.DEX || 10, con: a.CON || 10, intl: a.INT || 10, men: a.MEN || 10, tal: a.TAL || 10,
  cha: a.CHA || '',
} : { cha: '' });

// Ficha leve: o dono monta Traços, Specs e Conhecimentos do catálogo sem precisar completar atributos e recursos.
function LightCatalogBlocks({ sheet, campaignId, isOwner, onChange }) {
  const toast = useToast();
  const ref = useRefCatalogs(campaignId);
  const [traits, setTraits] = useState([]);
  useEffect(() => {
    if (!isOwner) return undefined;
    let active = true;
    listTraits(campaignId).then((d) => active && setTraits(d)).catch(() => {});
    return () => { active = false; };
  }, [campaignId, isOwner]);
  async function gm(body, msg) {
    try { onChange?.(await gmAdjust(sheet.id, { reason: 'Ajuste do dono', ...body })); toast(msg, 'success'); }
    catch (err) { toast(parseApiError(err).message, 'error'); }
  }
  const traitList = (sheet.traits ?? []).filter((t) => t.kind !== 'SPEC');
  const specList = (sheet.traits ?? []).filter((t) => t.kind === 'SPEC');
  const knowList = sheet.knowledge ?? [];
  const haveIds = new Set(traitList.map((t) => t.traitId));
  return (
    <>
      <div className="panel p-4">
        <h3 className="panel-title mb-3">Traços</h3>
        {traitList.length === 0 ? <p className="text-sm">Nenhum traço.</p> : (
          <RarityGroups items={traitList} render={(t) => (
            <li key={t.id} className="bubble flex items-start justify-between gap-2 p-2 text-sm">
              <span><strong className="panel-title">{t.name}</strong>{t.description && <p className="mt-1 opacity-80">{t.description}</p>}</span>
              {isOwner && <button type="button" className="btn-ghost" onClick={() => gm({ action: 'REMOVE_TRAIT', targetId: t.id }, 'Traço removido')}>Remover</button>}
            </li>
          )} />
        )}
      </div>
      {specList.length > 0 && (
        <div className="panel p-4">
          <h3 className="panel-title mb-3">Specs</h3>
          <RarityGroups items={specList} render={(t) => <SpecItem key={t.id} t={t} specs={ref.specs} canRemove={isOwner}
            onRemove={(x) => gm({ action: 'REMOVE_TRAIT', targetId: x.id }, 'Spec removida')} />} />
        </div>
      )}
      {knowList.length > 0 && (
        <div className="panel p-4">
          <h3 className="panel-title mb-3">Conhecimentos</h3>
          <div className="flex flex-col gap-3">
            <KnowledgeList items={knowList} canEdit={isOwner}
              onSet={(key, level) => gm({ action: 'SET_KNOWLEDGE', field: key, value: level }, 'Nível atualizado')}
              onRemove={(k) => gm({ action: 'REMOVE_KNOWLEDGE', field: k.key }, 'Conhecimento removido')} />
          </div>
        </div>
      )}
      {isOwner && (
        <div className="panel p-4">
          <h3 className="panel-title mb-3">Adicionar à ficha</h3>
          <SpecKnowledgeAdder sheetId={sheet.id} specs={ref.specs} knowledge={ref.knowledge} onChange={onChange} traits={traits}
              have={{ traitIds: haveIds, specs: new Set(specList.map((t) => t.name)), knowledge: new Set(knowList.map((k) => k.key)) }} />
        </div>
      )}
    </>
  );
}

export default function NpcSheetPanel({ campaignId, npc, isMaster, onChanged }) {
  const { user } = useAuth();
  const toast = useToast();
  const isOwner = npc.ownerId === user?.userId;
  const [sheet, setSheet] = useState(null);
  const [loading, setLoading] = useState(true);
  const [creating, setCreating] = useState(false);
  const [tick, setTick] = useState(0);

  useEffect(() => {
    let active = true;
    (isOwner ? getNpcSheet(npc.id) : getCampaignNpcSheet(campaignId, npc.id))
      .then((s) => active && setSheet(s))
      .catch((err) => {
        if (!active) return;
        setSheet(null);
        if (err?.response?.status !== 404) toast(parseApiError(err).message, 'error');
      })
      .finally(() => active && setLoading(false));
    return () => { active = false; };
  }, [campaignId, npc.id, isOwner, tick, toast]);

  const sheetId = sheet?.id;
  const onSheetEvent = useCallback((msg) => {
    if (sheetId && msg?.sheetId === sheetId) setTick((t) => t + 1);
  }, [sheetId]);
  useCampaignTopic(campaignId, 'sheets', onSheetEvent);

  function changed(s) {
    setSheet(s);
    onChanged?.(s);
  }

  if (loading) return <div className="skeleton h-24 w-full" />;

  if (creating) {
    return (
      <div className="panel p-4">
        <h3 className="panel-title mb-3">Criar ficha</h3>
        <CharacterSheetForm
          npcId={npc.id}
          initialValues={{ name: npc.name, ...PREFILL(sheet?.attributes) }}
          onSaved={(s) => { setCreating(false); changed(s); }}
          onCancel={() => setCreating(false)}
        />
      </div>
    );
  }

  if (sheet && !sheet.combatReady) {
    return (
      <div className="flex flex-col gap-4">
        <div className="panel p-4">
          <p className="caption">Ficha sem atributos e recursos</p>
          <p className="mt-2 text-sm">Este NPC ainda não pode entrar em combate nem rolar. Complete atributos e recursos para liberar.</p>
          {isOwner && (
            <div className="mt-3 flex flex-wrap gap-2">
              <button type="button" className="btn-primary" onClick={() => setCreating(true)}>Completar ficha</button>
              <button type="button" className="btn-secondary" onClick={async () => {
                try { await exportSheet(sheet.id, sheet.name); } catch (err) { toast(parseApiError(err).message, 'error'); }
              }}>Exportar JSON</button>
              <label className="btn-secondary cursor-pointer">
                Importar ficha
                <input type="file" accept=".json,application/json" className="hidden" onChange={async (e) => {
                  const file = e.target.files?.[0];
                  e.target.value = '';
                  if (!file || !window.confirm('Isso substitui o conteúdo atual da ficha pelo do arquivo. Continuar?')) return;
                  try {
                    const res = await importIntoNpc(npc.id, file);
                    toast(res.warnings?.length ? `Ficha importada com avisos: ${res.warnings.join('; ')}` : 'Ficha importada', 'success');
                    setTick((t) => t + 1);
                  } catch (err) { toast(parseApiError(err).message, 'error'); }
                }} />
              </label>
            </div>
          )}
        </div>
        <LightCatalogBlocks sheet={sheet} campaignId={campaignId} isOwner={isOwner} onChange={changed} />
        <MartialPanel sheetId={sheet.id} campaignId={campaignId} isMaster={isMaster} isOwner={isOwner} refreshKey={tick} />
        {isOwner && isMaster && <NpcVisibilityButton campaignId={campaignId} npcId={npc.id} />}
      </div>
    );
  }

  if (!sheet) {
    return isOwner ? (
      <button type="button" className="btn-primary" onClick={() => setCreating(true)}>Criar ficha</button>
    ) : (
      <p className="caption inline-block">Nenhuma informação da ficha disponível.</p>
    );
  }

  return (
    <div className="flex flex-col gap-4">
      {/* Visibilidade fica na aba Configurações da ficha. dono: interações vêm do NPC; jogador: do servidor (null se INTERACTIONS oculta) */}
      <CharacterSheetView sheet={sheet} isMaster={isMaster} campaignId={campaignId} onChange={changed}
        interactions={isOwner ? npc.interactions : sheet.interactions} />
    </div>
  );
}
