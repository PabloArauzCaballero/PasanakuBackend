import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { traducirErrorDeGobierno } from './errores-de-gobierno'
import { DesafioEnCurso } from './desafio-en-curso'
import { AtaduraInvalida, problemaDeAtadura, type AtaduraDeDinero } from './paso-de-seguridad-v2'

/**
 * **Contra un DOBLE de identidad** (regla 65): el contrato es `identidad.yaml` 1.1.0 de EJEC-13 (`EntradaDesafioDeStepUp`
 * con `audiencia/acto/recurso/monto/moneda`), todavía no integrado en esta rama. Tres niveles: correcto, límite, inválido.
 * No prueba integración con el servicio real: eso queda para cuando EJEC-13 esté en nice-mayer.
 */
const GW = 'http://gw/api/v1'
const ORDEN = '2E4C38BF-2985-4B9D-87C9-332257D1445C'
const EVIDENCIA = 'e'.repeat(40)
const RETIRO: AtaduraDeDinero = { acto: 'APROBAR_RETIRO', recurso: ORDEN, monto: '150.00', moneda: 'BOB' }

describe('paso de seguridad v2 · [contra doble de identidad 1.1.0]', () => {
  let http: HttpTestingController
  let cliente: HttpClient
  beforeEach(() => {
    olvidarIntentos()
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting()],
    })
    http = TestBed.inject(HttpTestingController)
    cliente = TestBed.inject(HttpClient)
  })

  function pedir(a: AtaduraDeDinero) {
    return firstValueFrom(new DesafioEnCurso(cliente, GW).evidencia(a, '123456'))
  }

  function responderDesafio(): void {
    http.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd1', expiraEn: '2026-12-02T10:05:00Z' })
  }

  describe('correcto', () => {
    it('abre el desafío con los cinco campos tal cual y la audiencia del acto, y devuelve la evidencia', async () => {
      const p = pedir(RETIRO)
      const desafio = http.expectOne(`${GW}/sesiones/desafios`)
      expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-nucleo-financiero', acto: 'APROBAR_RETIRO', recurso: ORDEN.toLowerCase(), monto: '150.00', moneda: 'BOB' })
      expect(desafio.request.headers.has('Idempotency-Key')).toBe(true)
      desafio.flush({ desafioId: 'd1', expiraEn: '2026-12-02T10:05:00Z' })
      const verificacion = http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
      expect(verificacion.request.body).toEqual({ factor: { tipo: 'TOTP', valor: '123456' } })
      verificacion.flush({ evidencia: EVIDENCIA, expiraEn: '2026-12-02T10:05:00Z', jti: 'j1' })
      await expect(p).resolves.toBe(EVIDENCIA)
    })

    it('los actos de entregas van con la audiencia de entregas', async () => {
      const p = pedir({ acto: 'AUTORIZAR_ENTREGA', recurso: ORDEN, monto: '1200.00', moneda: 'USD' })
      const desafio = http.expectOne(`${GW}/sesiones/desafios`)
      expect(desafio.request.body).toMatchObject({ audiencia: 'aportaya-entregas', acto: 'AUTORIZAR_ENTREGA', monto: '1200.00', moneda: 'USD' })
      desafio.flush({ desafioId: 'd2', expiraEn: 'x' })
      http.expectOne(`${GW}/sesiones/desafios/d2/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j2' })
      await expect(p).resolves.toBe(EVIDENCIA)
    })
  })

  describe('límite', () => {
    it.each(['999999999999.99', '0.01', '0.00'])('acepta el monto %s en el borde del patrón del contrato', (monto) => {
      expect(problemaDeAtadura({ ...RETIRO, monto })).toBeNull()
    })

    it('rechaza 13 enteros (fuera del borde) sin tocar la red', async () => {
      await expect(pedir({ ...RETIRO, monto: '1000000000000.00' })).rejects.toBeInstanceOf(AtaduraInvalida)
      http.expectNone(`${GW}/sesiones/desafios`)
    })

    it('desafío vencido o ya usado (AP-CU04-08) → el error va al campo del código', async () => {
      const p = pedir(RETIRO)
      responderDesafio()
      http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ codigo: 'AP-CU04-08' }, { status: 422, statusText: 'x' })
      const e = traducirErrorDeGobierno(await p.catch((x: unknown) => x), 'g')
      expect(e.campo).toBe('codigo')
      expect(e.mensaje).toMatch(/venció/)
    })
  })

  describe('inválido', () => {
    it.each([
      ['monto', { ...RETIRO, monto: '1.5' }],
      ['monto', { ...RETIRO, monto: '-150.00' }],
      ['recurso', { ...RETIRO, recurso: 'no-es-uuid' }],
      ['acto', { ...RETIRO, acto: 'TRANSFERIR_A_TERCERO' as never }],
      // H5.S1.M3: un acto de gobierno es válido, pero no con monto (aud aportaya-identidad, sin monto ni moneda).
      ['monto', { ...RETIRO, acto: 'CREAR_ROL' as never }],
      ['moneda', { ...RETIRO, moneda: 'EUR' as never }],
    ] as const)('atadura con %s fuera de contrato → rechazo local, sin desafío', async (motivo, a) => {
      const e = await pedir(a).catch((x: unknown) => x)
      expect(e).toBeInstanceOf(AtaduraInvalida)
      expect((e as AtaduraInvalida).motivo).toBe(motivo)
      http.expectNone(`${GW}/sesiones/desafios`)
    })

    it('identidad rechaza la atadura (422 AP-CU04-12) → error traducido, sin verificación', async () => {
      const p = pedir(RETIRO)
      http.expectOne(`${GW}/sesiones/desafios`).flush({ codigo: 'AP-CU04-12' }, { status: 422, statusText: 'x' })
      const e = (await p.catch((x: unknown) => x)) as ErrorTraducido
      expect(e).toMatchObject({ codigo: 'AP-CU04-12', estado: 422 })
      expect(traducirErrorDeGobierno(e, 'g').campo).toBe('codigo')
      http.expectNone(`${GW}/sesiones/desafios/d1/verificacion`)
    })

    it.each([401, 403])('sin sesión o sin sesión de operador (%s) → error, sin evidencia', async (estado) => {
      const p = pedir(RETIRO)
      http.expectOne(`${GW}/sesiones/desafios`).flush({ codigo: estado === 403 ? 'AP-SEG-01' : undefined }, { status: estado, statusText: 'x' })
      await expect(p).rejects.toMatchObject({ estado })
    })

    it('código equivocado (AP-CU04-04) → al campo del código', async () => {
      const p = pedir(RETIRO)
      responderDesafio()
      http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ codigo: 'AP-CU04-04' }, { status: 422, statusText: 'x' })
      expect(traducirErrorDeGobierno(await p.catch((x: unknown) => x), 'g').campo).toBe('codigo')
    })
  })
})
