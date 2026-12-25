import { HttpClient } from '@angular/common/http'
import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido } from '../../../pruebas/entorno'
import { billetera } from '../../../pruebas/doble/nucleo'
import { conRol, misSocios } from '../../../pruebas/doble/publicidad'
import { NO_IMPLEMENTADO, SOCIO_A, SOCIO_B, error } from '../../../pruebas/doble/comunes'
import { ClaveDeOperacion } from './clave-de-operacion'
import { mensajeDe, sinConfirmar, traducir, type ErrorTraducido } from './errores'
import { GW } from './gateway'
import { conClave } from './interceptores'
import { MATRIZ, PERMISO_DE, abre, nombreDelAcceso, permite } from './roles'
import { Sesion } from './sesion'
import { SocioActivo } from './socio-activo'

describe('errores · traducción sin texto del backend', () => {
  it('un 501 se dice «todavía no disponible», nunca el mensaje crudo', () => {
    const t = traducir(501, NO_IMPLEMENTADO)
    expect(t.mensaje).toBe('Esta función todavía no está disponible. La estamos terminando.')
    expect(t.mensaje).not.toContain('No implementado')
  })
  it('403 y 404 dan el mismo texto: no confirman que el recurso exista', () => {
    expect(mensajeDe(undefined, 403)).toBe(mensajeDe(undefined, 404))
  })
  it('un código del catálogo gana sobre el estado', () => {
    expect(traducir(422, error('AP-CU11-01')).mensaje).toContain('supera tu saldo disponible')
  })
  it('sin red, plazo o 5xx es «no sabemos si llegó»; un 4xx es definitivo', () => {
    expect(sinConfirmar({ mensaje: '', estado: 0 })).toBe(true)
    expect(sinConfirmar({ mensaje: '', estado: 503 })).toBe(true)
    expect(sinConfirmar({ mensaje: '', estado: 422 })).toBe(false)
  })
})

describe('roles · matriz de vistas (D14, CU-145 a CU-150)', () => {
  it('VENTAS no ve Usuarios ni Retirar', () => {
    expect(permite('usuarios', 'VENTAS')).toBe(false)
    expect(permite('retirar', 'VENTAS')).toBe(false)
    expect(permite('productos', 'VENTAS')).toBe(true)
  })
  it('ATENCIÓN no ve Billetera, Productos, Importar ni Ventas', () => {
    for (const v of ['billetera', 'productos', 'importar', 'ventas'] as const) expect(permite(v, 'ATENCION')).toBe(false)
    for (const v of ['analitica', 'resenas', 'sugerencias', 'perfil'] as const) expect(permite(v, 'ATENCION')).toBe(true)
  })
  it('correcto: con permisos a medida manda el permiso, no el rol aproximado (CU-145)', () => {
    const jefa = { rol: 'ATENCION' as const, plantilla: 'A_MEDIDA', permisos: ['USUARIOS_ADMINISTRAR' as const, 'PRODUCTOS_VER' as const], todasLasSucursales: true }
    expect((Object.keys(PERMISO_DE) as (keyof typeof PERMISO_DE)[]).filter((v) => abre(v, jefa))).toEqual(['productos', 'usuarios'])
    expect(nombreDelAcceso(jefa)).toBe('A medida')
  })

  it('límite: la analítica no se abre a quien trabaja en algunas sucursales; sin permisos informados decide el rol', () => {
    const ventas = { rol: 'VENTAS' as const, permisos: ['ANALITICA_VER' as const, 'VENTAS_VER' as const] }
    expect(abre('analitica', { ...ventas, todasLasSucursales: false })).toBe(false)
    expect(abre('ventas', { ...ventas, todasLasSucursales: false })).toBe(true)
    expect(abre('analitica', { rol: 'VENTAS' })).toBe(true)
    expect(abre('usuarios', null)).toBe(false)
  })

  it('ADMIN ve todo y nadie sin rol ve nada', () => {
    for (const v of Object.keys(MATRIZ) as (keyof typeof MATRIZ)[]) {
      expect(permite(v, 'ADMIN')).toBe(true)
      expect(permite(v, null)).toBe(false)
    }
  })
})

describe('clave de idempotencia por operación', () => {
  it('se conserva si no sabemos si llegó y se renueva ante una respuesta definitiva', () => {
    const c = new ClaveDeOperacion()
    const primera = c.valor()
    c.cerrar({ mensaje: '', estado: 0, sinConexion: true })
    expect(c.valor()).toBe(primera)
    c.cerrar({ mensaje: '', estado: 422 })
    expect(c.valor()).not.toBe(primera)
    const segunda = c.valor()
    c.cerrar()
    expect(c.valor()).not.toBe(segunda)
  })
})

describe('cadena de red', () => {
  it('pone Bearer, traza e Idempotency-Key, y entrega el error traducido', async () => {
    const ctrl = configurar()
    const http = TestBed.inject(HttpClient)
    const p = firstValueFrom(http.post(`${GW}/x`, {}, conClave('11111111-1111-4111-8111-111111111111'))).catch((e: ErrorTraducido) => e)
    const req = pedido(ctrl, 'POST', '/x')
    expect(req.request.headers.get('Authorization')).toBe('Bearer token-de-prueba')
    expect(req.request.headers.get('Idempotency-Key')).toBe('11111111-1111-4111-8111-111111111111')
    expect(req.request.headers.get('x-request-id')).toMatch(/^[0-9a-f]{32}$/)
    fallar(req, 422, error('AP-CU147-03'))
    const e = (await p) as ErrorTraducido
    expect(e).toMatchObject({ codigo: 'AP-CU147-03', estado: 422, trazaId: 'traza-sintetica-0001' })
    expect(e.mensaje).toBe('Esa categoría no existe o no está activa. Elegí otra.')
  })

  it('un 401 dispara UN refresco y UN reintento con el token nuevo', async () => {
    const ctrl = configurar()
    const http = TestBed.inject(HttpClient)
    const p = firstValueFrom(http.get(`${GW}/y`))
    fallar(pedido(ctrl, 'GET', '/y'), 401, {})
    pedido(ctrl, 'POST', '/sesion/refrescar').flush({ acceso: 'nuevo', rol: 'SOCIO', permisos: [] })
    const reintento = pedido(ctrl, 'GET', '/y')
    expect(reintento.request.headers.get('Authorization')).toBe('Bearer nuevo')
    reintento.flush({ ok: true })
    await expect(p).resolves.toEqual({ ok: true })
  })

  it('si el refresco falla, la sesión se cierra y la petición ve su 401', async () => {
    const ctrl = configurar()
    const http = TestBed.inject(HttpClient)
    const p = firstValueFrom(http.get(`${GW}/z`)).catch((e: ErrorTraducido) => e)
    fallar(pedido(ctrl, 'GET', '/z'), 401, {})
    fallar(pedido(ctrl, 'POST', '/sesion/refrescar'), 401, {})
    expect(((await p) as ErrorTraducido).estado).toBe(401)
    expect(TestBed.inject(Sesion).abierta()).toBe(false)
  })
})

describe('socio activo', () => {
  it('con un solo negocio queda elegido y el rol sale de listarMisSocios', async () => {
    const ctrl = configurar()
    const socio = TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('VENTAS'))
    await estabilizar()
    expect(socio.elegidoId()).toBe(SOCIO_A)
    expect(socio.rol()).toBe('VENTAS')
    expect(socio.puede('usuarios')).toBe(false)
    ctrl.verify()
  })

  it('con dos negocios no elige solo; al elegir, cambia el rol', async () => {
    const ctrl = configurar()
    const socio = TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.dos)
    await estabilizar()
    expect(socio.elegidoId()).toBeNull()
    socio.elegir(SOCIO_B)
    await estabilizar()
    expect(socio.rol()).toBe('ATENCION')
    expect(socio.puede('billetera')).toBe(false)
  })

  it('Retirar se ofrece al ADMIN solo con retirosHabilitados = true', async () => {
    const ctrl = configurar()
    const socio = TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(misSocios.uno)
    await estabilizar()
    pedido(ctrl, 'GET', `/billeteras-de-socio/${SOCIO_A}`).flush(billetera.deshabilitada)
    await estabilizar()
    expect(socio.puede('retirar')).toBe(false)
    socio.billetera.reload()
    await estabilizar()
    pedido(ctrl, 'GET', `/billeteras-de-socio/${SOCIO_A}`).flush(billetera.ok)
    await estabilizar()
    expect(socio.puede('retirar')).toBe(true)
  })
})
