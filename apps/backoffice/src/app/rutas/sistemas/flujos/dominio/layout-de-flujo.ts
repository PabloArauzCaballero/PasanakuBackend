import dagre from '@dagrejs/dagre'
import { FIN, type FlujoInfo, type NodoDeFlujo, type TipoDeArista } from './tipos'

export const ANCHO_NODO = 232
export const ALTO_NODO = 96
const ANCHO_FIN = 72
const ALTO_FIN = 40
const ALTO_ETIQUETA = 20
const ANCHO_MAX_ETIQUETA = 168
const MARGEN = 24

export type NodoPosicionado = {
  id: string
  /** Null for the terminal FIN node. */
  paso: NodoDeFlujo | null
  x: number
  y: number
  ancho: number
  alto: number
}

/** Several transitions between the same two nodes and of the same kind are drawn as one edge. */
export type AristaPosicionada = {
  id: string
  de: string
  a: string
  tipo: TipoDeArista
  etiqueta: string
  detalle: string[]
  camino: string
  etiquetaX: number
  etiquetaY: number
}

export type LayoutDeFlujo = { ancho: number; alto: number; nodos: NodoPosicionado[]; aristas: AristaPosicionada[] }

type Grupo = { de: string; a: string; tipo: TipoDeArista; etiquetas: string[] }

const PLURAL: Record<TipoDeArista, string> = { exito: 'salidas de éxito', condicion: 'condiciones', error: 'errores' }

function agrupar(flujo: FlujoInfo): Grupo[] {
  const grupos = new Map<string, Grupo>()
  for (const a of flujo.aristas) {
    const clave = `${a.de}|${a.a}|${a.tipo}`
    const g = grupos.get(clave) ?? { de: a.de, a: a.a, tipo: a.tipo, etiquetas: [] }
    g.etiquetas.push(a.http ? `${a.etiqueta} (HTTP ${a.http})` : a.etiqueta)
    grupos.set(clave, g)
  }
  return [...grupos.values()]
}

function etiquetaCorta(g: Grupo): string {
  if (g.etiquetas.length > 1) return `${g.etiquetas.length} ${PLURAL[g.tipo]}`
  // An error label is "AP-CUxx-yy · meaning": the code alone fits on the edge; the meaning goes to the detail.
  const unica = g.etiquetas[0] ?? ''
  return g.tipo === 'error' ? (unica.split(' · ')[0] ?? unica) : unica
}

function camino(puntos: readonly { x: number; y: number }[]): string {
  return puntos.map((p, i) => `${i === 0 ? 'M' : 'L'} ${Math.round(p.x)} ${Math.round(p.y)}`).join(' ')
}

/** Top-to-bottom layered layout of the flow (dagre). Pure: same flow, same positions. */
export function calcularLayout(flujo: FlujoInfo): LayoutDeFlujo {
  const g = new dagre.graphlib.Graph({ multigraph: true })
  g.setGraph({ rankdir: 'TB', nodesep: 48, ranksep: 72, edgesep: 24, marginx: MARGEN, marginy: MARGEN })
  g.setDefaultEdgeLabel(() => ({}))
  for (const n of flujo.nodos) g.setNode(n.id, { width: ANCHO_NODO, height: ALTO_NODO })
  const grupos = agrupar(flujo)
  if (grupos.some((a) => a.a === FIN)) g.setNode(FIN, { width: ANCHO_FIN, height: ALTO_FIN })
  grupos.forEach((a, i) => {
    const texto = etiquetaCorta(a)
    const ancho = Math.min(ANCHO_MAX_ETIQUETA, 16 + texto.length * 6)
    g.setEdge(a.de, a.a, { width: ancho, height: ALTO_ETIQUETA, labelpos: 'c' }, `e${i}`)
  })
  dagre.layout(g)

  const porId = new Map(flujo.nodos.map((n) => [n.id, n]))
  const nodos: NodoPosicionado[] = g.nodes().map((id) => {
    const n = g.node(id)
    return { id, paso: porId.get(id) ?? null, x: (n.x ?? 0) - n.width / 2, y: (n.y ?? 0) - n.height / 2, ancho: n.width, alto: n.height }
  })
  // Reading order (top to bottom, then left to right) is also the keyboard order.
  nodos.sort((p, q) => p.y - q.y || p.x - q.x)

  const aristas: AristaPosicionada[] = grupos.map((a, i) => {
    const e = g.edge(a.de, a.a, `e${i}`)
    const puntos = e.points ?? []
    return {
      id: `e${i}`,
      de: a.de,
      a: a.a,
      tipo: a.tipo,
      etiqueta: etiquetaCorta(a),
      detalle: a.etiquetas,
      camino: camino(puntos),
      etiquetaX: e.x ?? puntos[0]?.x ?? 0,
      etiquetaY: e.y ?? puntos[0]?.y ?? 0,
    }
  })
  const grafo = g.graph()
  return { ancho: Math.ceil(grafo.width ?? 0), alto: Math.ceil(grafo.height ?? 0), nodos, aristas }
}
