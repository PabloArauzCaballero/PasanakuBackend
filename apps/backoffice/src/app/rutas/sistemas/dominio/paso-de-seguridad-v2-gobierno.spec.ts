import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { DesafioEnCurso } from './desafio-en-curso'
import { AtaduraInvalida, AUDIENCIA_SIN_MONTO, esAlta, problemaDeAtadura, type Atadura, type AtaduraSinMonto } from './paso-de-seguridad-v2'

/**
 * Step-up v2 de los actos de GOBIERNO de identidad (H5.S1.M3). Contrato REAL integrado: `identidad.yaml` 1.1.0
 * (`EntradaDesafioDeStepUp`, EJEC-13 en nice-mayer `8a1a6ba4f`) y `ActoDeGobierno.java` (qué actos llevan recurso).
 * El servidor se representa con `HttpTestingController` (prueba unitaria): la integración con identidad corriendo no
 * se ejercita acá. Tres niveles: correcto, límite, inválido.
 */
const GW = 'http://gw/api/v1'
const ROL = '7B1C38BF-2985-4B9D-87C9-332257D1445C'
const EVIDENCIA = 'g'.repeat(40)

describe('paso de seguridad v2 · actos de gobierno (identidad 1.1.0)', () => {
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

  const pedir = (a: Atadura) => firstValueFrom(new DesafioEnCurso(cliente, GW).evidencia(a, '123456'))

  describe('correcto', () => {
    it('un acto sobre algo existente abre el desafío con aud de identidad, el acto y el recurso, sin monto ni moneda', async () => {
      const p = pedir({ acto: 'EDITAR_ROL', recurso: ROL })
      const desafio = http.expectOne(`${GW}/sesiones/desafios`)
      expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto: 'EDITAR_ROL', recurso: ROL.toLowerCase() })
      expect(desafio.request.headers.has('Idempotency-Key')).toBe(true)
      desafio.flush({ desafioId: 'd1', expiraEn: '2026-12-02T10:05:00Z' })
      const verificacion = http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`)
      expect(verificacion.request.body).toEqual({ factor: { tipo: 'TOTP', valor: '123456' } })
      verificacion.flush({ evidencia: EVIDENCIA, expiraEn: '2026-12-02T10:05:00Z', jti: 'j1' })
      await expect(p).resolves.toBe(EVIDENCIA)
    })

    it('confirmar un reclamo de entrega (no es de gobierno) va a conversaciones con recurso, monto y moneda', async () => {
      const p = pedir({ acto: 'CONFIRMAR_RECLAMO_DE_ENTREGA', recurso: ROL, monto: '10.00', moneda: 'BOB' })
      const desafio = http.expectOne(`${GW}/sesiones/desafios`)
      expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-conversaciones', acto: 'CONFIRMAR_RECLAMO_DE_ENTREGA', recurso: ROL.toLowerCase(), monto: '10.00', moneda: 'BOB' })
      desafio.flush({ desafioId: 'd4', expiraEn: 'x' })
      http.expectOne(`${GW}/sesiones/desafios/d4/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j4' })
      await expect(p).resolves.toBe(EVIDENCIA)
    })

    it('un alta abre el desafío sin recurso', async () => {
      const p = pedir({ acto: 'CREAR_USUARIO_INTERNO' })
      const desafio = http.expectOne(`${GW}/sesiones/desafios`)
      expect(desafio.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto: 'CREAR_USUARIO_INTERNO' })
      desafio.flush({ desafioId: 'd2', expiraEn: 'x' })
      http.expectOne(`${GW}/sesiones/desafios/d2/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j2' })
      await expect(p).resolves.toBe(EVIDENCIA)
    })
  })

  describe('límite', () => {
    it('los 21 actos de gobierno del contrato están, y solo las 3 altas van sin recurso', () => {
      const actos = Object.keys(AUDIENCIA_SIN_MONTO) as AtaduraSinMonto['acto'][]
      expect(actos).toHaveLength(21)
      expect(actos).toEqual(expect.arrayContaining(['VERIFICAR_RECUPERACION_DE_PERSONA', 'APROBAR_RECUPERACION_DE_PERSONA']))
      expect(actos.filter(esAlta).sort()).toEqual(['CREAR_ROL', 'CREAR_USUARIO_INTERNO', 'REGISTRAR_CUENTA_DE_SERVICIO'])
      for (const acto of actos) expect(problemaDeAtadura(esAlta(acto) ? { acto } : { acto, recurso: ROL })).toBeNull()
    })

    it('el recurso en mayúsculas viaja en minúsculas (el mismo uuid de la ruta)', () => {
      void pedir({ acto: 'REVOCAR_CUENTA_DE_SERVICIO', recurso: ROL })
      const desafio = http.expectOne(`${GW}/sesiones/desafios`)
      expect(desafio.request.body.recurso).toBe(ROL.toLowerCase())
      desafio.flush({ desafioId: 'd3', expiraEn: 'x' })
      http.expectOne(`${GW}/sesiones/desafios/d3/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: 'x', jti: 'j3' })
    })
  })

  describe('inválido', () => {
    const sinRed = async (a: Atadura, motivo: AtaduraInvalida['motivo']) => {
      const e = await pedir(a).catch((x: unknown) => x)
      expect(e).toBeInstanceOf(AtaduraInvalida)
      expect((e as AtaduraInvalida).motivo).toBe(motivo)
      http.expectNone(`${GW}/sesiones/desafios`)
    }
    it('un alta con recurso → rechazo local, sin desafío', () => sinRed({ acto: 'CREAR_ROL', recurso: ROL }, 'recurso'))
    it('un acto con recurso sin recurso → rechazo local', () => sinRed({ acto: 'ASIGNAR_ROL' }, 'recurso'))
    it('un recurso que no es uuid → rechazo local', () => sinRed({ acto: 'DAR_DE_BAJA_OPERADOR', recurso: 'operador-1' }, 'recurso'))
    it('un acto que no es del contrato → rechazo local', () => sinRed({ acto: 'BORRAR_TODO' } as unknown as Atadura, 'acto'))
    it('un acto de gobierno con monto → rechazo local', () => sinRed({ acto: 'EDITAR_ROL', recurso: ROL, monto: '1.00' } as unknown as Atadura, 'monto'))
    it('confirmar un reclamo de entrega sin monto → rechazo local', () => sinRed({ acto: 'CONFIRMAR_RECLAMO_DE_ENTREGA', recurso: ROL } as unknown as Atadura, 'monto'))
    it('un acto de dinero sin monto → rechazo local', () => sinRed({ acto: 'APROBAR_RETIRO', recurso: ROL } as unknown as Atadura, 'monto'))

    it('identidad rechaza la atadura (422 AP-CU04-12) → error traducido, sin verificación', async () => {
      const p = pedir({ acto: 'RESOLVER_MEDIDA', recurso: ROL }).then(() => null, (x: unknown) => x as ErrorTraducido)
      http.expectOne(`${GW}/sesiones/desafios`).flush({ codigo: 'AP-CU04-12', mensaje: 'atadura', trazaId: 't' }, { status: 422, statusText: 'x' })
      const e = (await p) as ErrorTraducido
      expect(e.estado).toBe(422)
      expect(e.codigo).toBe('AP-CU04-12')
      http.expectNone(`${GW}/sesiones/desafios/d1/verificacion`)
    })
  })
})
