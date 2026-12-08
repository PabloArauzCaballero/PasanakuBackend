import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../../nucleo/gateway'
import { textosDescargos as T } from '../textos'
import { cargadorDeDescargos, crearConsultarExpediente, crearResolverDescargo, cuerpoDeResolucion, MAX_RESOLUCION, problemasDeResolucion, referenciasDelDescargo, rechazoDeResolucion, sePuedeResolver } from './descargos'

const GW = 'http://gw/api/v1'
const EXPEDIENTE = 'b3000000-0000-4000-8000-000000000011'

/** P-12 · dominio de la resolución de descargos, contra el contrato de garantía 1.6.0 **[HTTP simulado]**. Tres niveles. */
describe('descargos · P-12', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }] })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => http.verify())

  describe('correcto', () => {
    it('la cola pide página y límite al servidor y devuelve filas y total', async () => {
      const cargar = TestBed.runInInjectionContext(() => cargadorDeDescargos())
      const promesa = cargar({ pagina: 2, tamano: 25, orden: null, filtros: {} })
      const req = http.expectOne((r) => r.url === `${GW}/incumplimientos`)
      expect(req.request.method).toBe('GET')
      expect(req.request.params.get('pagina')).toBe('2')
      expect(req.request.params.get('limite')).toBe('25')
      req.flush({ items: [{ expedienteId: EXPEDIENTE }], pagina: 2, limite: 25, total: 41 })
      expect(await promesa).toEqual({ filas: [{ expedienteId: EXPEDIENTE }], total: 41 })
    })

    it('el expediente se lee por su id y la resolución viaja con el cuerpo exacto del contrato', async () => {
      const consultar = TestBed.runInInjectionContext(() => crearConsultarExpediente())
      const lectura = firstValueFrom(consultar(EXPEDIENTE))
      http.expectOne(`${GW}/incumplimientos/${EXPEDIENTE}`).flush({ expedienteId: EXPEDIENTE })
      expect(await lectura).toEqual({ expedienteId: EXPEDIENTE })

      const resolver = TestBed.runInInjectionContext(() => crearResolverDescargo())
      const envio = firstValueFrom(resolver(EXPEDIENTE, cuerpoDeResolucion('RECHAZAR', '  El comprobante no coincide  ')))
      const req = http.expectOne(`${GW}/incumplimientos/${EXPEDIENTE}/descargo/resolucion`)
      expect(req.request.method).toBe('POST')
      expect(req.request.body).toEqual({ aceptado: false, resolucion: 'El comprobante no coincide' })
      req.flush({ descargoId: 'd', estadoDelDescargo: 'RECHAZADO', estadoDelExpediente: 'EN_GESTION_COBRANZA' })
      expect((await envio).estadoDelExpediente).toBe('EN_GESTION_COBRANZA')
    })

    it('aceptar viaja como aceptado=true y solo se resuelve lo presentado o en análisis', () => {
      expect(cuerpoDeResolucion('ACEPTAR', 'Coincide').aceptado).toBe(true)
      expect(['PRESENTADO', 'EN_ANALISIS'].every(sePuedeResolver)).toBe(true)
      expect(['ACEPTADO', 'RECHAZADO'].some(sePuedeResolver)).toBe(false)
    })
  })

  describe('límite', () => {
    it('el fundamento acepta 1 y 400 caracteres y rechaza 0 y 401; los espacios no cuentan', () => {
      expect(problemasDeResolucion('ACEPTAR', 'x')).toEqual([])
      expect(problemasDeResolucion('ACEPTAR', 'x'.repeat(MAX_RESOLUCION))).toEqual([])
      expect(problemasDeResolucion('ACEPTAR', '')).toEqual(['resolucion'])
      expect(problemasDeResolucion('ACEPTAR', '   ')).toEqual(['resolucion'])
      expect(problemasDeResolucion('ACEPTAR', 'x'.repeat(MAX_RESOLUCION + 1))).toEqual(['resolucion'])
    })

    it('las referencias del descargo: lista de textos y objetos; vacía, no-lista o JSON roto no dan referencias', () => {
      expect(referenciasDelDescargo('["comprobante-1", {"tipo":"DOCUMENTO"}, "  "]')).toEqual(['comprobante-1', '{"tipo":"DOCUMENTO"}'])
      expect(referenciasDelDescargo('[]')).toEqual([])
      expect(referenciasDelDescargo('{"a":1}')).toEqual([])
      expect(referenciasDelDescargo('no es json <script>')).toEqual([])
    })

    it('un id con caracteres de ruta no escapa de la ruta del recurso', async () => {
      const consultar = TestBed.runInInjectionContext(() => crearConsultarExpediente())
      const lectura = firstValueFrom(consultar('a/b'))
      http.expectOne(`${GW}/incumplimientos/a%2Fb`).flush({})
      await lectura
    })
  })

  describe('inválido', () => {
    it('sin decisión y sin fundamento, los dos campos se señalan antes de enviar', () => {
      expect(problemasDeResolucion(null, '')).toEqual(['decision', 'resolucion'])
      expect(problemasDeResolucion('TAL VEZ', 'x')).toEqual(['decision'])
    })

    it.each([
      [{ mensaje: 'x', codigo: 'AP-CU25-05', estado: 422 }, T.errores.imputado, undefined],
      [{ mensaje: 'x', codigo: 'AP-CU25-02', estado: 422 }, T.errores.yaResuelto, undefined],
      [{ mensaje: 'x', estado: 404 }, T.errores.yaResuelto, undefined],
      [{ mensaje: 'x', estado: 409 }, T.errores.yaResuelto, undefined],
      [{ mensaje: 'x', estado: 403 }, T.errores.sinPermiso, undefined],
      [{ mensaje: 'x', estado: 400 }, T.errores.resolucionServidor, 'resolucion'],
      [{ mensaje: 'x', sinConexion: true }, T.errores.sinConfirmar, undefined],
      [{ mensaje: 'x', tiempoAgotado: true }, T.errores.sinConfirmar, undefined],
      [{ mensaje: 'cuerpo crudo del backend', estado: 500 }, T.errores.generico, undefined],
    ])('el rechazo %j se dice en palabras de la pantalla y nunca con el texto crudo', (error, mensaje, campo) => {
      const r = rechazoDeResolucion(error)
      expect(r.mensaje).toBe(mensaje)
      expect(r.campo).toBe(campo)
      expect(r.mensaje).not.toContain('crudo')
    })
  })
})
