import { HttpClient, HttpParams } from '@angular/common/http'
import { inject, signal } from '@angular/core'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'

export type Consulta<T> =
  | { tipo: 'sin-pedir' }
  | { tipo: 'cargando' }
  | { tipo: 'lista'; datos: T }
  | { tipo: 'error'; mensaje: string; trazaId?: string }

/** Una lectura de `erp` con sus estados a la vista. Cada pedido nuevo descarta el anterior. */
export function crearConsulta<T>() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  const estado = signal<Consulta<T>>({ tipo: 'sin-pedir' })
  let ultimo = 0
  return {
    estado: estado.asReadonly(),
    pedir(ruta: string, parametros: Record<string, string | number> = {}): void {
      const turno = ++ultimo
      estado.set({ tipo: 'cargando' })
      http.get<T>(`${gateway}${ruta}`, { params: new HttpParams({ fromObject: parametros }) }).subscribe({
        next: (datos) => turno === ultimo && estado.set({ tipo: 'lista', datos }),
        error: (e: ErrorTraducido) => turno === ultimo && estado.set({ tipo: 'error', mensaje: e.mensaje, trazaId: e.trazaId }),
      })
    },
  }
}

export const hoyEnBolivia = (): string => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/La_Paz' }).format(new Date())
