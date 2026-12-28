import { HttpClient, httpResource } from '@angular/common/http'
import { inject, type Signal } from '@angular/core'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { FacturaDePublicidad } from 'clientes/angular/publicidad/model/facturaDePublicidad'
import type { PaginaDeFacturas } from 'clientes/angular/publicidad/model/paginaDeFacturas'
import { firstValueFrom } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'

/** CU-114 · las facturas de publicidad y su corrección con nota de crédito, entre dos personas. */
export type Situacion = 'corregible' | 'con-cobros' | 'por-resolver' | 'espera-a-otra' | 'sin-confirmar' | 'corregida'

export type FilaDeFactura = {
  id: string
  razonSocial: string
  periodo: string
  importe: string
  emitida: string
  emitidaIso: string
  situacion: Situacion
  textoDeSituacion: string
  notaId: string | null
  motivo: string
}

export const situaciones: Record<Situacion, { texto: string; tono: 'ok' | 'aviso' | 'error' | 'info' }> = {
  corregible: { texto: 'Sin cobros', tono: 'info' },
  'con-cobros': { texto: 'Con cobros', tono: 'ok' },
  'por-resolver': { texto: 'Corrección por resolver', tono: 'aviso' },
  'espera-a-otra': { texto: 'Espera a otra persona', tono: 'aviso' },
  'sin-confirmar': { texto: 'Aprobada, espera a Contabilidad', tono: 'aviso' },
  corregida: { texto: 'Corregida', tono: 'error' },
}

function situacionDe(f: FacturaDePublicidad): Situacion {
  if (f.correccion?.estado === 'APROBADA') return f.acreditada ? 'corregida' : 'sin-confirmar'
  if (f.correccion) return f.pedidaPorMi ? 'espera-a-otra' : 'por-resolver'
  return f.conCobros ? 'con-cobros' : 'corregible'
}

export function filaDeFactura(f: FacturaDePublicidad): FilaDeFactura {
  const situacion = situacionDe(f)
  return {
    id: f.facturaPublicidadId,
    razonSocial: f.razonSocial,
    periodo: f.periodo,
    importe: `${f.moneda} ${f.montoTotal}`,
    emitida: formatearFecha(f.generadaEn, false),
    emitidaIso: f.generadaEn,
    situacion,
    textoDeSituacion: situaciones[situacion].texto,
    notaId: f.correccion?.notaId ?? null,
    motivo: f.motivo ?? '',
  }
}

export function recursoDeFacturas(despuesDe: Signal<string | null>) {
  const gateway = inject(GATEWAY)
  return httpResource<PaginaDeFacturas>(() => {
    const cursor = despuesDe()
    return `${gateway}/publicidad/facturas?limite=100${cursor ? `&despuesDe=${encodeURIComponent(cursor)}` : ''}`
  })
}

export function accionesDeCorreccion() {
  const http = inject(HttpClient)
  const gateway = inject(GATEWAY)
  return {
    pedir: (facturaId: string, motivo: string) =>
      firstValueFrom(http.post(`${gateway}/publicidad/facturas/${encodeURIComponent(facturaId)}/correcciones`, { motivo }, { context: contextoIdempotente(`corregir:${facturaId}:${motivo}`) })),
    resolver: (notaId: string, aprobar: boolean) =>
      firstValueFrom(http.post(`${gateway}/publicidad/correcciones-de-factura/${encodeURIComponent(notaId)}/resolucion`, { aprobar }, { context: contextoIdempotente(`resolver:${notaId}:${aprobar}`) })),
  }
}

export type Rechazo = Pick<Partial<ErrorTraducido>, 'trazaId' | 'estado' | 'sinConexion'> & { mensaje: string; releer?: boolean }

const porCodigo: Record<string, string> = {
  'AP-CU114-13': 'Esa factura ya tiene cobros: no se corrige con esta nota, lo resuelve Contabilidad.',
  'AP-CU114-14': 'Esa factura ya tiene una corrección: alguien la pidió antes.',
  'AP-CU114-15': 'La corrección la resuelve una persona distinta de quien la pidió.',
  'AP-CU114-16': 'Esa corrección ya se resolvió.',
  'AP-CU114-18': 'Aprobar correcciones está apagado hasta que Contabilidad pueda cerrar la cuenta anterior.',
}

export function rechazoDeCorreccion(e: unknown): Rechazo {
  const t = (e ?? {}) as Partial<ErrorTraducido>
  const base = { trazaId: t.trazaId, estado: t.estado, sinConexion: t.sinConexion }
  const conocido = t.codigo ? porCodigo[t.codigo] : undefined
  if (conocido) return { ...base, mensaje: conocido, releer: true }
  return { ...base, mensaje: typeof t.mensaje === 'string' ? t.mensaje : 'No se pudo guardar. Probá de nuevo.' }
}
