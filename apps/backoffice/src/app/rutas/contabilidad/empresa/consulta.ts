import { signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'

export type Consulta<T> =
  | { tipo: 'sin-pedir' }
  | { tipo: 'cargando' }
  | { tipo: 'lista'; datos: T }
  | { tipo: 'error'; mensaje: string; trazaId?: string }

/** Una lectura de `erp` con sus estados a la vista. Cada pedido nuevo descarta el anterior. */
export function crearConsulta<T>() {
  const estado = signal<Consulta<T>>({ tipo: 'sin-pedir' })
  let ultimo = 0
  return {
    estado: estado.asReadonly(),
    pedir(lectura: Observable<T>): void {
      const turno = ++ultimo
      estado.set({ tipo: 'cargando' })
      lectura.subscribe({
        next: (datos) => turno === ultimo && estado.set({ tipo: 'lista', datos }),
        error: (e: ErrorTraducido) => turno === ultimo && estado.set({ tipo: 'error', mensaje: e.mensaje, trazaId: e.trazaId }),
      })
    },
  }
}

export const hoyEnBolivia = (): string => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' }).format(new Date())
