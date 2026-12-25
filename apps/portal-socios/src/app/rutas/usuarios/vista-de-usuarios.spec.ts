import { signal } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido, socioFijo } from '../../../../pruebas/entorno'
import { error, NO_IMPLEMENTADO, SOCIO_A } from '../../../../pruebas/doble/comunes'
import { usuarios } from '../../../../pruebas/doble/publicidad'
import { SocioActivo } from '../../nucleo/socio-activo'
import { VistaDeUsuarios } from './vista-de-usuarios'

const RUTA = `/socios/${SOCIO_A}/usuarios`
const [ADMIN_A, VENTAS_B] = usuarios.ok.items
const dosAdmins = { items: [ADMIN_A!, { ...VENTAS_B!, rol: 'ADMIN' as const }] }

async function montar(lista: object | null = usuarios.ok) {
  const ctrl = configurar({ providers: [socioFijo('ADMIN')] })
  const f = TestBed.createComponent(VistaDeUsuarios)
  await estabilizar()
  if (lista) pedido(ctrl, 'GET', RUTA).flush(lista)
  await estabilizar()
  return { ctrl, el: f.nativeElement as HTMLElement }
}
const boton = (el: Element, texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.trim().startsWith(texto)) as HTMLButtonElement | undefined
const fila = (el: HTMLElement, texto: string) => [...el.querySelectorAll('tr')].find((t) => t.textContent?.includes(texto))!
async function escribir(el: HTMLElement, etiqueta: string, valor: string) {
  const id = [...el.querySelectorAll('label')].find((l) => l.textContent?.trim().startsWith(etiqueta))!.getAttribute('for')!
  const campo = el.querySelector<HTMLInputElement>(`#${id}`)!
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await estabilizar()
}

describe('Usuarios del portal (CU-145)', () => {
  it('cargando → esqueleto; datos: rol en palabras, acceso con texto y correo solo enmascarado', async () => {
    const { el: cargando } = await montar(null)
    expect(cargando.querySelector('ap-esqueleto')).not.toBeNull()
    TestBed.resetTestingModule()
    const { el } = await montar()
    expect(fila(el, 'Persona Sintética B').textContent).toContain('Ventas')
    expect(fila(el, 'Persona Sintética B').textContent).toContain('Con acceso')
    expect(el.textContent).toContain('b***@ejemplo.test')
  })

  it('ÚLTIMO ADMIN: su fila lo explica y no deja revocarlo ni cambiarle el rol', async () => {
    const { ctrl, el } = await montar()
    const f = fila(el, 'Persona Sintética A')
    expect(f.textContent).toContain('Única persona con Administración que puede entrar')
    expect(f.textContent).toContain('primero dale Administración a otra persona')
    expect(boton(f, 'Revocar')!.disabled).toBe(true)
    expect(boton(f, 'Cambiar acceso')!.disabled).toBe(true)
    boton(f, 'Revocar')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
  })

  it('si igual el servidor responde ULTIMO_ADMIN (otra persona cambió algo), se explica y se recarga', async () => {
    const { ctrl, el } = await montar(dosAdmins)
    boton(fila(el, 'Persona Sintética B'), 'Revocar')!.click()
    await estabilizar()
    boton(el.querySelector('ap-dialogo-de-confirmacion')!, 'Revocar acceso')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', `${RUTA}/${VENTAS_B!.representanteId}/revocacion`)
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    fallar(req, 409, error('AP-CU145-04'))
    await estabilizar()
    expect(el.textContent).toContain('Tu negocio no puede quedarse sin un administrador activo')
    pedido(ctrl, 'GET', RUTA).flush(usuarios.ok)
  })

  const abrirAcceso = async (el: HTMLElement) => {
    boton(fila(el, 'Persona Sintética B'), 'Cambiar acceso')!.click()
    await estabilizar()
    return el.querySelector('ap-dialogo')!
  }
  const opcion = async (raiz: Element, texto: string) => {
    ;[...raiz.querySelectorAll('label')].find((l) => l.textContent?.includes(texto))!.click()
    await estabilizar()
  }

  it('cambiar el acceso manda la versión leída, con la acción bloqueada mientras viaja', async () => {
    const { ctrl, el } = await montar(dosAdmins)
    const dialogo = await abrirAcceso(el)
    expect(boton(dialogo, 'Guardar acceso')!.disabled).toBe(true)
    await opcion(dialogo, 'Atención')
    boton(dialogo, 'Guardar acceso')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'PATCH', `${RUTA}/${VENTAS_B!.representanteId}`)
    expect(req.request.body).toEqual({ rol: 'ATENCION', todasLasSucursales: true, version: 0 })
    boton(dialogo, 'Guardar acceso')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'PATCH' && r !== req.request)
    req.flush({ ...VENTAS_B!, rol: 'ATENCION' })
    await estabilizar()
    expect(el.textContent).toContain('Guardamos el acceso de Persona Sintética B')
    pedido(ctrl, 'GET', RUTA).flush(usuarios.ok)
  })

  it('OTRA PERSONA LO CAMBIÓ: no pisa, dice cómo quedó, conserva lo elegido y recién entonces guarda con la versión nueva', async () => {
    const { ctrl, el } = await montar()
    const dialogo = await abrirAcceso(el)
    await opcion(dialogo, 'A medida')
    await opcion(dialogo, 'Crear y editar productos')
    boton(dialogo, 'Guardar acceso')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'PATCH', `${RUTA}/${VENTAS_B!.representanteId}`)
    expect(req.request.body.permisos).toEqual(['PRODUCTOS_EDITAR', 'PRODUCTOS_VER'])
    fallar(req, 409, error('AP-CU145-12'))
    await estabilizar()
    pedido(ctrl, 'GET', RUTA).flush({ items: [ADMIN_A!, { ...VENTAS_B!, rol: 'ATENCION', plantilla: 'ATENCION', version: 5 }] })
    await estabilizar()
    expect(dialogo.textContent).toContain('No guardamos nada para no pisar su cambio')
    expect(dialogo.textContent).toContain('Ahora tiene: Atención, En todo el negocio')
    boton(dialogo, 'Guardar acceso')!.click()
    await estabilizar()
    expect(pedido(ctrl, 'PATCH', `${RUTA}/${VENTAS_B!.representanteId}`).request.body).toMatchObject({ version: 5, rol: 'A_MEDIDA' })
  })

  it('SIN ESCALAR: lo que no tengo se ve apagado y dicho, y a quien puede más que yo no lo administro', async () => {
    const yo = { socioId: SOCIO_A, razonSocial: 'Tienda', estado: 'ACTIVO', rol: 'ATENCION', plantilla: 'A_MEDIDA', permisos: ['USUARIOS_ADMINISTRAR', 'PRODUCTOS_VER'], todasLasSucursales: false, sucursales: ['s-1'] }
    const ctrl = configurar({ providers: [{ provide: SocioActivo, useValue: { elegidoId: signal(SOCIO_A), socio: signal(yo), rol: signal('ATENCION') } }] })
    const f = TestBed.createComponent(VistaDeUsuarios)
    await estabilizar()
    pedido(ctrl, 'GET', RUTA).flush({ items: [{ ...VENTAS_B!, plantilla: 'VENTAS', permisos: ['PRODUCTOS_VER', 'VENTAS_VER'] }] })
    await estabilizar()
    const el = f.nativeElement as HTMLElement
    expect(fila(el, 'Persona Sintética B').textContent).toContain('Puede más que vos')
    expect(boton(fila(el, 'Persona Sintética B'), 'Revocar')!.disabled).toBe(true)
    boton(el, 'Invitar persona')!.click()
    await estabilizar()
    pedido(ctrl, 'GET', `/socios/${SOCIO_A}/sucursales`).flush({ items: [{ sucursalId: 's-1', nombre: 'Centro', estado: 'ACTIVA' }, { sucursalId: 's-2', nombre: 'Norte', estado: 'ACTIVA' }] })
    await estabilizar()
    const casilla = (t: string) => [...el.querySelectorAll('ap-casilla')].find((c) => c.textContent?.includes(t))!.querySelector('input')!
    expect(casilla('Retirar dinero').disabled).toBe(true)
    expect(casilla('Ver los productos').disabled).toBe(false)
    expect(casilla('Norte').disabled).toBe(true)
    expect(casilla('Centro').disabled).toBe(false)
    expect(el.textContent).toContain('es lo que vos no tenés')
    expect(el.querySelector('ap-editor-de-acceso')!.textContent).not.toContain('En todo el negocio')
  })

  it('una invitación vencida se dice y se reenvía; el enlace anterior deja de servir', async () => {
    const { ctrl, el } = await montar({ items: [ADMIN_A!, { ...VENTAS_B!, acceso: { estado: 'INVITACION_VENCIDA' } }] })
    expect(fila(el, 'Persona Sintética B').textContent).toContain('Invitación vencida')
    boton(fila(el, 'Persona Sintética B'), 'Reenviar')!.click()
    await estabilizar()
    pedido(ctrl, 'POST', `${RUTA}/${VENTAS_B!.representanteId}/reenvio`).flush(VENTAS_B!)
    await estabilizar()
    expect(el.textContent).toContain('El enlace anterior ya no sirve')
    pedido(ctrl, 'GET', RUTA).flush(usuarios.ok)
  })

  it('invitar: faltas en su campo; AP-CU145-01 vuelve al correo y lo escrito se conserva', async () => {
    const { ctrl, el } = await montar()
    boton(el, 'Invitar persona')!.click()
    await estabilizar()
    boton(el, 'Enviar invitación')!.click()
    await estabilizar()
    ctrl.expectNone((r) => r.method === 'POST')
    expect(el.textContent).toContain('Escribí el nombre y apellido')
    await escribir(el, 'Nombre y apellido', 'Persona Sintética C')
    await escribir(el, 'Correo', 'c@ejemplo.test')
    expect(el.textContent).toContain('Elegí al menos una acción')
    await opcion(el.querySelector('ap-invitacion-de-usuario')!, 'Ventas')
    boton(el, 'Enviar invitación')!.click()
    await estabilizar()
    const req = pedido(ctrl, 'POST', RUTA)
    expect(req.request.body).toEqual({ nombre: 'Persona Sintética C', correo: 'c@ejemplo.test', rol: 'VENTAS', todasLasSucursales: true })
    expect(boton(el, 'Enviando invitación')!.disabled).toBe(true)
    fallar(req, 409, error('AP-CU145-01'))
    await estabilizar()
    const correo = [...el.querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Correo'))!
    expect(correo.textContent).toContain('Esa persona ya es usuaria de tu negocio.')
    expect(correo.querySelector('input')!.value).toBe('c@ejemplo.test')
  })

  it('error 501 → «todavía no disponible» sin reintento inútil (R0-637 H8), sin el texto del servidor', async () => {
    const { ctrl, el } = await montar(null)
    fallar(pedido(ctrl, 'GET', RUTA), 501, NO_IMPLEMENTADO)
    await estabilizar()
    expect(el.textContent).toContain('todavía no está disponible')
    expect(boton(el, 'Volver a intentar')).toBeUndefined()
    expect(el.querySelector('a[href="/analitica"]')).not.toBeNull()
    expect(el.textContent).not.toContain('No implementado')
  })
})
