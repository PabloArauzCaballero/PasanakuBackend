import { TestBed } from '@angular/core/testing'
import { HttpTestingController } from '@angular/common/http/testing'
import { of, throwError } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import { FirmaAtada } from '../../../sistemas/dominio/firma-atada'
import { CODIGO, ENTREGA, EVIDENCIA, firmarEntrega, GW, prepararMesa, rechazo, sinRespuesta, vista } from '../mesa.apoyo'
import { ConsultaDeEntrega } from './consulta-de-entrega'
import { ataduraDeEntrega, crearMesaDeEntrega, type VistaDeEntregaParaFirmar } from './cu22-cu28-mesa-de-entrega'
import { EnvioDeMesa } from './envio-de-mesa'

/**
 * B-59 · la firma de la mesa con step-up v2, **contra doble** de `entregas.yaml` 2.10.0 (EJEC-10) e `identidad.yaml` 1.2.0
 * (EJEC-13), no integrados en esta rama (regla 65). Tres niveles: correcto, límite, inválido.
 */
describe('Mesa de entrega · firma atada [contra doble de entregas 2.10.0 e identidad 1.2.0]', () => {
  let http: HttpTestingController
  beforeEach(() => {
    ;({ http } = prepararMesa())
  })
  const enContexto = <T>(f: () => T): T => TestBed.runInInjectionContext(f)

  describe('correcto', () => {
    it('la atadura es la entrega y su NETO', () => {
      expect(ataduraDeEntrega(vista() as VistaDeEntregaParaFirmar, 'AUTORIZAR_ENTREGA')).toEqual({ acto: 'AUTORIZAR_ENTREGA', recurso: ENTREGA, monto: '1180.00', moneda: 'BOB' })
    })

    it('consulta GET /entregas/{id} y autoriza con { evidenciaMfa } firmado sobre ese neto', async () => {
      const mesa = enContexto(crearMesaDeEntrega)
      const consulta = new ConsultaDeEntrega(mesa.consultar)
      const p = consulta.cargar(ENTREGA)
      http.expectOne((r) => r.method === 'GET' && r.url === `${GW}/entregas/${ENTREGA}`).flush(vista())
      const v = (await p)!
      expect(consulta.estado()).toBe('hallada')
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const envio = new EnvioDeMesa<unknown>()
      envio.enviarFirmado(firma, ataduraDeEntrega(v, 'AUTORIZAR_ENTREGA'), (e) => mesa.autorizar(ENTREGA, e), 'local')
      firmarEntrega(http, 'AUTORIZAR_ENTREGA')
      const a = http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`)
      expect(a.request.body).toEqual({ evidenciaMfa: EVIDENCIA })
      a.flush({ entregaId: ENTREGA, estado: 'AUTORIZADA', autorizadaPor: 'x' })
      expect(envio.estado()).toBe('confirmado')
    })
  })

  describe('límite', () => {
    it('neto en el borde del contrato (999999999999.99) se firma tal cual', () => {
      expect(ataduraDeEntrega(vista('999999999999.99') as VistaDeEntregaParaFirmar, 'EMITIR_DESEMBOLSO').monto).toBe('999999999999.99')
    })

    it('respuesta perdida: la evidencia se conserva y el reintento no abre otro desafío', () => {
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const mesa = enContexto(crearMesaDeEntrega)
      const envio = new EnvioDeMesa<unknown>()
      const v = vista() as VistaDeEntregaParaFirmar
      envio.enviarFirmado(firma, ataduraDeEntrega(v, 'AUTORIZAR_ENTREGA'), (e) => mesa.autorizar(ENTREGA, e), 'local')
      firmarEntrega(http, 'AUTORIZAR_ENTREGA')
      sinRespuesta(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`))
      expect(envio.estado()).toBe('sinConfirmar')
      expect(firma.conEvidencia()).toBe(true)
      envio.enviarFirmado(firma, ataduraDeEntrega(v, 'AUTORIZAR_ENTREGA'), (e) => mesa.autorizar(ENTREGA, e), 'local')
      http.expectNone(`${GW}/sesiones/desafios`)
      expect(http.expectOne(`${GW}/entregas/${ENTREGA}/autorizacion`).request.body).toEqual({ evidenciaMfa: EVIDENCIA })
    })

    it('desafío vencido (AP-CU04-08) → al campo del código, sin autorizar', () => {
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const envio = new EnvioDeMesa<unknown>()
      envio.enviarFirmado(firma, ataduraDeEntrega(vista() as VistaDeEntregaParaFirmar, 'AUTORIZAR_ENTREGA'), () => of({}), 'local')
      http.expectOne(`${GW}/sesiones/desafios`).flush({ desafioId: 'd1', expiraEn: 'x' })
      rechazo(http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`), 422, 'AP-CU04-08')
      expect(firma.error()).toContain('venció')
      expect(envio.erroresDelServidor()['codigo']).toBeUndefined()
    })
  })

  describe('inválido', () => {
    it.each([
      [404, 'noEsta'],
      [503, 'noDisponible'],
      [500, 'error'],
      [403, 'error'],
    ] as const)('consulta con %s → %s y sin entrega no hay firma', async (status, estado) => {
      const consulta = new ConsultaDeEntrega(enContexto(crearMesaDeEntrega).consultar)
      const p = consulta.cargar(ENTREGA)
      rechazo(http.expectOne(`${GW}/entregas/${ENTREGA}`), status, status === 503 ? 'AP-CU22-20' : 'X')
      expect(await p).toBeNull()
      expect(consulta.estado()).toBe(estado)
    })

    it.each(['AP-CU22-14', 'AP-CU28-11', 'AP-CU22-13'])('%s (evidencia ausente o de otro acto/entrega/monto) → al código, código borrado', (codigo) => {
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const envio = new EnvioDeMesa<unknown>()
      envio.enviarFirmado(firma, ataduraDeEntrega(vista() as VistaDeEntregaParaFirmar, 'EMITIR_DESEMBOLSO'), () => throwError(() => ({ mensaje: 'crudo', codigo, estado: 422 })), 'local')
      firmarEntrega(http, 'EMITIR_DESEMBOLSO')
      expect(envio.estado()).toBe('rechazado')
      expect(firma.error()).toMatch(/código|segundo factor/)
      expect(firma.codigo()).toBe('')
      expect(envio.aviso()).toBe('')
    })

    it('403 AP-CU22-22 (no es sesión de operador) → aviso accionable, nunca el crudo', () => {
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const envio = new EnvioDeMesa<unknown>()
      envio.enviarFirmado(firma, ataduraDeEntrega(vista() as VistaDeEntregaParaFirmar, 'AUTORIZAR_ENTREGA'), () => throwError(() => ({ mensaje: 'crudo', codigo: 'AP-CU22-22', estado: 403 })), 'local')
      firmarEntrega(http, 'AUTORIZAR_ENTREGA')
      expect(envio.aviso()).toContain('sesión de operador')
    })

    it('neto mal formado del servidor → rechazo local con aviso, sin desafío', () => {
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const envio = new EnvioDeMesa<unknown>()
      envio.enviarFirmado(firma, ataduraDeEntrega(vista('1180') as VistaDeEntregaParaFirmar, 'AUTORIZAR_ENTREGA'), () => of({}), 'aviso-local')
      http.expectNone(`${GW}/sesiones/desafios`)
      expect(envio.estado()).toBe('rechazado')
      expect(envio.aviso()).toBe('aviso-local')
    })

    it('B3 de REV-15: AP-CU04-12 (atadura distinta) va como aviso de la tarjeta, no al campo del código, y pide releer', () => {
      const firma = enContexto(() => new FirmaAtada())
      firma.codigo.set(CODIGO)
      const envio = new EnvioDeMesa<unknown>()
      let relecturas = 0
      envio.enviarFirmado(firma, ataduraDeEntrega(vista() as VistaDeEntregaParaFirmar, 'AUTORIZAR_ENTREGA'), () => throwError(() => ({ estado: 422, codigo: 'AP-CU04-12', mensaje: 'CRUDO' })), 'local', () => relecturas++)
      firmarEntrega(http, 'AUTORIZAR_ENTREGA')
      expect(envio.estado()).toBe('rechazado')
      expect(envio.aviso()).toContain('no coincide con los datos de esta entrega')
      expect(envio.erroresDelServidor()['codigo']).toBeUndefined()
      expect(firma.error()).toBe('')
      expect(firma.codigo()).toBe('')
      expect(relecturas).toBe(1)
    })
  })
})
