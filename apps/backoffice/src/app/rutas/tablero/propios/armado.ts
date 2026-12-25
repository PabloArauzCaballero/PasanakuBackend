import type { AreaDeTablero, FormaDeTarjeta, GranularidadDeTablero, IndicadorDisponible, Tablero } from 'clientes/angular/auditoria'
import { ESPERADOS_COMERCIAL, ESPERADOS_FINANCIERO, ESPERADOS_SISTEMAS } from '../dominio/catalogo-de-tableros'
import type { Granularidad, Tarjeta } from '../dominio/indicadores'

/** Los valores del contrato, como texto: no hace falta traer los enumerados generados. */
export type Forma = `${FormaDeTarjeta}`
export type Area = `${AreaDeTablero}`
export type Cada = `${GranularidadDeTablero}`

/** CU-240 · lo que la persona está armando. Puro: el orden de `tarjetas` es el de la pantalla. */
export type Borrador = { nombre: string; granularidad: Cada; tarjetas: readonly { codigo: string; forma: Forma }[] }

/** Los del contrato (`EntradaTableroNuevo`). */
export const LARGO_DEL_NOMBRE = 60
export const TARJETAS_POR_TABLERO = 24

export const FORMAS: readonly { valor: Forma; texto: string }[] = [
  { valor: 'CIFRA', texto: 'Solo la cifra' },
  { valor: 'LINEA', texto: 'Cifra y línea' },
  { valor: 'BARRAS', texto: 'Cifra y barras' },
  { valor: 'TABLA', texto: 'Cifra y tabla' },
]

export const AREAS: Readonly<Record<Area, string>> = { FINANCIERO: 'Área financiera', COMERCIAL: 'Área comercial', SISTEMAS: 'Sistemas' }

export const GRANULARIDAD: Readonly<Record<Cada, Granularidad>> = { DIA: 'dia', MES: 'mes', ANIO: 'anio' }

const CONOCIDOS = new Map([...ESPERADOS_FINANCIERO, ...ESPERADOS_COMERCIAL, ...ESPERADOS_SISTEMAS].map((e) => [e.codigo, e]))

/** «Saldo cargado». Uno sin nombre todavía se lee por su código, nunca se esconde. */
export function nombreDe(codigo: string): string {
  const conocido = CONOCIDOS.get(codigo)?.nombre
  if (conocido) return conocido
  const palabras = codigo.replaceAll('_', ' ').toLowerCase()
  return palabras.charAt(0).toUpperCase() + palabras.slice(1)
}

export const grupoDe = (codigo: string): string => CONOCIDOS.get(codigo)?.grupo ?? 'Otros'

/** Lo guardado, para seguir armándolo. */
export function borradorDe(t: Tablero): Borrador {
  return { nombre: t.nombre, granularidad: t.granularidad, tarjetas: t.tarjetas.map(({ codigo, forma }) => ({ codigo, forma })) }
}

export function agregar(b: Borrador, codigo: string): Borrador {
  if (b.tarjetas.length >= TARJETAS_POR_TABLERO || b.tarjetas.some((t) => t.codigo === codigo)) return b
  return { ...b, tarjetas: [...b.tarjetas, { codigo, forma: 'LINEA' }] }
}

export function quitar(b: Borrador, codigo: string): Borrador {
  return { ...b, tarjetas: b.tarjetas.filter((t) => t.codigo !== codigo) }
}

/** `pasos` -1 sube, 1 baja. En la punta no hace nada. */
export function mover(b: Borrador, codigo: string, pasos: -1 | 1): Borrador {
  const desde = b.tarjetas.findIndex((t) => t.codigo === codigo)
  const hasta = desde + pasos
  if (desde < 0 || hasta < 0 || hasta >= b.tarjetas.length) return b
  const tarjetas = [...b.tarjetas]
  tarjetas.splice(hasta, 0, ...tarjetas.splice(desde, 1))
  return { ...b, tarjetas }
}

export function conForma(b: Borrador, codigo: string, forma: Forma): Borrador {
  return { ...b, tarjetas: b.tarjetas.map((t) => (t.codigo === codigo ? { ...t, forma } : t)) }
}

export function faltas(b: Borrador): { nombre?: string; tarjetas?: string } {
  const nombre = b.nombre.trim()
  return {
    ...(nombre === '' ? { nombre: 'Ponele un nombre al tablero.' } : nombre.length > LARGO_DEL_NOMBRE ? { nombre: `Usá hasta ${LARGO_DEL_NOMBRE} letras.` } : {}),
    ...(b.tarjetas.length === 0 ? { tarjetas: 'Agregá al menos un indicador.' } : {}),
  }
}

/** Qué indicadores de este tablero NO ve cada área. Se muestra antes de compartir. */
export function noLosVe(area: Area, tablero: Tablero, disponibles: readonly IndicadorDisponible[]): string[] {
  const areasDe = new Map(disponibles.map((d) => [d.codigo, d.areas]))
  return tablero.tarjetas.filter((t) => !areasDe.get(t.codigo)?.some((a) => a === area)).map((t) => nombreDe(t.codigo))
}

/** Las tarjetas en el orden y con la forma que se eligió. Lo que quien mira no puede ver queda en su lugar, sin valor. */
export function comoSeArmo(tablero: Tablero, calculadas: readonly Tarjeta[], grupo: string): Tarjeta[] {
  return tablero.tarjetas.flatMap((t): Tarjeta[] => {
    if (t.sinPermiso) return [{ codigo: t.codigo, nombre: nombreDe(t.codigo), grupo, estado: 'sinPermiso' }]
    return calculadas.filter((c) => c.codigo === t.codigo).map((c) => ({ ...c, forma: t.forma }))
  })
}
