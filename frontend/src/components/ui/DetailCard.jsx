import { useRef, useState } from 'react';
import Icon from './Icon';

/**
 * Cartão clicável que abre o conteúdo num pop-up. `children` é o corpo (também sai na impressão);
 * `actions` são os controles que só existem no pop-up.
 */
export default function DetailCard({ title, tags, preview, color, extra, actions, onOpen, className = '', children }) {
  const ref = useRef(null);
  const [open, setOpen] = useState(false);
  function show() {
    setOpen(true);
    ref.current.showModal();
    onOpen?.();
  }
  const close = () => ref.current.close();
  return (
    <div className={`card-round detail-card !p-0 min-w-0 flex-1 text-sm ${className}`} style={color ? { '--card-color': color } : undefined}>
      <button type="button" className="detail-card-trigger" aria-haspopup="dialog" onClick={show}>
        <span className="flex flex-wrap items-center gap-2"><strong className="panel-title text-base">{title}</strong>{tags}</span>
        {preview && <span className="detail-card-preview">{preview}</span>}
        {extra}
      </button>
      <div className="hidden p-2 print:block">{children}</div>
      {/* <dialog> nativo: camada de topo e foco preso; Esc não fecha o modal do NPC por trás */}
      <dialog ref={ref} aria-label={title} className="pick-dialog panel no-print m-auto w-[min(680px,calc(100vw-24px))] p-0 text-[var(--text)] backdrop:bg-black/70"
        onClose={() => setOpen(false)} onKeyDown={(e) => e.key === 'Escape' && e.stopPropagation()}
        onClick={(e) => e.target === e.currentTarget && close()}>
        {open && (
          <div className="flex max-h-[85vh] flex-col" style={color ? { '--card-color': color } : undefined}>
            <header className="detail-head">
              <div className="min-w-0 flex-1">
                <h3 className="panel-title text-2xl leading-tight">{title}</h3>
                <div className="mt-1 flex flex-wrap items-center gap-2">{tags}</div>
              </div>
              <button type="button" className="btn-ghost shrink-0" aria-label="Fechar" autoFocus onClick={close}><Icon name="x" size={20} /></button>
            </header>
            <div className="detail-body">{children}</div>
            {actions && <footer className="detail-foot">{actions(close)}</footer>}
          </div>
        )}
      </dialog>
    </div>
  );
}
