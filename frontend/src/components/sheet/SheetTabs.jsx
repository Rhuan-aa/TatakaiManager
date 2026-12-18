import { useEffect, useRef } from 'react';

/** Abas WAI-ARIA. tabs: [{ id, label, alert? }] (alert = pendência: aba pisca em vermelho); o painel é renderizado pelo pai com id `${idBase}-panel`. */
export default function SheetTabs({ tabs, active, onChange, idBase = 'sheet' }) {
  const refs = useRef({});
  function onKeyDown(e) {
    const i = tabs.findIndex((t) => t.id === active);
    let n = null;
    if (e.key === 'ArrowRight') n = (i + 1) % tabs.length;
    else if (e.key === 'ArrowLeft') n = (i - 1 + tabs.length) % tabs.length;
    else if (e.key === 'Home') n = 0;
    else if (e.key === 'End') n = tabs.length - 1;
    if (n == null) return;
    e.preventDefault();
    onChange(tabs[n].id);
    refs.current[tabs[n].id]?.focus();
  }
  return (
    <div className="sheet-tabs no-print" role="tablist" aria-label="Seções da ficha" onKeyDown={onKeyDown}>
      {tabs.map((t) => (
        <button key={t.id} type="button" role="tab" id={`${idBase}-tab-${t.id}`} ref={(el) => { refs.current[t.id] = el; }}
          aria-selected={t.id === active} aria-controls={`${idBase}-panel`} tabIndex={t.id === active ? 0 : -1}
          className={`sheet-tab${t.alert ? ' is-alert' : ''}`} onClick={() => onChange(t.id)}>
          {t.label}
          {t.alert && <span className="sr-only"> (pendência)</span>}
        </button>
      ))}
    </div>
  );
}

/** Painel da aba ativa: remonta ao trocar de aba e entra deslizando pelo lado de onde a aba está (data-dir). */
export function SheetTabPanel({ id, index, idBase, children }) {
  const prev = useRef(index);
  const dir = index >= prev.current ? 'fwd' : 'back';
  useEffect(() => { prev.current = index; }, [index]);
  return (
    <div key={id} role="tabpanel" id={`${idBase}-panel`} aria-labelledby={`${idBase}-tab-${id}`} tabIndex={0}
      className="sheet-tabpanel" data-dir={dir}>
      {children}
    </div>
  );
}
