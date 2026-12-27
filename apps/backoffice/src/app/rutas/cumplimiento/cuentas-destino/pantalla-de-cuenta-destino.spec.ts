import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { boton, CODIGO, CUENTA, EVIDENCIA, firmarCuenta, GW, HUELLA, llenar, mirar, MOTIVO, URL, vista } from './cuenta-destino.pruebas'
import { PantallaDeCuentaDestino } from './pantalla-de-cuenta-destino'
import { textosCuentaDestino as T } from './textos'

/** P-25 · la pantalla **[UI contra HTTP simulado: doble de entregas 2.10.0 e identidad]**. Tres niveles. */
describe('PantallaDeCuentaDestino · P-25 con step-up v2', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
    TestBed.inject(Sesion).abrir('t', ['VERIFICACION_RESOLVER'], 'ANALISTA_CUMPLIMIENTO', 'op-1')
  })
  afterEach(() => http.verify())

  async function abrir() {
    const f = TestBed.createComponent(PantallaDeCuentaDestino)
    f.detectChanges()
    await f.whenStable()
    return { f, el: f.nativeElement as HTMLElement }
  }
  async function confirmarYFirmar(f: Awaited<ReturnType<typeof abrir>>['f'], el: HTMLElement, texto: string, enElDialogo = texto) {
    boton(el, texto)!.click()
    f.detectChanges()
    const dialogo = el.querySelector('dialog[open]') as HTMLElement
    expect(dialogo).toBeTruthy()
    boton(dialogo, enElDialogo)!.click()
    f.detectChanges()
  }

  it('correcto: verifica con la firma atada a la cuenta y la evidencia en el cuerpo; dice desde cuándo puede cobrar', async () => {
    const { f, el } = await abrir()
    expect(el.textContent).toContain(T.sinListado)
    await mirar(f, http, CUENTA.toUpperCase())
    expect(el.querySelector('[data-testid=datos-de-la-cuenta]')?.textContent).toMatch(/Banco de prueba.*Caja de ahorro.*Bolivianos.*6677/)
    llenar(f, { decision: 'VERIFICADA', motivo: MOTIVO, codigo: CODIGO })
    await confirmarYFirmar(f, el, T.confirmar.VERIFICADA)
    firmarCuenta(http)
    const req = http.expectOne(URL)
    expect(req.request.body).toEqual({ decision: 'VERIFICADA', motivo: MOTIVO, evidenciaMfa: EVIDENCIA, huellaRevisada: HUELLA })
    expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(boton(el, T.enviando)?.disabled).toBe(true) // sin doble envío mientras viaja
    req.flush({ cuentaId: CUENTA, verificacionId: '9a000000-0000-4000-8000-000000000001', estado: 'VERIFICADA', disponibleDesde: '2026-12-04T10:00:00Z', esNueva: true }, { status: 201, statusText: 'Created' })
    await f.whenStable()
    f.detectChanges()
    expect(el.textContent).toMatch(/Cuenta verificada. Desde el .+ puede recibir un desembolso./)
  })

  it('límite: sin respuesta conserva todo y la evidencia; el reintento no pide otro código y el servidor devuelve lo ya registrado', async () => {
    const { f, el } = await abrir()
    await mirar(f, http)
    llenar(f, { decision: 'RECHAZADA', motivo: 'x'.repeat(300), codigo: CODIGO })
    await confirmarYFirmar(f, el, T.confirmar.RECHAZADA)
    firmarCuenta(http)
    http.expectOne(URL).flush(null, { status: 503, statusText: 'x' })
    await f.whenStable()
    f.detectChanges()
    expect(el.textContent).toContain(T.errores.sinConfirmar)
    expect((el.querySelector('ap-campo input') as HTMLInputElement).value).toBe(CUENTA)
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toHaveLength(300)
    await confirmarYFirmar(f, el, 'Volver a intentar', T.confirmar.RECHAZADA)
    http.expectNone(`${GW}/sesiones/desafios`)
    const r2 = http.expectOne(URL)
    expect(r2.request.body.evidenciaMfa).toBe(EVIDENCIA)
    r2.flush({ cuentaId: CUENTA, verificacionId: '9a000000-0000-4000-8000-000000000002', estado: 'RECHAZADA', disponibleDesde: null, esNueva: false })
    await f.whenStable()
    f.detectChanges()
    expect(el.textContent).toContain(T.hecho.RECHAZADA)
    expect(el.textContent).toContain(T.hecho.yaRegistrada)
  })

  it('inválido: sin datos marca cada campo y no toca la red', async () => {
    const { f, el } = await abrir()
    boton(el, T.confirmar.VERIFICADA)!.click()
    f.detectChanges()
    expect(el.textContent).toContain(T.errores.cuentaId)
    expect(el.textContent).toContain(T.errores.decision)
    expect(el.textContent).toContain(T.errores.motivo)
    expect(el.textContent).toContain(T.errores.codigoFalta)
    expect(el.querySelector('dialog[open]')).toBeNull()
    http.expectNone(`${GW}/sesiones/desafios`)
  })

  it.each([
    [422, 'AP-CU18-09', T.errores.codigoInvalido, 'codigo'],
    [422, 'AP-CU18-13', T.errores.motivo, 'motivo'],
    [404, 'AP-CU18-04', T.errores.noExiste, 'cuentaId'],
    [403, 'AP-CU18-15', T.errores.quienRechazoNoRevisa, 'aviso'],
  ] as const)('inválido: %i %s se muestra traducido donde corresponde y conserva lo escrito', async (estado, codigo, mensaje, donde) => {
    const { f, el } = await abrir()
    await mirar(f, http)
    llenar(f, { decision: 'RECHAZADA', motivo: MOTIVO, codigo: CODIGO })
    await confirmarYFirmar(f, el, T.confirmar.RECHAZADA)
    firmarCuenta(http)
    http.expectOne(URL).flush({ codigo, mensaje: 'texto crudo del servidor', trazaId: 't' }, { status: estado, statusText: 'x' })
    await f.whenStable()
    f.detectChanges()
    expect(el.textContent).toContain(mensaje)
    expect(el.textContent).not.toContain('texto crudo del servidor')
    expect((el.querySelector('textarea') as HTMLTextAreaElement).value).toBe(MOTIVO)
    if (donde === 'codigo') expect((el.querySelector('ap-campo-otp input') as HTMLInputElement).value).toBe('')
    if (donde === 'aviso') expect(el.querySelector('ap-alerta')?.textContent).toContain(mensaje)
  })

  it('correcto con correo (D39): pide el código para esa cuenta, el campo dice que llega por correo y verifica con CORREO', async () => {
    const { f, el } = await abrir()
    boton(el, 'Pedir el código')!.click()
    f.detectChanges()
    expect(el.textContent).toContain(T.errores.cuentaId) // sin cuenta válida no se pide nada
    http.expectNone(`${GW}/sesiones/desafios`)
    await mirar(f, http)
    llenar(f, { decision: 'VERIFICADA', motivo: MOTIVO })
    boton(el, 'Pedir el código')!.click()
    const desafio = http.expectOne(`${GW}/sesiones/desafios`)
    expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-entregas', acto: 'VERIFICAR_CUENTA_DESTINO', recurso: CUENTA })
    desafio.flush({ desafioId: 'd1', expiraEn: '2999-01-01T00:00:00Z', tipoDeFactor: 'CORREO' })
    f.detectChanges()
    expect(el.querySelector('ap-campo-otp label')?.textContent).toContain('te enviamos por correo')
    expect(el.querySelector('[data-testid=origen-del-codigo]')?.textContent).toContain('Te enviamos un código a tu correo')
    expect(boton(el, 'Mandarme otro código')).toBeTruthy()
    llenar(f, { codigo: CODIGO })
    await confirmarYFirmar(f, el, T.confirmar.VERIFICADA)
    const v = http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
    expect(v.request.body).toEqual({ factor: { tipo: 'CORREO', valor: CODIGO } })
    v.flush({ evidencia: EVIDENCIA, expiraEn: '2999-01-01T00:00:00Z', jti: 'j1' })
    expect(http.expectOne(URL).request.body.evidenciaMfa).toBe(EVIDENCIA)
  })

  it('inválido: sin mirar la cuenta no decide, y mirar otra o cambiar el identificador no vale', async () => {
    const { f, el } = await abrir()
    llenar(f, { cuenta: CUENTA, decision: 'VERIFICADA', motivo: MOTIVO, codigo: CODIGO })
    boton(el, T.confirmar.VERIFICADA)!.click()
    f.detectChanges()
    expect(el.textContent).toContain(T.errores.sinMirar)
    await mirar(f, http)
    llenar(f, { cuenta: CUENTA.replace('c0', 'd1') })
    expect(el.querySelector('[data-testid=datos-de-la-cuenta]')).toBeNull()
    boton(el, T.confirmar.VERIFICADA)!.click()
    f.detectChanges()
    expect(el.textContent).toContain(T.errores.sinMirar)
    expect(el.querySelector('dialog[open]')).toBeNull()
  })

  it('límite: la cuenta cambió desde que se miró (409 AP-CU18-20): lo dice, borra lo visto y decide con la huella nueva', async () => {
    const { f, el } = await abrir()
    await mirar(f, http)
    llenar(f, { decision: 'VERIFICADA', motivo: MOTIVO, codigo: CODIGO })
    await confirmarYFirmar(f, el, T.confirmar.VERIFICADA)
    firmarCuenta(http)
    http.expectOne(URL).flush({ codigo: 'AP-CU18-20', mensaje: 'crudo', trazaId: 't' }, { status: 409, statusText: 'x' })
    await f.whenStable()
    f.detectChanges()
    expect(el.textContent).toContain(T.errores.cambio)
    expect(el.querySelector('[data-testid=datos-de-la-cuenta]')).toBeNull()
    expect((el.querySelector('input[type=radio][value=VERIFICADA]') as HTMLInputElement).checked).toBe(false)
    await mirar(f, http, CUENTA, { ...vista, entidadFinanciera: 'Otro banco', estado: 'EN_REVISION', huella: 'b2'.repeat(32) })
    expect(el.textContent).toContain('Otro banco')
    llenar(f, { decision: 'RECHAZADA', codigo: CODIGO })
    await confirmarYFirmar(f, el, T.confirmar.RECHAZADA)
    firmarCuenta(http)
    expect(http.expectOne(URL).request.body).toMatchObject({ decision: 'RECHAZADA', huellaRevisada: 'b2'.repeat(32) })
  })

  it.each([
    [404, 'AP-CU18-04', T.errores.noExiste],
    [409, 'AP-CU18-12', T.errores.yaDecidida],
    [503, 'AP-GW-503', T.errores.noSePudoVer],
  ] as const)('inválido: al mirar, %i %s lo dice y no muestra datos', async (status, codigo, mensaje) => {
    const { f, el } = await abrir()
    llenar(f, { cuenta: CUENTA })
    boton(el, T.mirar)!.click()
    http.expectOne(URL).flush({ codigo, mensaje: 'crudo', trazaId: 't' }, { status, statusText: 'x' })
    await f.whenStable()
    f.detectChanges()
    expect(el.textContent).toContain(mensaje)
    expect(el.querySelector('[data-testid=datos-de-la-cuenta]')).toBeNull()
  })

  it('sin VERIFICACION_RESOLVER lo dice (el servidor igual decide)', async () => {
    TestBed.inject(Sesion).abrir('t', ['CUMPLIMIENTO_ALERTAS'], 'ANALISTA', 'op-2')
    const { el } = await abrir()
    expect(el.textContent).toContain(T.errores.sinSesionDeOperador)
  })
})
