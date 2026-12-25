import { describe, expect, it } from 'vitest'
import type { ExplicacionDeModulo } from '../../../nucleo/explicaciones'
import { CATALOGO_DE_TUTORIALES } from '../catalogo/catalogo'
import { GUIA, anclaDeProcedimiento, guiaDeProcedimientos } from './guia'

describe('Guía de procedimientos · modelo', () => {
  it('correcto: un módulo por explicación, con ids únicos en toda la guía', () => {
    const ids = guiaDeProcedimientos(undefined, CATALOGO_DE_TUTORIALES).flatMap((m) => [m.id, ...m.pasoAPaso.map((p) => p.id), ...m.vistas.map((v) => v.id)])
    expect(GUIA.length).toBeGreaterThan(0)
    expect(new Set(ids).size).toBe(ids.length)
    expect(ids.every((id) => /^proc-[a-z0-9-]+$/.test(id))).toBe(true)
  })

  it('correcto: cada tutorial del catálogo aparece una sola vez, con todos sus pasos, en el módulo de su ruta', () => {
    const todos = guiaDeProcedimientos(undefined, CATALOGO_DE_TUTORIALES).flatMap((m) => m.pasoAPaso.map((p) => ({ modulo: m.titulo, ...p })))
    expect(todos.map((p) => p.titulo).sort()).toEqual(CATALOGO_DE_TUTORIALES.map((t) => t.titulo).sort())
    const billetera = todos.find((p) => p.id === 'proc-tutorial-operacion-billetera')!
    expect(billetera.modulo).toBe('Operación')
    expect(billetera.pasos).toHaveLength(CATALOGO_DE_TUTORIALES.find((t) => t.id === 'operacion-billetera')!.pasos.length)
  })

  it('inválido: un tutorial sin ruta o con una ruta que ningún módulo explica no se inventa un lugar', () => {
    const [base] = CATALOGO_DE_TUTORIALES
    const sinLugar = [{ ...base!, id: 'sin-ruta', ruta: undefined }, { ...base!, id: 'ruta-ajena', ruta: '/no-existe' }]
    expect(guiaDeProcedimientos(undefined, sinLugar).flatMap((m) => m.pasoAPaso)).toEqual([])
  })

  it('correcto: ningún texto se repite dentro de la guía', () => {
    const textos = GUIA.flatMap((m) => [m.negocio, m.sistemas, ...m.vistas.flatMap((v) => [v.negocio, v.sistemas])]).filter(Boolean)
    expect(new Set(textos).size).toBe(textos.length)
  })

  it('correcto: la URL de una ficha lleva a la sección de su vista', () => {
    const ancla = anclaDeProcedimiento('/operacion/billetera/cta-123?pestana=movimientos')
    const operacion = GUIA.find((m) => m.titulo === 'Operación')!
    expect(operacion.vistas.find((v) => v.id === ancla)?.rutas).toContain('/operacion/billetera/[cuentaId]')
  })

  it('límite: una subruta sin vista propia lleva a la sección más cercana de su módulo (la raíz)', () => {
    const ancla = anclaDeProcedimiento('/configuracion/ruta-que-no-tiene-vista')
    const configuracion = GUIA.find((m) => m.titulo === 'Configuración')!
    expect(configuracion.vistas.find((v) => v.id === ancla)?.rutas).toContain('/configuracion')
  })

  it('límite: si la vista no tiene texto propio, el ancla es la sección del módulo', () => {
    const vacia = GUIA.map((m) => (m.titulo === 'Configuración' ? { ...m, vistas: [] } : m))
    expect(anclaDeProcedimiento('/configuracion/tarifario', vacia)).toBe('proc-modulo-configuracion')
  })

  it('límite: rutas con el mismo texto se juntan en una sola entrada y el texto igual al del módulo no se repite', () => {
    const modulo: ExplicacionDeModulo = {
      modulo: 'Prueba', prefijos: ['/p'], negocio: 'N', sistemas: 'S',
      vistas: { '/p/a': { negocio: 'X', sistemas: 'Y' }, '/p/b': { negocio: 'X', sistemas: 'Y' }, '/p/c': { negocio: 'N', sistemas: 'S' } },
    }
    const [m] = guiaDeProcedimientos([modulo])
    expect(m!.vistas).toHaveLength(1)
    expect(m!.vistas[0]!.rutas).toEqual(['/p/a', '/p/b'])
  })

  it('inválido: una URL que ningún módulo explica no da ancla, y la guía no se enlaza a sí misma', () => {
    expect(anclaDeProcedimiento('/no-existe/en/el/backoffice')).toBeNull()
    expect(anclaDeProcedimiento('/ayuda/procedimientos#proc-operacion')).toBeNull()
  })
})
