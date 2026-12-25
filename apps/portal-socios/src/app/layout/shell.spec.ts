import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { describe, expect, it, vi } from 'vitest'
import { configurar, estabilizar, fallar, pedido } from '../../../pruebas/entorno'
import { billetera } from '../../../pruebas/doble/nucleo'
import { conRol, misSocios } from '../../../pruebas/doble/publicidad'
import { SOCIO_A } from '../../../pruebas/doble/comunes'
import { Sesion } from '../nucleo/sesion'
import { Shell } from './shell'

async function montar() {
  const ctrl = configurar()
  const f = TestBed.createComponent(Shell)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const textosDelMenu = (el: HTMLElement) => [...el.querySelectorAll('ap-menu-lateral a')].map((a) => a.textContent?.trim())

describe('Shell del portal · menú lateral fijo y negocio activo', () => {
  it('cargando → esqueleto con nombre accesible', async () => {
    const { el } = await montar()
    expect(el.querySelector('ap-esqueleto')).not.toBeNull()
  })

  it('ADMIN con retiros habilitados ve todas las secciones, cada una con ícono, y no hay «Inicio»', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.uno)
    await estabilizar()
    pedido(ctrl, 'GET', `/billeteras-de-socio/${SOCIO_A}`).flush(billetera.ok)
    await estabilizar()
    expect(textosDelMenu(el)).toEqual(['Analítica y sentimiento', 'Ventas', 'Productos', 'Importar catálogo', 'Billetera', 'Retirar', 'Reseñas', 'Sugerencias', 'Chats con clientes', 'Perfil del negocio', 'Sucursales', 'Usuarios'])
    expect([...el.querySelectorAll('ap-menu-lateral a')].every((a) => a.querySelector('ap-icono'))).toBe(true)
    expect(el.textContent).not.toContain('Inicio')
    // Fijo: no hay botones de plegar en el menú.
    expect(el.querySelectorAll('ap-menu-lateral button')).toHaveLength(0)
  })

  it('ADMIN con retirosHabilitados = false no ve «Retirar»', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.uno)
    await estabilizar()
    pedido(ctrl, 'GET', `/billeteras-de-socio/${SOCIO_A}`).flush(billetera.deshabilitada)
    await estabilizar()
    expect(textosDelMenu(el)).not.toContain('Retirar')
  })

  it('VENTAS no ve Usuarios ni Retirar (y no se pide la billetera para decidirlo)', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('VENTAS'))
    await estabilizar()
    ctrl.expectNone((r) => r.url.includes('/billeteras-de-socio/'))
    const menu = textosDelMenu(el)
    expect(menu).not.toContain('Usuarios')
    expect(menu).not.toContain('Retirar')
    expect(menu).toContain('Productos')
  })

  it('ATENCIÓN no ve Billetera, Productos, Importar ni Ventas', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('ATENCION'))
    await estabilizar()
    expect(textosDelMenu(el)).toEqual(['Analítica y sentimiento', 'Reseñas', 'Sugerencias', 'Chats con clientes', 'Perfil del negocio'])
  })

  it('con dos negocios pide elegir antes de mostrar nada, y el selector tiene etiqueta', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.dos)
    await estabilizar()
    expect(el.textContent).toContain('¿Con qué negocio vas a trabajar?')
    const select = el.querySelector<HTMLSelectElement>('#selector-de-socio')!
    expect(el.querySelector('label[for="selector-de-socio"]')?.textContent).toBe('Negocio')
    ;[...el.querySelectorAll<HTMLButtonElement>('ap-eleccion-de-socio button')][1]!.click()
    await estabilizar()
    expect(el.textContent).not.toContain('¿Con qué negocio vas a trabajar?')
    expect(select.isConnected).toBe(true)
    expect(textosDelMenu(el)).toEqual(['Analítica y sentimiento', 'Reseñas', 'Sugerencias', 'Chats con clientes', 'Perfil del negocio'])
  })

  it('sin negocios, el vacío orienta (qué hacer)', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.vacio)
    await estabilizar()
    expect(el.textContent).toContain('Todavía no representás a ningún negocio')
    expect(el.textContent).toContain('abrí el enlace del correo')
  })

  it('si la sesión se corta estando adentro (venció o le quitaron el acceso), va al ingreso', async () => {
    const { ctrl } = await montar()
    const ir = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true)
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.dos)
    await estabilizar()
    TestBed.inject(Sesion).terminar()
    await estabilizar()
    expect(ir).toHaveBeenCalledWith('/ingreso')
  })

  it('con error, mensaje accionable y reintento', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', '/socios/mios'), 503, {})
    await estabilizar()
    expect(el.textContent).toContain('no está disponible en este momento')
    ;[...el.querySelectorAll('button')].find((b) => b.textContent?.includes('Volver a intentar'))!.click()
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.uno)
  })
})
