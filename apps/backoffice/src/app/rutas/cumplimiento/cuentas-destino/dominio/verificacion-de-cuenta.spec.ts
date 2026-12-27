import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import { erroresInterceptor } from '../../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../../nucleo/idempotencia.interceptor'
import { FirmaAtada } from '../../../sistemas/dominio/firma-atada'
import { textosCuentaDestino } from '../textos'
import { ataduraDeCuenta, crearVerificarCuenta, problemaDeEntrada, rechazoDeCuenta, rechazoParaFirma, type SalidaVerificacionOperador } from './verificacion-de-cuenta'

/**
 * P-25 **contra DOBLE** (regla 65): el contrato es `entregas.yaml` 2.10.0 de EJEC-10 (`verificarCuentaPorOperador`, sin
 * integrar) y el acto `VERIFICAR_CUENTA_DESTINO` del enum REAL de identidad 1.2.0 (integrada). El doble es
 * `HttpTestingController` respondiendo lo que ese contrato promete. Tres niveles: correcto, límite, inválido. No prueba la
 * integración con entregas ni identidad corriendo: queda pendiente hasta integrar EJEC-10.
 */
const GW = 'http://gw/api/v1'
const CUENTA = 'C0FFEE00-1111-4222-8333-444455556666'
const URL = `${GW}/cuentas-bancarias/${CUENTA.toLowerCase()}/verificacion-operador`
const HUELLA = 'a1'.repeat(32)
const EVIDENCIA = 'v'.repeat(40)
const MOTIVO = 'Extracto del banco a nombre del titular'
const T = textosCuentaDestino.errores
const decidida = (esNueva: boolean): SalidaVerificacionOperador => ({ cuentaId: CUENTA.toLowerCase(), verificacionId: '9a000000-0000-4000-8000-000000000001', estado: 'VERIFICADA', disponibleDesde: '2026-12-04T10:00:00Z', esNueva })

describe('P-25 · verificación de cuenta destino por operador · [contra doble de entregas 2.10.0 e identidad]', () => {
  let http: HttpTestingController
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
  })

  /** Firma (desafío atado + código) y decide, como lo hará la pantalla. */
  function decidir(decision: 'VERIFICADA' | 'RECHAZADA', firma?: FirmaAtada) {
    return TestBed.runInInjectionContext(() => {
      const f = firma ?? new FirmaAtada()
      f.escribir('123456')
      const verificar = crearVerificarCuenta()
      return { firma: f, p: firstValueFrom(f.firmar(ataduraDeCuenta(CUENTA), (evidenciaMfa) => verificar(CUENTA, { decision, motivo: MOTIVO, evidenciaMfa, huellaRevisada: HUELLA }))) }
    })
  }
  function stepUp(): void {
    const d = http.expectOne(`${GW}/sesiones/desafios`)
    expect(d.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-entregas', acto: 'VERIFICAR_CUENTA_DESTINO', recurso: CUENTA.toLowerCase() })
    d.flush({ desafioId: 'd1', expiraEn: 'x' })
    http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j1' })
  }

  describe('correcto', () => {
    it('firma VERIFICAR_CUENTA_DESTINO sobre la cuenta, sin monto, y manda la decisión con la evidencia y una Idempotency-Key', async () => {
      const { p } = decidir('VERIFICADA')
      stepUp()
      const req = http.expectOne(URL)
      expect(req.request.method).toBe('POST')
      expect(req.request.body).toEqual({ decision: 'VERIFICADA', motivo: MOTIVO, evidenciaMfa: EVIDENCIA, huellaRevisada: HUELLA })
      expect(req.request.headers.get('Idempotency-Key')).toBeTruthy()
      req.flush(decidida(true), { status: 201, statusText: 'Created' })
      await expect(p).resolves.toMatchObject({ estado: 'VERIFICADA', esNueva: true })
    })
  })

  describe('límite', () => {
    it('motivo de 10 y de 300 caracteres pasan; la cuenta en mayúsculas o con espacios se normaliza', () => {
      expect(problemaDeEntrada(` ${CUENTA} `, 'RECHAZADA', 'x'.repeat(10))).toBeNull()
      expect(problemaDeEntrada(CUENTA, 'VERIFICADA', 'x'.repeat(300))).toBeNull()
      expect(ataduraDeCuenta(` ${CUENTA} `)).toEqual({ acto: 'VERIFICAR_CUENTA_DESTINO', recurso: CUENTA.toLowerCase() })
    })

    it('sin respuesta, el reintento reusa la evidencia y la MISMA clave; el servidor devuelve la decisión guardada (200, esNueva=false)', async () => {
      const primero = decidir('VERIFICADA')
      stepUp()
      const r1 = http.expectOne(URL)
      const clave = r1.request.headers.get('Idempotency-Key')
      r1.flush(null, { status: 503, statusText: 'x' })
      const e = (await primero.p.then(() => null, (x: unknown) => x)) as ErrorTraducido
      expect(primero.firma.fallo(e, rechazoParaFirma, T.ataduraLocal)).toEqual({ tipo: 'sinConfirmar' })
      const segundo = decidir('VERIFICADA', primero.firma)
      http.expectNone(`${GW}/sesiones/desafios`)
      const r2 = http.expectOne(URL)
      expect(r2.request.headers.get('Idempotency-Key')).toBe(clave)
      expect(r2.request.body.evidenciaMfa).toBe(EVIDENCIA)
      r2.flush(decidida(false))
      await expect(segundo.p).resolves.toMatchObject({ esNueva: false })
    })
  })

  describe('inválido', () => {
    it.each([
      ['cuentaId', 'cuenta-1', 'VERIFICADA', MOTIVO],
      ['decision', CUENTA, '', MOTIVO],
      ['motivo', CUENTA, 'RECHAZADA', 'x'.repeat(9)],
      ['motivo', CUENTA, 'RECHAZADA', 'x'.repeat(301)],
    ] as const)('entrada con %s fuera de contrato se detecta antes de la red', (campo, cuenta, decision, motivo) => {
      expect(problemaDeEntrada(cuenta, decision, motivo)).toBe(campo)
      http.expectNone(`${GW}/sesiones/desafios`)
    })

    it.each([
      [422, 'AP-CU18-09', { mensaje: T.codigoInvalido, campo: 'codigo' }],
      [422, 'AP-CU18-08', { mensaje: T.codigoFalta, campo: 'codigo' }],
      [422, 'AP-CU18-13', { mensaje: T.motivo, campo: 'motivo' }],
      [422, 'AP-CU18-10', { mensaje: T.titular }],
      [404, 'AP-CU18-04', { mensaje: T.noExiste, campo: 'cuentaId' }],
      [403, 'AP-CU18-15', { mensaje: T.quienRechazoNoRevisa }],
      [403, 'AP-CU18-11', { mensaje: T.sinSesionDeOperador }],
      [409, 'AP-CU18-16', { mensaje: T.claveUsada }],
      [409, 'AP-CU18-20', { mensaje: T.cambio }],
      [409, 'AP-CU18-12', { mensaje: T.yaDecidida }],
    ] as const)('el servidor responde %i %s → rechazo traducido a su campo, evidencia descartada', async (estado, codigo, esperado) => {
      const { firma, p } = decidir('RECHAZADA')
      stepUp()
      http.expectOne(URL).flush({ codigo, mensaje: 'crudo del servidor', trazaId: 't' }, { status: estado, statusText: 'x' })
      const e = (await p.then(() => null, (x: unknown) => x)) as ErrorTraducido
      expect(e.codigo).toBe(codigo)
      expect(rechazoDeCuenta(e)).toEqual(esperado)
      expect(rechazoDeCuenta(e).mensaje).not.toContain('crudo')
      expect(firma.fallo(e, rechazoParaFirma, T.ataduraLocal).tipo).toBe('rechazado')
      expect(firma.conEvidencia()).toBe(false)
    })

    it('identidad rechaza la atadura (422 AP-CU04-12, p. ej. mientras el acto no esté en su enum) → no llega a entregas', async () => {
      const { p } = decidir('VERIFICADA')
      http.expectOne(`${GW}/sesiones/desafios`).flush({ codigo: 'AP-CU04-12', mensaje: 'x', trazaId: 't' }, { status: 422, statusText: 'x' })
      const e = (await p.then(() => null, (x: unknown) => x)) as ErrorTraducido
      expect(e.codigo).toBe('AP-CU04-12')
      http.expectNone(URL)
    })
  })
})
