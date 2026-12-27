/**
 * A dónde va el foco después de una acción del armador. El botón que se usó desaparece, se mueve o se apaga, y el navegador deja el
 * foco en la nada: quien usa el teclado o un lector pierde el lugar. Se busca por el indicador, que es lo que no cambia.
 */
const filas = (raiz: HTMLElement, lista: string): HTMLElement[] => Array.from(raiz.querySelectorAll<HTMLElement>(`${lista} li[data-indicador]`))
const boton = (fila: HTMLElement | undefined, accion: string): HTMLButtonElement | null => fila?.querySelector<HTMLButtonElement>(`[data-accion="${accion}"] button:not(:disabled)`) ?? null
const titulo = (raiz: HTMLElement, id: string): HTMLElement | null => raiz.querySelector<HTMLElement>(`#${id}`)

/** El indicador que sigue a `codigo` en la lista de los que se pueden agregar. Se pregunta antes de agregarlo. */
export function siguienteDisponible(raiz: HTMLElement, codigo: string): string | undefined {
  const codigos = filas(raiz, 'ap-lista-de-disponibles').map((f) => f.dataset['indicador'])
  return codigos[codigos.indexOf(codigo) + 1]
}

/** Agregar varios seguidos es lo común: queda en el «Agregar» que sigue. Si era el último, o ya no entran más, en el título. */
export function enfocarDisponible(raiz: HTMLElement, codigo: string | undefined): void {
  const fila = filas(raiz, 'ap-lista-de-disponibles').find((f) => f.dataset['indicador'] === codigo)
  ;(boton(fila, 'agregar') ?? titulo(raiz, 'armador-disponibles'))?.focus()
}

/** En el mismo botón de la misma fila o, si al llegar a la punta se apagó, en el opuesto. */
export function enfocarMovida(raiz: HTMLElement, codigo: string, accion: 'subir' | 'bajar'): void {
  const fila = filas(raiz, 'ap-lista-de-elegidos').find((f) => f.dataset['indicador'] === codigo)
  ;(boton(fila, accion) ?? boton(fila, accion === 'subir' ? 'bajar' : 'subir'))?.focus()
}

/** En la fila que ocupó el lugar de la que se quitó; si no quedó ninguna ahí, en el título. */
export function enfocarTrasQuitar(raiz: HTMLElement, lugar: number): void {
  ;(boton(filas(raiz, 'ap-lista-de-elegidos')[lugar], 'quitar') ?? titulo(raiz, 'armador-elegidos'))?.focus()
}

/** Lo que tarda, como mucho, un doble toque de tecla sin querer: el tiempo de doble clic de Windows. */
const TIEMPO_DE_DOBLE_TOQUE = 500

/**
 * Frena la tecla que sobra. Después de agregar o quitar, el foco pasa a otro botón, y repetir o mantener Enter lo activaría sin que la
 * persona lo haya elegido. Vale solo para el botón al que el foco llegó solo: si la persona se movió a otro, lo eligió. Una tecla
 * apretada nunca activa un botón dos veces.
 */
export class FrenoDeTecla {
  private hasta = 0
  private destino: Element | null = null

  /** El foco acaba de pasar a otro botón. */
  armar(): void {
    this.destino = document.activeElement
    this.hasta = performance.now() + TIEMPO_DE_DOBLE_TOQUE
  }

  /** Al apretar y al soltar: Enter activa al apretar; Espacio, al soltar. */
  frenar(e: KeyboardEvent): void {
    if ((e.key !== 'Enter' && e.key !== ' ') || !(e.target instanceof HTMLButtonElement)) return
    if (e.repeat || (e.target === this.destino && performance.now() < this.hasta)) e.preventDefault()
  }
}
