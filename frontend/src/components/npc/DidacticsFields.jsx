/** Didática como instrutor (bônus ao ensinar técnica) e temperamento (nota só do Mestre). */
export const DIDACTICS_LABEL = { NONE: 'Sem Aptidão', EDUCATOR: 'Educador', SAGE: 'Sábio' };

export default function DidacticsFields({ didactics, temperament, onDidactics, onTemperament }) {
  return (
    <div className="well grid gap-3 sm:grid-cols-2">
      <div>
        <label htmlFor="npc-didactics" className="label">Didática (Aula)</label>
        <select id="npc-didactics" className="field" value={didactics} onChange={(e) => onDidactics(e.target.value)}>
          {Object.entries(DIDACTICS_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
        <p className="hint">Bônus ao ensinar técnica: Educador +1, Sábio +2; Sem Aptidão rola d100 (41+ vale +1).</p>
      </div>
      <div>
        <label htmlFor="npc-temperament" className="label">Temperamento <span className="opacity-60">(só o Mestre vê)</span></label>
        <input id="npc-temperament" className="field" maxLength={500} value={temperament}
          onChange={(e) => onTemperament(e.target.value)} />
      </div>
    </div>
  );
}
