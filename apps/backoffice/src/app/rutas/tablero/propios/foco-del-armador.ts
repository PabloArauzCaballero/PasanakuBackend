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
