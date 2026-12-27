import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection, signal } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import type { OperacionDeProveedores } from 'clientes/angular/notificaciones/model/operacionDeProveedores'
import { describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import { botonDe, escribir, pintar, textoDe } from '../../configuracion/mensajeria/formulario.apoyo'
import { PUERTO_PROVEEDORES, type Proveedor } from '../dominio/puertos'
import { CAMBIOS_DE_PROVEEDOR_HABILITADOS } from './dominio/cambios-de-proveedor'
import { recursoDelPedido } from './dominio/recurso-del-pedido'
import { PantallaProveedores } from './pantalla-proveedores'

const GW = 'http://gw/api/v1'
const SMS = '00000000-0000-4000-8000-000000000001'
const CAMBIO = '00000000-0000-4000-8000-0000000000c1'

/** E6 · Dobles del puerto, de identidad y de notificaciones (regla 65): datos sintéticos. */
const FILAS: Proveedor[] = [
  { id: SMS, nombre: 'SMS local', categoria: 'Mensajería · SMS', costoRealUltimoPeriodo: '', moneda: '', activo: 'Activo', prioridad: 9, mensajeria: { codigo: 'SMS_LOCAL', canales: ['SMS'], salud: '100.00' } },
  { id: 'qr', nombre: 'Pasarela QR', categoria: 'Pagos · Pasarela', costoRealUltimoPeriodo: '12.50', moneda: 'BOB', activo: 'Activo', prioridad: 1 },
]
const OPERACION = {
  metricasDisponibles: true, ventanaDeMedicionHoras: 24, consumoDesde: '2026-11-25T00:00:00Z', tablerosUrl: 'http://localhost:3310',
  proveedores: [{ proveedorId: SMS, adaptador: 'SIMULADO', adaptadorReal: false, encendido: true, encendidoPor: 'OPERADORES', sePuedeEncender: true, latenciaP95Ms: 48, errorPorcentaje: '0.00', envios: 25, fallidos: 0, costos: [] }],
} as unknown as OperacionDeProveedores
const pendiente = (propuestoPorMi: boolean) =>
  ({ id: CAMBIO, proveedorId: SMS, proveedorCodigo: 'SMS_LOCAL', proveedorNombre: 'SMS local', accion: 'APAGAR', motivo: 'Mantenimiento programado', estado: 'PENDIENTE', propuestoEn: '2026-12-25T10:00:00Z', propuestoPorMi }) as CambioDeProveedor

async function abrir(o: { operacion?: () => Promise<OperacionDeProveedores>; cambios?: CambioDeProveedor[]; permisos?: string[]; habilitado?: boolean } = {}) {
  const puerto = { obtener: () => Promise.resolve(FILAS), operacion: o.operacion ?? (() => Promise.resolve(OPERACION)), cambios: () => Promise.resolve(o.cambios ?? []) }
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(),
      { provide: GATEWAY, useValue: GW }, { provide: PUERTO_PROVEEDORES, useValue: puerto },
      ...(o.habilitado === undefined ? [] : [{ provide: CAMBIOS_DE_PROVEEDOR_HABILITADOS, useValue: o.habilitado }]),
      { provide: Sesion, useValue: { permisos: signal(o.permisos ?? ['ADMIN_PLATAFORMA']) } },
    ],
  })
  const fixture = TestBed.createComponent(PantallaProveedores)
  const raiz = fixture.nativeElement as HTMLElement
  await pintar(fixture)
  await pintar(fixture)
  return { fixture, raiz, http: TestBed.inject(HttpTestingController) }
}
const boton = (raiz: HTMLElement, etiqueta: string) => raiz.querySelector<HTMLButtonElement>(`button[aria-label="${etiqueta}"]`)!
async function escribirCodigo(raiz: HTMLElement, fixture: Parameters<typeof pintar>[0]) {
  const cajas = Array.from(raiz.querySelectorAll<HTMLInputElement>('ap-campo-otp input'))
  const caja = cajas[0]!
  caja.value = '123456'
  caja.dispatchEvent(new Event('input', { bubbles: true }))
  await pintar(fixture)
}

describe('PantallaProveedores · operación y cambios con dos personas (E6)', () => {
  it('correcto: muestra conexión, velocidad y prioridad; dinero dice «Sin medición» y no se inventa nada', async () => {
    const { raiz } = await abrir()
    const filas = Array.from(raiz.querySelectorAll('ap-tabla-de-datos tbody tr')).map((f) => textoDe(f))
    expect(filas[0]).toMatch(/SMS local.*Encendido.*Sin medición.*9.*Simulador.*48 ms.*0 %/)
    expect(filas[1]).toMatch(/Pasarela QR.*Encendido.*Sin medición.*1.*Sin medición.*Sin medición.*Sin medición/)
    expect(raiz.querySelector<HTMLAnchorElement>('a.tableros')?.href).toBe('http://localhost:3310/')
  })

  it('límite: si la operación falla, la lista sigue y la pantalla lo dice', async () => {
    const { raiz } = await abrir({ operacion: () => Promise.reject(new Error('503')) })
    expect(raiz.querySelectorAll('ap-tabla-de-datos tbody tr')).toHaveLength(2)
    expect(textoDe(raiz)).toContain('No pudimos ver cómo están respondiendo')
    expect(raiz.querySelector('a.tableros')).toBeNull()
    // Lo que no se sabe no se afirma: ni «0 con simulador», ni «Apagado», ni «falta configurar la dirección».
    expect(textoDe(raiz)).not.toContain('no tiene configurada su dirección')
    expect(textoDe(raiz.querySelector('ap-tabla-de-datos tbody tr'))).toMatch(/SMS local.*Mensajería · SMS.*Sin medición/)
    expect(textoDe(raiz.querySelector('ap-cifras-de-sistemas'))).toMatch(/Con simulador\s*—/)
  })

  it('correcto: pedir el apagado firma el proveedor con el segundo factor y avisa que falta otra persona', async () => {
    const { fixture, raiz, http } = await abrir()
    boton(raiz, 'Ver la ficha de SMS local').click()
    await pintar(fixture)
    botonDe(raiz, 'Apagar').click()
    await pintar(fixture)
    expect(textoDe(raiz)).toContain('Nadie más lleva SMS')
    const desafio = http.expectOne(`${GW}/sesiones/desafios`)
    expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-notificaciones', acto: 'CAMBIAR_PROVEEDOR_DE_MENSAJERIA', recurso: recursoDelPedido(SMS, 'APAGAR') })
    desafio.flush({ desafioId: 'd1', expiraEn: new Date(Date.now() + 300_000).toISOString(), tipoDeFactor: 'TOTP' })
    await pintar(fixture)
    escribir(raiz, 'Motivo', 'Mantenimiento programado')
    await escribirCodigo(raiz, fixture)
    botonDe(raiz, 'Pedir el cambio').click()
    await pintar(fixture)
    http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: 'ev-1' })
    await pintar(fixture)
    const pedido = http.expectOne(`${GW}/notificaciones/proveedores/${SMS}/cambios`)
    expect(pedido.request.body).toEqual({ accion: 'APAGAR', motivo: 'Mantenimiento programado', evidenciaMfa: 'ev-1' })
    pedido.flush(pendiente(true), { status: 201, statusText: 'Created' })
    await pintar(fixture)
    expect(textoDe(raiz.querySelector('[role="status"] ap-alerta'))).toContain('queda esperando a otra persona')
  })

  it('límite: la prioridad se firma con el número escrito, y el código se pide recién cuando lo hay', async () => {
    const { fixture, raiz, http } = await abrir()
    boton(raiz, 'Ver la ficha de SMS local').click()
    await pintar(fixture)
    botonDe(raiz, 'Cambiar prioridad').click()
    await pintar(fixture)
    http.expectNone(`${GW}/sesiones/desafios`)
    expect(botonDe(raiz, 'Pedir el código').disabled).toBe(true)
    escribir(raiz, 'Prioridad nueva', '3')
    await pintar(fixture)
    botonDe(raiz, 'Pedir el código').click()
    await pintar(fixture)
    expect(http.expectOne(`${GW}/sesiones/desafios`).request.body.recurso).toBe(recursoDelPedido(SMS, 'PRIORIDAD', 3))
  })

  it('correcto: la segunda persona aprueba firmando ESE cambio', async () => {
    const { fixture, raiz, http } = await abrir({ cambios: [pendiente(false)] })
    botonDe(raiz, 'Aprobar').click()
    await pintar(fixture)
    // Quien aprueba ve la misma advertencia que quien lo pidió (R3).
    expect(textoDe(raiz.querySelector('ap-dialogo-resolver-cambio'))).toContain('Nadie más lleva SMS')
    const desafio = http.expectOne(`${GW}/sesiones/desafios`)
    expect(desafio.request.body.recurso).toBe(CAMBIO)
    desafio.flush({ desafioId: 'd2', expiraEn: new Date(Date.now() + 300_000).toISOString(), tipoDeFactor: 'TOTP' })
    await pintar(fixture)
    await escribirCodigo(raiz, fixture)
    botonDe(raiz, 'Aprobar y aplicar').click()
    await pintar(fixture)
    http.expectOne(`${GW}/sesiones/desafios/d2/verificacion`).flush({ evidencia: 'ev-2' })
    await pintar(fixture)
    http.expectOne(`${GW}/notificaciones/proveedores/cambios/${CAMBIO}/aprobacion`).flush({ ...pendiente(false), estado: 'APLICADO' })
    await pintar(fixture)
    expect(textoDe(raiz.querySelector('[role="status"] ap-alerta'))).toContain('ya está en marcha')
  })

  it('límite: si no se sabe cómo trabajan los proveedores, quien aprueba lo lee en vez de una consecuencia supuesta', async () => {
    const { fixture, raiz } = await abrir({ cambios: [pendiente(false)], operacion: () => Promise.reject(new Error('503')) })
    botonDe(raiz, 'Aprobar').click()
    await pintar(fixture)
    expect(textoDe(raiz.querySelector('ap-dialogo-resolver-cambio'))).toContain('no sabemos si otro lleva los mismos mensajes')
  })

  it('correcto: rechazar pide motivo y no segundo factor', async () => {
    const { fixture, raiz, http } = await abrir({ cambios: [pendiente(false)] })
    botonDe(raiz, 'Rechazar').click()
    await pintar(fixture)
    expect(raiz.querySelector('ap-dialogo-resolver-cambio ap-campo-otp')).toBeNull()
    escribir(raiz, 'Por qué no', 'No es el momento')
    await pintar(fixture)
    const confirmar = Array.from(raiz.querySelectorAll<HTMLButtonElement>('ap-dialogo-resolver-cambio button')).find((b) => textoDe(b) === 'Rechazar')!
    confirmar.click()
    await pintar(fixture)
    const pedido = http.expectOne(`${GW}/notificaciones/proveedores/cambios/${CAMBIO}/rechazo`)
    expect(pedido.request.body).toEqual({ motivo: 'No es el momento' })
    http.expectNone(`${GW}/sesiones/desafios`)
  })

  it('límite: con el interruptor apagado no se ofrece nada que vaya a fallar y se explica', async () => {
    const { fixture, raiz } = await abrir({
      cambios: [pendiente(false)],
      habilitado: false,
      // Lo enciende el servidor (como Gmail): su explicación propia contradecía a la de «no está habilitado».
      operacion: () => Promise.resolve({ ...OPERACION, proveedores: [{ ...OPERACION.proveedores[0]!, encendidoPor: 'ENTORNO' }] } as OperacionDeProveedores),
    })
    expect(raiz.querySelector('ap-panel-de-cambios button')).toBeNull()
    boton(raiz, 'Ver la ficha de SMS local').click()
    await pintar(fixture)
    const ficha = raiz.querySelector('ap-cajon-proveedor')!
    expect(textoDe(ficha)).toContain('todavía no está habilitado')
    expect(ficha.querySelectorAll('ap-alerta')).toHaveLength(1)
    expect(Array.from(ficha.querySelectorAll('button')).map((b) => textoDe(b))).not.toContain('Apagar')
  })

  it('inválido: quien lo pidió no ve cómo resolverlo; quien solo mira no ve acciones; dinero explica por qué no', async () => {
    const mio = await abrir({ cambios: [pendiente(true)] })
    expect(textoDe(mio.raiz.querySelector('ap-panel-de-cambios'))).toContain('lo resuelve otra persona')
    expect(mio.raiz.querySelector('ap-panel-de-cambios button')).toBeNull()
    boton(mio.raiz, 'Ver la ficha de Pasarela QR').click()
    await pintar(mio.fixture)
    expect(textoDe(mio.raiz.querySelector('ap-cajon-proveedor'))).toContain('solo lectura')
    TestBed.resetTestingModule()
    const mira = await abrir({ cambios: [pendiente(false)], permisos: ['TABLERO_SISTEMAS_VER'] })
    expect(mira.raiz.querySelector('ap-panel-de-cambios button')).toBeNull()
  })
})
