import { describe, expect, it } from 'vitest'
import { ALTO_NODO, ANCHO_NODO, calcularLayout } from './layout-de-flujo'
import { FIN, type FlujoInfo, type NodoDeFlujo } from './tipos'

function paso(id: string, operacion: string | null): NodoDeFlujo {
  return {
    id, actor: 'SISTEMA', servicio: 'entregas', operacion, operacionId: operacion ? `entregas-${operacion}` : null,
    disparador: operacion ? null : 'evento', componente: operacion ? null : 'Consumidor', precondicion: 'ninguna', hallazgo: null,
  }
}

const FLUJO: FlujoInfo = {
  id: 'prueba', nombre: 'Prueba', objetivo: 'x', dinero: false, cus: [], huecos: [], hallazgos: [],
  casos: { validos: 1, limite: 1, invalidos: 1 },
  nodos: [paso('a', 'fondearPozo'), paso('b', null), paso('c', 'autorizarEntrega')],
  aristas: [
    { de: 'a', a: 'b', tipo: 'exito', etiqueta: 'éxito', http: null },
    { de: 'a', a: 'c', tipo: 'condicion', etiqueta: 'pozo incompleto', http: null },
    { de: 'a', a: FIN, tipo: 'error', etiqueta: 'AP-CU22-06 · aportes no responde', http: 422 },
    { de: 'a', a: FIN, tipo: 'error', etiqueta: 'AP-CU22-07 · otro grupo', http: 422 },
    { de: 'b', a: FIN, tipo: 'exito', etiqueta: 'éxito', http: null },
    { de: 'c', a: FIN, tipo: 'exito', etiqueta: 'éxito', http: null },
  ],
}

describe('calcularLayout', () => {
  it('ubica cada paso y un único FIN, con el tamaño de nodo fijo', () => {
    const l = calcularLayout(FLUJO)
    expect(l.nodos.map((n) => n.id).sort()).toEqual([FIN, 'a', 'b', 'c'].sort())
    const a = l.nodos.find((n) => n.id === 'a')!
    expect([a.ancho, a.alto]).toEqual([ANCHO_NODO, ALTO_NODO])
    expect(l.nodos.find((n) => n.id === FIN)!.paso).toBeNull()
  })

  it('el primer paso queda arriba y las bifurcaciones debajo, en orden de lectura', () => {
    const l = calcularLayout(FLUJO)
    expect(l.nodos[0].id).toBe('a')
    expect(l.nodos[l.nodos.length - 1].id).toBe(FIN)
    const yb = l.nodos.find((n) => n.id === 'b')!.y
    expect(l.nodos.find((n) => n.id === 'c')!.y).toBe(yb)
  })

  it('dos errores hacia el mismo destino se dibujan como una arista con su detalle', () => {
    const errores = calcularLayout(FLUJO).aristas.filter((a) => a.tipo === 'error')
    expect(errores).toHaveLength(1)
    expect(errores[0].etiqueta).toBe('2 errores')
    expect(errores[0].detalle).toEqual(['AP-CU22-06 · aportes no responde (HTTP 422)', 'AP-CU22-07 · otro grupo (HTTP 422)'])
  })

  it('un error solo muestra su código en la arista y cada arista tiene un camino SVG', () => {
    const uno = { ...FLUJO, aristas: FLUJO.aristas.filter((a) => a.etiqueta !== 'AP-CU22-07 · otro grupo') }
    const l = calcularLayout(uno)
    expect(l.aristas.find((a) => a.tipo === 'error')!.etiqueta).toBe('AP-CU22-06')
    expect(l.aristas.every((a) => a.camino.startsWith('M '))).toBe(true)
    expect(l.ancho).toBeGreaterThan(ANCHO_NODO)
  })

  it('es determinista: el mismo flujo da las mismas posiciones', () => {
    expect(calcularLayout(FLUJO)).toEqual(calcularLayout(FLUJO))
  })
})
