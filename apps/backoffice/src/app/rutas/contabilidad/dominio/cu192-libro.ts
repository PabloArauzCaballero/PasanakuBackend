import { HttpClient } from '@angular/common/http'
import { inject } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import type { AsientoDelMayor } from 'clientes/angular/nucleo-financiero/model/asientoDelMayor'
import type { ControlContable } from 'clientes/angular/nucleo-financiero/model/controlContable'
import type { MovimientoContable } from 'clientes/angular/nucleo-financiero/model/movimientoContable'
import type { OperacionContable } from 'clientes/angular/nucleo-financiero/model/operacionContable'
import type { OperacionCruzada } from 'clientes/angular/nucleo-financiero/model/operacionCruzada'
import type { OperacionesCruzadas } from 'clientes/angular/nucleo-financiero/model/operacionesCruzadas'
import type { PaginaDeAsientos } from 'clientes/angular/nucleo-financiero/model/paginaDeAsientos'
import type { PaginaDeMovimientosPorRevisar } from 'clientes/angular/nucleo-financiero/model/paginaDeMovimientosPorRevisar'
import type { DesembolsoEnLista } from 'clientes/angular/entregas/model/desembolsoEnLista'
import type { PaginaDeDesembolsos } from 'clientes/angular/entregas/model/paginaDeDesembolsos'
import { GATEWAY } from '../../../nucleo/gateway'
import type { PedirPorCursor } from '../../../nucleo/tabla/cursor'

/**
 * CU-192 y CU-193 · el libro de asientos, su control y su exportación (`nucleo-financiero.yaml` 3.51.0). Todo es `GET`: acá no
 * hay forma de crear, corregir ni borrar un asiento. Los totales y si cuadra los calcula el servidor desde el mayor; el
 * navegador no suma importes.
 */
export type { AsientoDelMayor, ControlContable, DesembolsoEnLista, MovimientoContable, OperacionContable, OperacionCruzada }

export type Filtros = Readonly<Record<string, string>>

/** Los filtros del libro, con el nombre que llevan en la URL. Uno que no esté acá no viaja. */
export const FILTROS_DEL_LIBRO = ['desde', 'hasta', 'cuentaCodigo', 'operacion', 'moneda', 'situacion'] as const

/** Las operaciones que no mueven una billetera se piden por el origen del asiento; las demás, por el tipo de movimiento. */
const POR_ORIGEN: readonly string[] = ['ENTREGA', 'COBERTURA', 'COMISION', 'AJUSTE', 'COBRO_CXC', 'FACTURA_PROVEEDOR', 'DEPRECIACION_ACTIVO']

export function parametrosDelLibro(filtros: Filtros): Record<string, string> {
  const { operacion, ...resto } = Object.fromEntries(FILTROS_DEL_LIBRO.flatMap((f) => (filtros[f] ? [[f, filtros[f]]] : []))) as Record<string, string>
  return operacion ? { ...resto, [POR_ORIGEN.includes(operacion) ? 'origenTipo' : 'tipoDeMovimiento']: operacion } : resto
}

const conCursor = (nombre: string, cursor: number | null, limite: number) => ({ limite: String(limite), ...(cursor === null ? {} : { [nombre]: String(cursor) }) })

/** Una fábrica en contexto de inyección: ninguna pantalla importa `HttpClient`. */
export function libroContable() {
  const http = inject(HttpClient)
  const base = inject(GATEWAY)
  const pedir = <R>(url: string, params: Record<string, string | string[]> = {}) => firstValueFrom(http.get<R>(url, { params }))
  const asientosDe = (ruta: string, parametros: (f: Filtros) => Record<string, string>): PedirPorCursor<AsientoDelMayor, number> =>
    async ({ limite, cursor, filtros }) => {
      const p = await pedir<PaginaDeAsientos>(`${base}${ruta}`, { ...parametros(filtros), ...conCursor('antesDeNumero', cursor, limite) })
      return { items: p.items, siguiente: p.proximoAntesDeNumero ?? null }
    }

  return {
    asientos: asientosDe('/contabilidad/asientos', parametrosDelLibro),
    queNoCuadran: asientosDe('/contabilidad/control/asientos-que-no-cuadran', (f) => ({ ...f })),
    porRevisar: (async ({ limite, cursor, filtros }) => {
      const p = await pedir<PaginaDeMovimientosPorRevisar>(`${base}/contabilidad/control/movimientos-por-revisar`, { ...filtros, ...conCursor('antesDeSecuencia', cursor, limite) })
      return { items: p.items, siguiente: p.proximoAntesDeSecuencia ?? null }
    }) as PedirPorCursor<MovimientoContable, number>,
    asiento: (id: string) => pedir<AsientoDelMayor>(`${base}/contabilidad/asientos/${encodeURIComponent(id)}`),
    operacion: (clase: string, id: string) => pedir<OperacionContable>(`${base}/contabilidad/operaciones/${encodeURIComponent(clase)}/${encodeURIComponent(id)}`),
    control: (periodo: Filtros) => pedir<ControlContable>(`${base}/contabilidad/control`, { ...periodo }),
    /** Los desembolsos que `entregas` da por acreditados, del más nuevo al más viejo, y cuáles de sus entregas están en el libro. */
    async entregasAcreditadas(limite: number, cursor: { a: string; b: string } | null): Promise<{ desembolsos: DesembolsoEnLista[]; enElLibro: OperacionCruzada[]; siguiente: { a: string; b: string } | null }> {
      const p = await pedir<PaginaDeDesembolsos>(`${base}/desembolsos`, {
        estados: ['ACREDITADA'],
        limite: String(limite),
        ...(cursor ? { antesDe: cursor.a, antesDeId: cursor.b } : {}),
      })
      const ids = [...new Set(p.items.map((d) => d.entregaId))]
      const cruce = ids.length ? await pedir<OperacionesCruzadas>(`${base}/contabilidad/operaciones/ENTREGA`, { ids }) : { items: [] }
      const hayMas = p.items.length > 0 && p.proximoAntesDe != null && p.proximoAntesDeId != null
      return { desembolsos: p.items, enElLibro: cruce.items, siguiente: hayMas ? { a: p.proximoAntesDe!, b: p.proximoAntesDeId! } : null }
    },
    /** CU-193 · el archivo que arma el servidor. El hash va en la cabecera: se muestra, no se recalcula. */
    async exportar(filtros: Filtros): Promise<{ archivo: Blob; hash: string | null }> {
      const r = await firstValueFrom(http.get(`${base}/contabilidad/asientos/exportacion`, { params: parametrosDelLibro(filtros), observe: 'response', responseType: 'blob' }))
      return { archivo: r.body ?? new Blob(), hash: r.headers.get('X-Hash-Contenido') }
    },
    /** CU-193 · sumas y saldos, o el mayor de una cuenta, con los días pedidos. */
    async reporte(cual: 'sumas-y-saldos' | 'mayor', params: Record<string, string>): Promise<{ archivo: Blob; hash: string | null }> {
      const url = cual === 'mayor' ? `${base}/contabilidad/reportes/mayor` : `${base}/contabilidad/reportes/sumas-y-saldos`
      const r = await firstValueFrom(http.get(url, { params, observe: 'response', responseType: 'blob' }))
      return { archivo: r.body ?? new Blob(), hash: r.headers.get('X-Hash-Contenido') }
    },
  }
}
