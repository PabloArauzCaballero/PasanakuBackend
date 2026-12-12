import { HttpClient } from '@angular/common/http'
import { inject, InjectionToken } from '@angular/core'
import type { ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import { firstValueFrom } from 'rxjs'
import type { FichaDeServicio } from 'clientes/angular/auditoria'
import { GATEWAY } from '../../../nucleo/gateway'
import { decimal } from '../../tablero/dominio/indicadores'
import { presupuestoNegativo, SIN_DATO } from './salud-de-servicios'

/** One recent incident of the service, already formatted for the card. */
export type IncidenteDeLaFicha = { codigo: string; titulo: string; severidad: string; estado: string; detectado: string }

/** The service card as the drawer paints it: every value is already text, «—» when no source provides it. */
export type Ficha = {
  id: string
  icono: NombreDeIcono
  proposito: string
  lenguaje: string
  stack: readonly string[]
  identidad: readonly ClaveValor[]
  contrato: readonly ClaveValor[]
  salud: readonly ClaveValor[]
  incidentes: readonly IncidenteDeLaFicha[]
}

export interface PuertoFichaDeServicio {
  obtener(id: string): Promise<Ficha>
}

// The icon is presentation, not catalogue data (ambiguity A3 of the L7 plan): a service without one gets the server.
const ICONOS: Readonly<Record<string, NombreDeIcono>> = {
  identidad: 'persona', kyc: 'escudo', 'nucleo-financiero': 'billetera', aportes: 'aporte', entregas: 'entrega',
  grupos: 'grupo', garantia: 'candado', notificaciones: 'campana', organizador: 'calendario', tarifas: 'comision',
  cumplimiento: 'balanza', auditoria: 'historial', transparencia: 'verificado', erp: 'libro', publicidad: 'megafono',
  inversiones: 'tendencia', conversaciones: 'mensaje',
}
const ESTADO: Readonly<Record<string, string>> = { ARRIBA: 'Operativo', DEGRADADO: 'Degradado', CAIDO: 'Caído' }

const porcentaje = (v?: string) => (v ? `${decimal(v)} %` : SIN_DATO)

function veredicto(f: FichaDeServicio): ClaveValor {
  if (f.sloIncumplido === undefined) return { etiqueta: 'Veredicto del SLO', valor: 'Sin medición todavía' }
  return f.sloIncumplido
    ? { etiqueta: 'Veredicto del SLO', valor: 'SLO incumplido: el presupuesto de error se agotó', tono: 'aviso' }
    : { etiqueta: 'Veredicto del SLO', valor: 'Dentro del objetivo', tono: 'ok' }
}

/** The contract to the card. Nothing is computed here that the server did not decide, except formatting. */
export function fichaDesdeContrato(f: FichaDeServicio): Ficha {
  const s = f.salud
  const estado = s ? (ESTADO[s.estado] ?? 'Caído') : 'Sin respuesta de la sonda'
  return {
    id: f.id,
    icono: ICONOS[f.id] ?? 'servidor',
    proposito: f.proposito ?? SIN_DATO,
    lenguaje: f.lenguaje,
    stack: f.stack,
    identidad: [
      { etiqueta: 'Módulo de la bóveda', valor: f.modulo },
      { etiqueta: 'Esquema', valor: f.esquema, mono: true },
      { etiqueta: 'Rol de base de datos', valor: f.rolDeBase, mono: true },
      { etiqueta: 'Prefijos de ruta', valor: f.prefijos.join('  ·  ') || undefined, mono: true },
    ],
    contrato: [
      { etiqueta: 'Archivo OpenAPI', valor: f.contrato?.ruta, mono: true },
      { etiqueta: 'Título y versión', valor: f.contrato ? `${f.contrato.titulo ?? f.id} ${f.contrato.version ?? ''}`.trim() : undefined },
      { etiqueta: 'Rutas declaradas', valor: f.contrato?.rutas },
    ],
    salud: [
      { etiqueta: 'Estado ahora', valor: estado, tono: s?.estado === 'ARRIBA' ? 'ok' : s?.estado === 'DEGRADADO' ? 'aviso' : 'error' },
      { etiqueta: 'Latencia de la sonda', valor: s?.latenciaMs === undefined ? undefined : `${s.latenciaMs} ms` },
      { etiqueta: 'Disponibilidad 30 días', valor: porcentaje(s?.disponibilidad30d) },
      { etiqueta: 'Objetivo (SLO)', valor: porcentaje(f.objetivoSlo) },
      {
        etiqueta: 'Presupuesto de error restante',
        valor: porcentaje(s?.presupuestoErrorRestante),
        ...(presupuestoNegativo(s?.presupuestoErrorRestante) ? { tono: 'aviso' as const } : {}),
      },
      { etiqueta: 'Última interrupción', valor: s?.ultimaInterrupcion ? formatearFecha(s.ultimaInterrupcion) : SIN_DATO },
      veredicto(f),
    ],
    incidentes: f.incidentes.map((i) => ({
      codigo: i.codigo,
      titulo: i.titulo,
      severidad: i.severidad,
      estado: i.estado,
      detectado: formatearFecha(i.detectadoEn),
    })),
  }
}

/** Against the gateway; a network error arrives already translated by the interceptor (message and traceId). */
export function puertoFichaDeServicioHttp(): PuertoFichaDeServicio {
  // Optional: the screen mounts the drawer closed, and a host without a gateway (demo, isolated tests) must still
  // render the list; asking for a card there is the one thing that fails, with an actionable message.
  const http = inject(HttpClient, { optional: true })
  const gateway = inject(GATEWAY, { optional: true })
  return {
    obtener: async (id) => {
      if (!http || !gateway) throw Object.assign(new Error('sin gateway'), { mensaje: 'La ficha de los servicios solo está disponible conectada al servidor. Abrí el backoffice contra el entorno real.' })
      return fichaDesdeContrato(await firstValueFrom(http.get<FichaDeServicio>(`${gateway}/indicadores/operacion/servicios/${encodeURIComponent(id)}`)))
    },
  }
}

/**
 * Resolved here and not in `proveedor-fuentes.ts` (shared with other lanes): the card has a single real source. In the
 * demo configuration there is no gateway, so the drawer shows its actionable error instead of an invented card.
 */
export const PUERTO_FICHA_DE_SERVICIO = new InjectionToken<PuertoFichaDeServicio>('aportaya.sistemas.puertoFichaDeServicio', {
  providedIn: 'root',
  factory: puertoFichaDeServicioHttp,
})
