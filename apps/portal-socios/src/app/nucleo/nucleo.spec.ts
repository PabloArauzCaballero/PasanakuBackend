import { HttpClient } from '@angular/common/http'
import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { describe, expect, it } from 'vitest'
import { configurar, estabilizar, fallar, pedido } from '../../../pruebas/entorno'
import { billetera } from '../../../pruebas/doble/nucleo'
import { conRol, misSocios } from '../../../pruebas/doble/publicidad'
import { NO_IMPLEMENTADO, SOCIO_A, SOCIO_B, error } from '../../../pruebas/doble/comunes'
import { ClaveDeOperacion } from './clave-de-operacion'
import { desenlace } from './rechazos'
import { CATALOGO, mensajeDe, sinConfirmar, traducir, type ErrorTraducido } from './errores'
import { GW } from './gateway'
import { conClave } from './interceptores'
import { PERMISO_DE, permite, type Vista } from './roles'
import { PERMISOS_DE } from '../../../pruebas/doble/permisos'
import { Sesion } from './sesion'
import { SocioActivo } from './socio-activo'

const de = (rol: keyof typeof PERMISOS_DE) => new Set(PERMISOS_DE[rol])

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
    expect(permite('usuarios', de('VENTAS'))).toBe(false)
    expect(permite('retirar', de('VENTAS'))).toBe(false)
    expect(permite('productos', de('VENTAS'))).toBe(true)
  })
  it('ATENCIÓN no ve Billetera, Productos, Importar ni Ventas', () => {
    for (const v of ['billetera', 'productos', 'importar', 'ventas'] as const) expect(permite(v, de('ATENCION'))).toBe(false)
    for (const v of ['analitica', 'resenas', 'sugerencias', 'perfil'] as const) expect(permite(v, de('ATENCION'))).toBe(true)
  })
  it('ADMIN ve todo y nadie sin rol ve nada', () => {
    for (const v of Object.keys(PERMISO_DE) as Vista[]) {
      expect(permite(v, de('ADMIN'))).toBe(true)
      expect(permite(v, new Set())).toBe(false)
    }
  })
})

describe('clave de idempotencia por operación', () => {
  const con = (estado: number, codigo?: string): ErrorTraducido => ({ mensaje: '', estado, codigo })

  it('se renueva solo con el éxito o con un rechazo que el servidor nombra', () => {
    for (const e of [undefined, con(422, 'AP-CU11-01'), con(400, 'AP-VAL-02'), con(409, 'AP-CU149-01')]) {
      const c = new ClaveDeOperacion()
      const primera = c.valor()
      c.cerrar(e)
      expect(c.valor()).not.toBe(primera)
    }
  })

  it('se conserva en la duda: sin red, 5xx, en proceso, un código desconocido o uno que no habla de la operación', () => {
    const dudas = [con(0), con(500), con(503, 'AP-CU00-03'), con(503, 'AP-CU00-04'), con(409, 'AP-CU00-01'), con(409, 'AP-CU00-02'), con(422, 'AP-CU11-99'), con(409), con(422), con(401, 'AP-SES-01'), con(403, 'AP-SEG-01'), con(429, 'AP-LIM-01'), con(409, 'AP-BD-02'), con(422, 'AP-CU04-04'), con(422, 'AP-CU11-07'), con(404, 'AP-VAL-05'), con(405, 'AP-VAL-03'), con(406, 'AP-VAL-04')]
    const c = new ClaveDeOperacion()
    const primera = c.valor()
    for (const e of dudas) {
      c.cerrar(e)
      expect(c.valor(), `${e.estado} ${e.codigo}`).toBe(primera)
    }
  })

  it('cada cosa tiene la suya: la duda sobre una no bloquea a otra', () => {
    const c = new ClaveDeOperacion()
    const a = c.valor('a')
    c.cerrar(con(409, 'AP-CU00-02'))
    const b = c.valor('b')
    expect(b).not.toBe(a)
    c.cerrar()
    expect(c.valor('a')).toBe(a)
    expect(c.valor('b')).not.toBe(b)
  })

  it('cada código con texto propio está decidido: rechazo definitivo o duda, nunca por olvido', () => {
    const sinResolver = Object.keys(CATALOGO).filter((codigo) => desenlace(con(422, codigo)) !== 'rechazada')
    expect(sinResolver.sort()).toEqual([
      'AP-CU04-01', 'AP-CU04-02', 'AP-CU04-03', 'AP-CU04-04', 'AP-CU04-05', 'AP-CU04-08', 'AP-CU04-15', 'AP-CU04-17', 'AP-CU09-02', 'AP-CU09-03', 'AP-CU09-04', 'AP-CU11-02', 'AP-CU11-07',
      'AP-CU139-08', 'AP-CU139-09', 'AP-CU143-02', 'AP-CU145-05', 'AP-CU147-09', 'AP-CU148-01', 'AP-CU148-02', 'AP-CU150-01', 'AP-CU150-02', 'AP-CU167-05',
    ])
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
  it('con un solo negocio queda elegido y lo que puede sale de listarMisSocios', async () => {
    const ctrl = configurar()
    const socio = TestBed.inject(SocioActivo)
    await estabilizar()
    pedido(ctrl, 'GET', '/socios/mios').flush(conRol('VENTAS'))
    await estabilizar()
    expect(socio.elegidoId()).toBe(SOCIO_A)
    expect(socio.plantilla()).toBe('VENTAS')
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
    expect(socio.plantilla()).toBe('ATENCION')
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
