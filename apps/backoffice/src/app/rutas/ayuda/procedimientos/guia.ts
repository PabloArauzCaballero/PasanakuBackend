import { MENU, type Pantalla } from '../../../nucleo/menu'
import { hojas } from '../../../nucleo/navegacion'
import { modulosExplicaciones, resolverExplicacion, type ExplicacionDeModulo } from '../../../nucleo/explicaciones'

/** One procedure of a view: what it is for (business) and how it works (systems), written once. */
export type ProcedimientoDeVista = {
  readonly id: string
  readonly titulo: string
  readonly rutas: readonly string[]
  readonly negocio: string
  readonly sistemas: string
}

/** One module of the guide: its own text once, then each of its views once. */
export type ProcedimientoDeModulo = {
  readonly id: string
  readonly titulo: string
  readonly negocio: string
  readonly sistemas: string
  readonly vistas: readonly ProcedimientoDeVista[]
}

/** Path of the single procedures guide. Every screen links here with a fragment. */
export const RUTA_DE_LA_GUIA = '/ayuda/procedimientos'

const slug = (texto: string): string =>
  'proc-' +
  texto
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '')

/** Menu labels by route, so a view is named in the guide as it is named in the menu. */
const TITULOS_DEL_MENU: ReadonlyMap<string, string> = new Map(
  MENU.flatMap((g) => g.entradas)
    .flatMap((e) => e.pantallas ?? [])
    .flatMap((p: Pantalla) => hojas(p))
    .map((p) => [p.ruta, p.texto] as const),
)

/** Fallback name from the route itself: «/operacion/billetera/[cuentaId]» → «Billetera · ficha». */
function tituloDeRuta(patron: string): string {
  const delMenu = TITULOS_DEL_MENU.get(patron)
  if (delMenu) return delMenu
  const segmentos = patron.split('/').filter(Boolean)
  const conParametro = segmentos.some((s) => s.startsWith('['))
  const ultimo = [...segmentos].reverse().find((s) => !s.startsWith('[')) ?? patron
  const base = TITULOS_DEL_MENU.get('/' + segmentos.filter((s) => !s.startsWith('[')).join('/'))
  const nombre = base ?? ultimo.replace(/-/g, ' ').replace(/^./, (c) => c.toUpperCase())
  return conParametro ? `${nombre} · ficha` : nombre
}

/** Views of a module, merging routes that share the exact same text and dropping text equal to the module's. */
function vistasDe(modulo: ExplicacionDeModulo): ProcedimientoDeVista[] {
  const porTexto = new Map<string, { id: string; titulo: string; rutas: string[]; negocio: string; sistemas: string }>()
  for (const [patron, vista] of Object.entries(modulo.vistas)) {
    const negocio = vista.negocio === modulo.negocio ? '' : vista.negocio
    const sistemas = vista.sistemas === modulo.sistemas ? '' : vista.sistemas
    if (!negocio && !sistemas) continue
    const clave = `${negocio}\u0000${sistemas}`
    const previa = porTexto.get(clave)
    if (previa) previa.rutas.push(patron)
    else porTexto.set(clave, { id: slug(patron), titulo: tituloDeRuta(patron), rutas: [patron], negocio, sistemas })
  }
  return [...porTexto.values()]
}

/** The whole guide, one entry per module in the navigation order of the explanations catalog. */
export function guiaDeProcedimientos(modulos: readonly ExplicacionDeModulo[] = modulosExplicaciones): ProcedimientoDeModulo[] {
  return modulos.map((m) => ({ id: slug('modulo-' + m.modulo), titulo: m.modulo, negocio: m.negocio, sistemas: m.sistemas, vistas: vistasDe(m) }))
}

/**
 * The guide fragment for a screen URL: its view section when the view has its own text, else its module section.
 * Null when no module explains that URL, so the screen shows no link instead of a link to nowhere.
 */
export function anclaDeProcedimiento(url: string, guia: readonly ProcedimientoDeModulo[] = GUIA): string | null {
  if (url.split(/[?#]/)[0]!.startsWith(RUTA_DE_LA_GUIA)) return null
  const resuelta = resolverExplicacion(url.split('#')[0]!)
  if (!resuelta) return null
  const modulo = guia.find((m) => m.titulo === resuelta.modulo.modulo)
  if (!modulo) return null
  const patron = resuelta.vista ? Object.entries(resuelta.modulo.vistas).find(([, v]) => v === resuelta.vista)?.[0] : undefined
  const vista = patron ? modulo.vistas.find((v) => v.rutas.includes(patron)) : undefined
  return (vista ?? modulo).id
}

/** Built once: the catalog is static. */
export const GUIA: readonly ProcedimientoDeModulo[] = guiaDeProcedimientos()
