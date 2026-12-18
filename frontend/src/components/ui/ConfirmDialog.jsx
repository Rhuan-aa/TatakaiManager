import { useCallback, useRef, useState } from 'react';

/**
 * Confirmação no estilo do site (substitui window.confirm).
 * const [ask, confirmNode] = useConfirm();  ...  if (!(await ask({ title, message, confirmLabel, danger }))) return;
 * Renderize {confirmNode} uma vez no componente.
 */
export function useConfirm() {
  const ref = useRef(null);
  const resolver = useRef(null);
  const [opts, setOpts] = useState(null);

  const ask = useCallback((o) => new Promise((resolve) => {
    resolver.current = resolve;
    setOpts(o);
    requestAnimationFrame(() => ref.current?.showModal());
  }), []);

  function finish(ok) {
    ref.current?.close();
    resolver.current?.(ok);
    resolver.current = null;
    setOpts(null);
  }

  const node = (
    <dialog ref={ref} className="pick-dialog panel m-auto w-[min(440px,calc(100vw-32px))] p-0 text-[var(--text)] backdrop:bg-black/70"
      onCancel={(e) => { e.preventDefault(); finish(false); }}
      onKeyDown={(e) => e.key === 'Escape' && e.stopPropagation()}>
      {opts && (
        <div className="flex flex-col gap-3 p-4" role="alertdialog" aria-labelledby="confirm-title">
          <h3 id="confirm-title" className="panel-title text-xl">{opts.title ?? 'Confirmar'}</h3>
          <p className="text-sm">{opts.message}</p>
          <div className="flex justify-end gap-2">
            <button type="button" className="btn-ghost" autoFocus onClick={() => finish(false)}>Cancelar</button>
            <button type="button" className="btn-primary" onClick={() => finish(true)}>{opts.confirmLabel ?? 'Confirmar'}</button>
          </div>
        </div>
      )}
    </dialog>
  );
  return [ask, node];
}
