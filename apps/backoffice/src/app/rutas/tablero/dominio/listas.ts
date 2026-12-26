import { MENU, type Credenciales, type Pantalla } from '../../../nucleo/menu'
import { cumple, hojas } from '../../../nucleo/navegacion'

/** La pantalla con el detalle de un indicador. */
export type Lista = { ruta: string; texto: string }

/**
 * Dónde está la lista de cada indicador; si hay varias, en orden de preferencia. Un indicador que no está acá no tiene
 * todavía una lista propia, y no se ofrece una parecida: llevaría a otra cosa que el número.
 */
const LISTAS: Readonly<Record<string, readonly string[]>> = {
  SALDO_CARGADO: ['/operacion/recargas'],
  DINERO_EN_CUSTODIA: ['/operacion/custodia'],
  COBERTURA_DE_CUSTODIA: ['/operacion/custodia'],
  ENTREGADO_A_PARTICIPANTES: ['/operacion/desembolsos'],
  TIEMPO_TURNO_DESEMBOLSO: ['/operacion/desembolsos'],
  ENTREGAS_PENDIENTES: ['/operacion/entregas', '/operacion/desembolsos'],
  GRUPOS_NUEVOS: ['/grupos'],
  GRUPOS_COMPLETOS: ['/grupos'],
  DIAS_LLENADO_GRUPO: ['/grupos'],
  VOLUMEN_COMPROMETIDO: ['/grupos'],
  SOLICITUDES_TOTALES: ['/sistemas/servicios'],
  SOLICITUDES_EXITOSAS: ['/sistemas/servicios'],
  SOLICITUDES_FALLIDAS_4XX: ['/sistemas/servicios'],
  SOLICITUDES_FALLIDAS_5XX: ['/sistemas/servicios'],
  TASA_ERROR: ['/sistemas/servicios'],
  LATENCIA_P50: ['/sistemas/servicios'],
  LATENCIA_P95: ['/sistemas/servicios'],
  LATENCIA_P99: ['/sistemas/servicios'],
}

export const CON_LISTA = Object.keys(LISTAS)

const PANTALLAS: ReadonlyMap<string, Pantalla> = new Map(
  MENU.flatMap((g) => g.entradas).flatMap((e) => e.pantallas ?? []).flatMap(hojas).map((p) => [p.ruta, p]),
)

/**
 * La lista que ESTA sesión puede abrir. El permiso es el del menú, que una prueba compara con las guardias reales de cada
 * ruta; el tablero no guarda una copia. Ver el número no da permiso para ver la lista: sin él, no hay enlace.
 */
export function listaDe(codigo: string, sesion: Credenciales): Lista | undefined {
  const pantalla = (LISTAS[codigo] ?? []).map((ruta) => PANTALLAS.get(ruta)).find((p) => p && cumple(p.requiere, sesion))
  return pantalla && { ruta: pantalla.ruta, texto: pantalla.texto }
}
