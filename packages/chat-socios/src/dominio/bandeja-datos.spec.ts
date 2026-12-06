import { ApplicationRef } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import type { Escenario } from '../doble/backend-doble'
import { uuid } from '../doble/datos-sinteticos'
import { proveerDoble } from '../doble/proveer-doble'
import { BandejaDatos } from './bandeja-datos'

async function montar(escenario: Escenario = 'correcto') {
  const doble = proveerDoble(escenario)
  TestBed.configureTestingModule({ providers: [...doble.proveedores, BandejaDatos] })
  const datos = TestBed.inject(BandejaDatos)
  const estable = () => TestBed.inject(ApplicationRef).whenStable()
  await estable()
  return { doble, datos, estable }
}

describe('BandejaDatos · contra el doble de L1', () => {
  it('correcto · carga carpetas ordenadas y la bandeja completa', async () => {
    const { datos } = await montar()
    expect(datos.carpetasOrdenadas().map((c) => c.nombre)).toEqual(['Pedidos', 'Reclamos', 'Mayoristas'])
    expect(datos.conversaciones()).toHaveLength(4)
    expect(datos.noLeidosTotales()).toBe(3)
  })

  it('correcto · filtrar por carpeta y por «sin carpeta» manda el parámetro del contrato', async () => {
    const { datos, doble, estable } = await montar()
    datos.filtro.set({ tipo: 'CARPETA', carpetaId: uuid('ca', 1) })
    await estable()
    expect(datos.conversaciones()).toHaveLength(1)
    datos.filtro.set({ tipo: 'SIN_CARPETA' })
    datos.soloNoLeidas.set(true)
    await estable()
    expect(doble.backend.llamadas.at(-1)).toBe('GET /socios/00000000-0000-4000-8000-00000000500c/bandeja?limite=50&carpeta=SIN_CARPETA&soloNoLeidas=true')
    expect(datos.conversaciones()).toHaveLength(0)
  })

  it('límite · bandeja vacía: sin conversaciones ni carpetas, y sin permiso en falso', async () => {
    const { datos } = await montar('vacia')
    expect(datos.conversaciones()).toEqual([])
    expect(datos.carpetasOrdenadas()).toEqual([])
    expect(datos.sinPermiso()).toBe(false)
  })

  it('límite · con 30 carpetas la bandeja queda en el tope y crear devuelve AP-CU155-02', async () => {
    const { datos } = await montar('tope')
    expect(datos.enElTope()).toBe(true)
    const r = await datos.crearCarpeta('Una más')
    expect(r).toEqual({ ok: false, codigo: 'AP-CU155-02', mensaje: 'Llegaste al máximo de 30 carpetas. Borrá una que no uses para crear otra.' })
  })

  it('inválido · miembro VENTAS: el 404 del servidor se lee como sin permiso', async () => {
    const { datos } = await montar('ventas')
    expect(datos.sinPermiso()).toBe(true)
    expect(datos.conversaciones()).toEqual([])
  })

  it('inválido · red caída: error que no es sin permiso', async () => {
    const { datos } = await montar('caida')
    expect(datos.bandeja.error()).toBeTruthy()
    expect(datos.sinPermiso()).toBe(false)
  })

  it('inválido · nombre repetido devuelve AP-CU155-01 con mensaje accionable', async () => {
    const { datos } = await montar()
    const r = await datos.crearCarpeta('pedidos ')
    expect(r.ok).toBe(false)
    expect(r.ok === false && r.codigo).toBe('AP-CU155-01')
  })

  it('crear, renombrar, mover y borrar vuelven a leer del servidor', async () => {
    const { datos, estable } = await montar()
    const creada = await datos.crearCarpeta('Entregas')
    expect(creada.ok).toBe(true)
    const id = creada.ok ? creada.valor.carpetaId : ''
    await datos.renombrarCarpeta(id, 'Envíos')
    await datos.mover(uuid('c0', 3), id)
    await estable()
    expect(datos.carpetasOrdenadas().map((c) => c.nombre)).toContain('Envíos')
    datos.filtro.set({ tipo: 'CARPETA', carpetaId: id })
    await estable()
    expect(datos.conversaciones().map((c) => c.conversacionId)).toEqual([uuid('c0', 3)])
    await datos.borrarCarpeta(id)
    await estable()
    expect(datos.filtro()).toEqual({ tipo: 'TODAS' })
    expect(datos.carpetasOrdenadas().map((c) => c.nombre)).not.toContain('Envíos')
  })

  it('mover a «sin carpeta» manda el cuerpo sin carpetaId (contrato EntradaMoverACarpeta)', async () => {
    const { datos, doble } = await montar()
    const r = await datos.mover(uuid('c0', 1), null)
    expect(r.ok).toBe(true)
    expect(doble.backend.conversaciones[0]?.carpetaId).toBeUndefined()
  })
})
