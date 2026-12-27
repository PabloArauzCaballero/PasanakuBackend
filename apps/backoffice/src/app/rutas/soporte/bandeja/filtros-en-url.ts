import type { ParamMap } from '@angular/router'
import type { Selector } from '@aportaya/ui/barra-de-filtros/barra-de-filtros'
import type { Consulta } from '../dominio/bandeja'
import type { Asignacion, Categoria, Estado, Prioridad } from '../dominio/cu161-tickets'
import { CATEGORIAS, ESTADOS, PRIORIDADES } from '../textos'

const VISTAS: readonly Asignacion[] = ['SIN_ASIGNAR', 'MIOS', 'TODOS']
const dentro = <T extends string>(lista: Readonly<Record<T, unknown>>, v: string | null): T | undefined => (v && v in lista ? (v as T) : undefined)

/** Los filtros viven en la URL (se puede compartir y volver atrás). Lo que no esté en la lista conocida se ignora. */
export function consultaDe(q: ParamMap): Consulta {
  return {
    asignacion: VISTAS.find((v) => v === q.get('vista')) ?? 'SIN_ASIGNAR',
    estado: dentro<Estado>(ESTADOS, q.get('estado')),
    prioridad: dentro<Prioridad>(PRIORIDADES, q.get('prioridad')),
    categoria: dentro<Categoria>(CATEGORIAS, q.get('categoria')),
    soloVencidos: q.get('plazo') === 'vencidos',
  }
}

export const hayFiltros = (c: Consulta): boolean => !!(c.estado || c.prioridad || c.categoria || c.soloVencidos)

const opciones = (r: Readonly<Record<string, { texto: string }>>) => Object.entries(r).map(([valor, { texto }]) => ({ valor, texto }))

export function selectoresDe(c: Consulta): readonly Selector[] {
  return [
    { nombre: 'estado', etiqueta: 'Estado', valor: c.estado ?? '', textoTodos: 'Sin cerrar', opciones: opciones(ESTADOS) },
    { nombre: 'prioridad', etiqueta: 'Prioridad', valor: c.prioridad ?? '', textoTodos: 'Todas', opciones: opciones(PRIORIDADES) },
    { nombre: 'categoria', etiqueta: 'Tema', valor: c.categoria ?? '', textoTodos: 'Todos', opciones: Object.entries(CATEGORIAS).map(([valor, texto]) => ({ valor, texto })) },
    { nombre: 'plazo', etiqueta: 'Plazo', valor: c.soloVencidos ? 'vencidos' : '', textoTodos: 'Todos', opciones: [{ valor: 'vencidos', texto: 'Vencidos' }] },
  ]
}
