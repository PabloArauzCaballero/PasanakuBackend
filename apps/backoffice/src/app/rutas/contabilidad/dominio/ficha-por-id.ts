import { signal } from '@angular/core'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { errorLeido } from '../listado/paginas-por-numero'

export type EstadoDeFicha = 'cargando' | 'hallada' | 'noEsta' | 'sinAcceso' | 'error'

/** Una ficha que se pide por su identificador: sus estados, y la respuesta vieja se descarta si la ruta cambió. */
export function crearFicha<T>() {
  const vista = signal<T | null>(null)
  const estado = signal<EstadoDeFicha>('cargando')
  const error = signal<ErrorTraducido | null>(null)
  let turno = 0
  return {
    vista: vista.asReadonly(),
    estado: estado.asReadonly(),
    error: error.asReadonly(),
    async cargar(pedir: () => Promise<T>): Promise<void> {
      const mio = ++turno
      estado.set('cargando')
      vista.set(null)
      error.set(null)
      try {
        const v = await pedir()
        if (mio !== turno) return
        vista.set(v)
        estado.set('hallada')
      } catch (e) {
        if (mio !== turno) return
        const leido = errorLeido(e)
        error.set(leido)
        // 400: el identificador de la dirección no tiene forma de identificador; para quien mira, tampoco existe.
        estado.set(leido.estado === 404 || leido.estado === 400 ? 'noEsta' : leido.estado === 403 ? 'sinAcceso' : 'error')
      }
    },
  }
}
