import type { ExpedienteDeSocio, Faltante } from './tipos'

/** Los siete pasos del alta (E7), en orden. El avance lo guarda el servidor: acá solo se lee. */
export const PASOS = ['datos', 'documentos', 'personas', 'cuenta', 'decision', 'paquete', 'accesos'] as const
export type Paso = (typeof PASOS)[number]
export type EstadoDePaso = 'hecho' | 'pendiente' | 'bloqueado' | 'detenido'
export type PasoDelAlta = { paso: Paso; estado: EstadoDePaso; faltan: number }

/** Qué requisito se resuelve en qué paso: la lista de faltantes manda, no lo que la pantalla crea. */
const PASO_DE: Readonly<Record<Faltante, Paso>> = {
  DOCUMENTO_NIT: 'documentos',
  DOCUMENTO_MATRICULA_SEPREC: 'documentos',
  DOCUMENTO_PODER_REPRESENTANTE: 'documentos',
  REPRESENTANTE_LEGAL: 'personas',
  KYC_REPRESENTANTE: 'personas',
  BENEFICIARIOS_FINALES: 'personas',
  CUENTA_BANCARIA_VERIFICADA: 'cuenta',
  CRIBADO: 'cuenta',
  CRIBADO_BENEFICIARIOS: 'cuenta',
  COINCIDENCIA_SIN_RESOLVER: 'cuenta',
  COINCIDENCIA_CONFIRMADA: 'cuenta',
}

export const faltantesDe = (e: ExpedienteDeSocio, paso: Paso): Faltante[] => e.faltantes.filter((f) => PASO_DE[f] === paso)
export const esPaso = (v: string | undefined): v is Paso => !!v && (PASOS as readonly string[]).includes(v)

export function pasosDe(e: ExpedienteDeSocio): PasoDelAlta[] {
  const aprobado = e.estado === 'APROBADO'
  const conPaquete = !!e.paquete
  return PASOS.map((paso) => {
    const faltan = faltantesDe(e, paso).length
    const estado = ((): EstadoDePaso => {
      switch (paso) {
        case 'datos':
          return 'hecho'
        case 'decision':
          return aprobado ? 'hecho' : e.estado === 'RECHAZADO' ? 'detenido' : 'pendiente'
        case 'paquete':
          return conPaquete ? 'hecho' : aprobado ? 'pendiente' : 'bloqueado'
        case 'accesos':
          return (e.usuariosActivos ?? 0) > 0 ? 'hecho' : conPaquete ? 'pendiente' : 'bloqueado'
        default:
          return faltan === 0 ? 'hecho' : 'pendiente'
      }
    })()
    return { paso, estado, faltan }
  })
}

/** Dónde retomar: lo dice el servidor (`pasoActual`); terminado, los accesos; rechazado, la decisión con su motivo. */
export function pasoParaRetomar(e: ExpedienteDeSocio): Paso {
  const p = (e.pasoActual ?? '').toLowerCase()
  if (esPaso(p)) return p
  if (e.pasoActual === 'RECHAZADO') return 'decision'
  return pasosDe(e).find((x) => x.estado === 'pendiente')?.paso ?? 'accesos'
}
