import { DestroyRef, ElementRef, inject, signal, type Signal } from '@angular/core'

/** Cómo se reparte la bandeja según el ancho que le da quien la monta (no el de la ventana: el portal tiene menú lateral). */
export type Disposicion = 'telefono' | 'tableta' | 'escritorio'

/** Cortes en rem (se convierten con el tamaño de letra raíz, así respetan el zoom de texto). */
const TABLETA_REM = 40
const ESCRITORIO_REM = 64

export function disposicionPara(anchoPx: number, remPx: number): Disposicion {
  if (anchoPx < TABLETA_REM * remPx) return 'telefono'
  if (anchoPx < ESCRITORIO_REM * remPx) return 'tableta'
  return 'escritorio'
}

/**
 * Observa el ancho del propio componente con `ResizeObserver`. Sin él (pruebas en jsdom, SSR) queda
 * en `escritorio`, que muestra todas las columnas: nada se oculta por no poder medir.
 */
export function disposicionDelAnfitrion(): Signal<Disposicion> {
  const anfitrion = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement
  const actual = signal<Disposicion>('escritorio')
  if (typeof ResizeObserver === 'undefined' || typeof getComputedStyle === 'undefined') return actual
  const rem = () => parseFloat(getComputedStyle(document.documentElement).fontSize) || 16 // permitido: respaldo del tamaño raíz del navegador
  const observador = new ResizeObserver(([entrada]) => {
    if (entrada) actual.set(disposicionPara(entrada.contentRect.width, rem()))
  })
  observador.observe(anfitrion)
  inject(DestroyRef).onDestroy(() => observador.disconnect())
  return actual
}
