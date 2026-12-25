/** Apoyo de los specs de Mensajería y del alta de proveedor: operar un formulario como la persona (por su etiqueta). */
export const textoDe = (el: Element | null | undefined) => el?.textContent?.replace(/\s+/g, ' ').trim() ?? ''

/** El control (input, textarea o select) asociado a la etiqueta visible que empieza con `etiqueta`. */
export function controlDe(raiz: Element, etiqueta: string): HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement {
  const label = Array.from(raiz.querySelectorAll('label')).find((l) => textoDe(l).startsWith(etiqueta) && l.htmlFor)
  const control = label ? raiz.querySelector(`#${label.htmlFor}`) : null
  if (!control) throw new Error(`No hay campo «${etiqueta}»`)
  return control as HTMLInputElement
}

export function escribir(raiz: Element, etiqueta: string, valor: string): void {
  const c = controlDe(raiz, etiqueta)
  c.value = valor
  c.dispatchEvent(new Event(c instanceof HTMLSelectElement ? 'change' : 'input'))
}

export function botonDe(raiz: Element, nombre: string | RegExp): HTMLButtonElement {
  const b = Array.from(raiz.querySelectorAll('button')).find((x) => (typeof nombre === 'string' ? textoDe(x) === nombre : nombre.test(textoDe(x))))
  if (!b) throw new Error(`No hay botón «${String(nombre)}»`)
  return b as HTMLButtonElement
}

/** Deja correr microtareas y efectos (señales, `resource`) y vuelve a pintar. */
export async function pintar(fixture: { whenStable: () => Promise<unknown>; detectChanges: () => void }): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise<void>((r) => setTimeout(r, 0))
    await fixture.whenStable()
    fixture.detectChanges()
  }
}
