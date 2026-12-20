import { useEffect, useState } from 'react';
import { AreaOptions, RarityOptions } from '../ui/GroupedOptions';
import { listArts, listKnowledge, listSpecs, listTraits } from '../../api/catalog';

// Tipos de interação predefinidos. "Outro" libera um campo para tipo personalizado.
const PREDEFINED_TYPES = ['Treino', 'Sparring', 'Negociação', 'Aprendizado', 'Diálogo', 'Aula', 'Sensei'];

// Alvos de treino que a interação pode ligar (bônus de didática do NPC). Vazio = sem ligação.
const TRAIN_TARGETS = [
  ['STR', 'Força'], ['DEX', 'Destreza'], ['CON', 'Constituição'], ['INT', 'Inteligência'], ['CHA', 'Carisma'],
  ['MEN', 'Mental'], ['HP', 'HP'], ['SP', 'SP'], ['KP', 'PQ'],
  ['TECHNIQUE', 'Técnica ou base de arte (o aluno escolhe)'], ['GRADUATION', 'Graduação de arte (Sensei)'],
  ['TRAIT', 'Traço ou Spec'], ['KNOWLEDGE', 'Estudo de conhecimento'],
];

/**
 * Editor das interações de um NPC: cada entrada tem tipo (dropdown, com "Outro"
 * para tipo livre), título, descrição (opcional) e custo em pontos de ócio.
 * Podem existir várias do mesmo tipo. Ao menos uma é obrigatória.
 */
export default function InteractionListEditor({ items, onChange, campaignId }) {
  const [arts, setArts] = useState([]);
  const [refs, setRefs] = useState({ traits: [], specs: [], knowledge: [] });
  useEffect(() => {
    let active = true;
    listArts(campaignId).then((d) => active && setArts(d)).catch(() => {});
    Promise.all([listTraits(campaignId), listSpecs(campaignId), listKnowledge()])
      .then(([traits, specs, knowledge]) => active && setRefs({ traits, specs, knowledge })).catch(() => {});
    return () => { active = false; };
  }, [campaignId]);
  function update(index, key, value) {
    onChange(items.map((it, i) => (i === index ? { ...it, [key]: value } : it)));
  }

  function changeType(index, selected) {
    // "Outro" limpa o tipo para o usuário digitar um valor livre
    // "Diálogo" é a conversa rápida do slot extra: sugere custo 0
    onChange(items.map((it, i) => (i === index ? {
      ...it,
      type: selected === 'Outro' ? '' : selected,
      ...(selected === 'Diálogo' ? { idlePointCost: 0 } : {}),
    } : it)));
  }

  function add() {
    onChange([...items, { type: 'Treino', name: '', description: '', idlePointCost: '' }]);
  }

  function remove(index) {
    onChange(items.filter((_, i) => i !== index));
  }

  return (
    <div>
      <div className="flex items-center justify-between">
        <h3 className="panel-title">
          Interações <span className="text-xs font-normal opacity-70">(opcional — para agendar na Agenda)</span>
        </h3>
        <button
          type="button"
          onClick={add}
          className="btn-ghost text-sm"
        >
          + Adicionar
        </button>
      </div>
      {items.length === 0 && (
        <p className="mt-1 text-xs text-[var(--text)] opacity-70">
          Sem interações o NPC não aparece para agendamento (serve só para ficha/combate).
        </p>
      )}
      {items.map((item, i) => {
        // Um tipo fora da lista predefinida (ou vazio) é tratado como "Outro"
        const isOther = !PREDEFINED_TYPES.includes(item.type);
        const selectValue = isOther ? 'Outro' : item.type;
        return (
          <div key={i} className="bubble mt-2 p-2">
            <div className="flex gap-2">
              <select
                value={selectValue}
                onChange={(e) => changeType(i, e.target.value)}
                title="Tipo da interação"
                className="w-36 field text-sm"
              >
                {PREDEFINED_TYPES.map((t) => (
                  <option key={t} value={t}>
                    {t}
                  </option>
                ))}
                <option value="Outro">Outro</option>
              </select>
              <input
                type="text"
                value={item.name}
                onChange={(e) => update(i, 'name', e.target.value)}
                placeholder="Título (ex.: Esgrima avançada)"
                className="flex-1 field text-sm"
              />
              <div className="flex items-center gap-1">
                <input
                  type="number"
                  min={0}
                  max={9999}
                  value={item.idlePointCost}
                  onChange={(e) => update(i, 'idlePointCost', e.target.value)}
                  placeholder="0"
                  title="Custo em pontos de ócio"
                  className="w-20 field text-sm"
                />
                <span className="text-xs text-[var(--text)] opacity-70" title="pontos de ócio">
                  ócio
                </span>
              </div>
              <button
                type="button"
                onClick={() => remove(i)}
                className="btn-ghost text-sm"
              >
                remover
              </button>
            </div>
            {isOther && (
              <input
                type="text"
                value={item.type}
                onChange={(e) => update(i, 'type', e.target.value)}
                placeholder="Tipo personalizado (ex.: Diplomacia)"
                className="mt-2 w-full field text-sm"
              />
            )}
            {['Treino', 'Aula', 'Sensei'].includes(item.type) && (
              <label className="mt-2 flex items-center gap-2 text-xs">
                <span className="label">Treina</span>
                <select
                  value={item.trainingTarget || ''}
                  onChange={(e) => update(i, 'trainingTarget', e.target.value)}
                  title="Alvo do treino: o jogador ganha o bônus de didática do NPC"
                  className="field text-sm"
                >
                  <option value="">{item.type === 'Treino' ? 'Nada (só narrativo)' : 'Padrão do tipo'}</option>
                  {TRAIN_TARGETS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
                </select>
              </label>
            )}
            {item.trainingTarget === 'TRAIT' && (
              <label className="mt-2 flex items-center gap-2 text-xs">
                <span className="label">Traço/Spec</span>
                <select value={item.refName || ''} onChange={(e) => update(i, 'refName', e.target.value)} className="field text-sm"
                  title="Fixa o traço ou a Spec que este NPC treina; vazio = o aluno escolhe">
                  <option value="">O aluno escolhe</option>
                  <optgroup label="— Traços —" />
                  <RarityOptions items={refs.traits} value={(t) => t.name} />
                  <optgroup label="— Specs —" />
                  <RarityOptions items={refs.specs} value={(t) => t.name} />
                </select>
              </label>
            )}
            {item.trainingTarget === 'KNOWLEDGE' && (
              <label className="mt-2 flex items-center gap-2 text-xs">
                <span className="label">Conhecimento</span>
                <select value={item.refName || ''} onChange={(e) => update(i, 'refName', e.target.value)} className="field text-sm"
                  title="Fixa o conhecimento que este NPC ensina; vazio = o aluno escolhe (o NPC precisa ter o nível na ficha)">
                  <option value="">O aluno escolhe</option>
                  <AreaOptions items={refs.knowledge} />
                </select>
              </label>
            )}
            {(item.trainingTarget === 'TECHNIQUE' || (item.type === 'Aula' && !item.trainingTarget)) && (
              <label className="mt-2 flex items-center gap-2 text-xs">
                <span className="label">Arte</span>
                <select value={item.artId || ''} onChange={(e) => update(i, 'artId', e.target.value)} className="field text-sm"
                  title="Limita a aula a uma arte: o aluno escolhe qualquer técnica ou base dela e o bônus vale para todas">
                  <option value="">Qualquer arte (só aprendizado)</option>
                  {arts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
                </select>
              </label>
            )}
            <textarea
              rows={2}
              value={item.description}
              onChange={(e) => update(i, 'description', e.target.value)}
              placeholder="Descrição (opcional)"
              className="mt-2 w-full field text-sm"
            />
          </div>
        );
      })}
    </div>
  );
}
