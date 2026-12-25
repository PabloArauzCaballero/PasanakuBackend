import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { perfil } from '../../../../pruebas/doble/publicidad'
import type { Rol } from '../../nucleo/roles'
import { VistaDePerfil } from './vista-de-perfil'

const RUTA = `/socios/${SOCIO_A}/perfil`

async function montar(rol: Rol = 'ADMIN') {
  const ctrl = configurar({ providers: [socioFijo(rol)] })
  const f = TestBed.createComponent(VistaDePerfil)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const boton = (el: HTMLElement, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto))!
async function escribir(el: HTMLElement, etiqueta: string, valor: string) {
  const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.includes(etiqueta))!.getAttribute('for')!
  const campo = el.querySelector<HTMLInputElement | HTMLTextAreaElement>(`#${id}`)!
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await estabilizar()
}

describe('Perfil del negocio (CU-146)', () => {
  it('cargando → esqueleto', async () => {
    const { el } = await montar()
    expect(el.querySelector('ap-esqueleto')).not.toBeNull()
  })

  it('datos: los protegidos se leen con «Lo cambia Operaciones» y no tienen campo editable', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    expect(el.textContent).toContain('Lo cambia Operaciones')
    expect(el.querySelector('ap-seccion-clave-valor')?.textContent).toContain('Tienda Sintética Uno')
    const etiquetas = [...el.querySelectorAll('label')].map((l) => l.textContent?.trim())
    expect(etiquetas.some((t) => t?.includes('Razón social') || t?.includes('NIT'))).toBe(false)
  })

  it('VENTAS ve el perfil sin poder editarlo (campos deshabilitados, sin Guardar)', async () => {
    const { ctrl, el } = await montar('VENTAS')
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    expect(el.textContent).toContain('Solo una persona con rol Administración')
    expect(boton(el, 'Guardar cambios')).toBeUndefined()
    expect([...el.querySelectorAll('input')].every((i) => i.disabled)).toBe(true)
  })

  it('ADMIN guarda solo lo que cambió, con Idempotency-Key, y el botón se bloquea mientras envía', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    await escribir(el, 'Rubro', 'Hogar y cocina')
    boton(el, 'Guardar cambios').click()
    await estabilizar()
    const req = pedido(ctrl, 'PATCH', RUTA)
    expect(req.request.body).toEqual({ rubro: 'Hogar y cocina' })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(boton(el, 'Guardando').disabled || boton(el, 'Guardando').getAttribute('aria-disabled') === 'true').toBe(true)
    boton(el, 'Guardando').click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'PATCH' && r !== req.request)
    req.flush({ ...perfil.ok, rubro: 'Hogar y cocina' })
    await estabilizar()
    expect(el.textContent).toContain('Guardamos los cambios')
  })

  it('AP-CU146-01 vuelve al campo que nombra el servidor y lo escrito se conserva', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    await escribir(el, 'Rubro', 'Ferretería')
    boton(el, 'Guardar cambios').click()
    await estabilizar()
    fallar(pedido(ctrl, 'PATCH', RUTA), 422, error('AP-CU146-01', { campo: 'rubro' }))
    await estabilizar()
    const rubro = [...el.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Rubro'))!
    expect(rubro.textContent).toContain('Ese dato lo cambia Operaciones')
    expect(rubro.querySelector('input')!.getAttribute('aria-invalid')).toBe('true')
    expect(rubro.querySelector('input')!.value).toBe('Ferretería')
    expect(el.textContent).not.toContain('texto del servidor')
  })

  it('un correo inválido se marca en su campo sin llamar al servidor', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    await escribir(el, 'Correo de contacto', 'sin-arroba')
    boton(el, 'Guardar cambios').click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'PATCH')
    expect(el.textContent).toContain('Escribí un correo válido')
  })

  it('un teléfono fuera del contrato se marca en su campo sin llamar al servidor y lo escrito se conserva', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    await escribir(el, 'Teléfono de contacto', '12')
    boton(el, 'Guardar cambios').click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'PATCH')
    const campo = [...el.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Teléfono'))!
    expect(campo.querySelector('input')!.getAttribute('aria-invalid')).toBe('true')
    expect(campo.querySelector('input')!.value).toBe('12')
  })

  it('un 400 AP-VAL-02 sin campo, con un solo campo cambiado, se pinta en ese campo', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    await escribir(el, 'Rubro', 'Ferretería')
    boton(el, 'Guardar cambios').click()
    await estabilizar()
    fallar(pedido(ctrl, 'PATCH', RUTA), 400, error('AP-VAL-02'))
    await estabilizar()
    const rubro = [...el.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Rubro'))!
    expect(rubro.querySelector('input')!.getAttribute('aria-invalid')).toBe('true')
    expect(rubro.querySelector('input')!.value).toBe('Ferretería')
  })

  it('un 400 AP-VAL-02 con dos campos cambiados no se atribuye a ninguno: queda el error general', async () => {
    const { ctrl, el } = await montar()
    pedido(ctrl, 'GET', RUTA).flush(perfil.ok)
    await estabilizar()
    await escribir(el, 'Rubro', 'Ferretería')
    await escribir(el, 'Descripción', 'Vendemos herramientas')
    boton(el, 'Guardar cambios').click()
    await estabilizar()
    fallar(pedido(ctrl, 'PATCH', RUTA), 400, error('AP-VAL-02'))
    await estabilizar()
    expect(el.querySelectorAll('input[aria-invalid="true"], textarea[aria-invalid="true"]').length).toBe(0)
    expect(el.querySelector('ap-alerta')).not.toBeNull()
  })

  it('error 501 → «todavía no disponible», sin reintento inútil y con otra salida (R0-637 H8)', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
    expect([...el.querySelectorAll('button')].some((b) => b.textContent?.includes('Volver a intentar'))).toBe(false)
    expect(el.querySelector('a[href="/analitica"]')).not.toBeNull()
  })

  it('404 → sin confirmar que existe, y qué hacer', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', RUTA), 404, error('AP-CU00-04'))
    await estabilizar()
    expect(el.textContent).toContain('no está disponible para tu rol o ya no existe')
    expect(el.textContent).toContain('pedíselo a quien administra tu negocio')
  })

  it('503 → «Volver a intentar» pide de nuevo', async () => {
    const { ctrl, el } = await montar()
    fallar(pedido(ctrl, 'GET', RUTA), 503, error('X'))
    await estabilizar()
    boton(el, 'Volver a intentar').click()
    await estabilizar()
    pedido(ctrl, 'GET', RUTA)
  })
})
