import { effect, signal, untracked, type Signal } from '@angular/core'
import { mensajeDe, type ErrorTraducido } from '../../../nucleo/errores'
import { cargadorPorCursor, type PedirPorCursor } from '../../../nucleo/tabla/cursor'

export type EstadoDePaginas = 'cargando' | 'lista' | 'denegado' | 'error'

/** Lo que falló, ya traducido por `erroresInterceptor`; si no vino de ahí, un mensaje propio y nunca el crudo. */
export function errorLeido(e: unknown): ErrorTraducido {
  return e && typeof e === 'object' && typeof (e as ErrorTraducido).mensaje === 'string' ? (e as ErrorTraducido) : { mensaje: mensajeDe(undefined, 500) }
}

/**
 * Las páginas de un listado del libro (CU-192). Se diferencia de `crearListadoPorCursor` en que los filtros son una señal de
 * afuera —la dirección de la pantalla— y todos viajan al servidor: no busca ni filtra dentro de la página, porque en un libro
 * contable «no aparece» tiene que significar «no está». Cambiar un filtro vuelve a la primera página; una respuesta vieja se
 * descarta.
 */
export function crearPaginasPorNumero<T, C = number>(pedir: PedirPorCursor<T, C>, filtros: Signal<Readonly<Record<string, string>>>, tamano = 25) {
  let cargador = cargadorPorCursor(pedir)
  const pagina = signal(1)
  const porPagina = signal(tamano)
  const filas = signal<T[]>([])
  const total = signal(0)
  const estado = signal<EstadoDePaginas>('cargando')
  const error = signal<ErrorTraducido | null>(null)
  let turno = 0

  async function cargar(): Promise<void> {
    const mio = ++turno
    estado.set('cargando')
    error.set(null)
    try {
      const r = await cargador({ pagina: pagina(), tamano: porPagina(), orden: null, filtros: filtros() })
      if (mio !== turno) return
      filas.set(r.filas)
      total.set(r.total)
      estado.set('lista')
    } catch (e) {
      if (mio !== turno) return
      filas.set([])
      error.set(errorLeido(e))
      estado.set(error()?.estado === 403 ? 'denegado' : 'error')
    }
  }

  effect(() => {
    filtros()
    untracked(() => {
      pagina.set(1)
      void cargar()
    })
  })

  return {
    filas: filas.asReadonly(),
    estado: estado.asReadonly(),
    error: error.asReadonly(),
    pagina: pagina.asReadonly(),
    porPagina: porPagina.asReadonly(),
    /** Lo recorrido más una página si el servidor dijo que hay otra: el contrato no da un total y no se inventa. */
    total: total.asReadonly(),
    irAPagina(n: number): void {
      const destino = Math.max(1, Math.trunc(n) || 1)
      if (destino === pagina()) return
      pagina.set(destino)
      void cargar()
    },
    cambiarPorPagina(n: number): void {
      if (!Number.isFinite(n) || n <= 0 || n === porPagina()) return
      porPagina.set(n)
      pagina.set(1)
      void cargar()
    },
    /** Desde cero: el libro pudo crecer y los cursores guardados ya no valen. */
    recargar(): void {
      cargador = cargadorPorCursor(pedir)
      pagina.set(1)
      void cargar()
    },
  }
}

export type PaginasPorNumero<T> = ReturnType<typeof crearPaginasPorNumero<T>>
