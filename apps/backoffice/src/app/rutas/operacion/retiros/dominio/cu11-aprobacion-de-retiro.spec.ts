import { describe, expect, it } from 'vitest'
import { problemaDeAtadura } from '../../../sistemas/dominio/paso-de-seguridad-v2'
import { textosRetiros } from '../textos'
import { ataduraDeRetiro, rechazoDeRetiro } from './cu11-aprobacion-de-retiro'
import type { RetiroEnRevision } from './cu11-retiros-en-revision'

/**
 * CU-11 · la firma de un retiro atada (step-up v2). **Contra el contrato-espejo** de nucleo-financiero 1.8.0 (EJEC-10,
 * no integrado): `monto`/`moneda` = lo solicitado; AP-CU11-02/07 son rechazos del segundo factor (regla 65, tres niveles).
 */
const ORDEN = '2e4c38bf-2985-4b9d-87c9-332257d1445c'
const retiro = (monto: string): RetiroEnRevision =>
  ({
    ordenRetiroId: ORDEN,
    cuentaBilleteraId: 'b1',
    solicitadaPor: 'p1',
    solicitado: { monto, moneda: 'BOB' },
    costo: { monto: '5.00', moneda: 'BOB' },
    neto: { monto: '145.00', moneda: 'BOB' },
    mfaVerificado: true,
    solicitadaEn: '2026-12-02T10:00:00Z',
    puedeDecidir: true,
  }) as RetiroEnRevision

describe('CU-11 · atadura y rechazos del step-up v2 [contra contrato-espejo nucleo 1.7.0]', () => {
  describe('correcto', () => {
    it('autorizar firma APROBAR_RETIRO sobre la orden por lo SOLICITADO (no el neto)', () => {
      expect(ataduraDeRetiro(retiro('150.00'), 'AUTORIZADA')).toEqual({ acto: 'APROBAR_RETIRO', recurso: ORDEN, monto: '150.00', moneda: 'BOB' })
    })
    it('rechazar también es una firma: RECHAZAR_RETIRO', () => {
      expect(ataduraDeRetiro(retiro('150.00'), 'RECHAZADA').acto).toBe('RECHAZAR_RETIRO')
    })
  })

  describe('límite', () => {
    it('el monto máximo del contrato pasa la validación de atadura', () => {
      expect(problemaDeAtadura(ataduraDeRetiro(retiro('999999999999.99'), 'AUTORIZADA'))).toBeNull()
    })
    it('desafío vencido (AP-CU04-08) → al campo del código', () => {
      expect(rechazoDeRetiro({ mensaje: 'x', codigo: 'AP-CU04-08', estado: 422 })).toMatchObject({ campo: 'codigo' })
    })
  })

  describe('inválido', () => {
    it('un monto mal formado del servidor no se firma (la atadura no pasa)', () => {
      expect(problemaDeAtadura(ataduraDeRetiro(retiro('150'), 'AUTORIZADA'))).toBe('monto')
    })
    it.each([
      ['AP-CU11-02', textosRetiros.stepUp.falta],
      ['AP-CU11-07', textosRetiros.stepUp.invalida],
    ])('%s (evidencia ausente, de otro acto, orden o monto) → al campo del código', (codigo, mensaje) => {
      expect(rechazoDeRetiro({ mensaje: 'crudo', codigo, estado: 422 })).toEqual({ mensaje, campo: 'codigo' })
    })
    it('AP-CU04-12 (atadura rechazada por identidad) → al campo del código', () => {
      expect(rechazoDeRetiro({ mensaje: 'crudo', codigo: 'AP-CU04-12', estado: 422 }).campo).toBe('codigo')
    })
    it('403 de sesión que no es de operador (AP-CU11-17) → mensaje general accionable, nunca el crudo', () => {
      expect(rechazoDeRetiro({ mensaje: 'crudo', codigo: 'AP-CU11-17', estado: 403 })).toEqual({ mensaje: textosRetiros.stepUp.sinSesionDeOperador })
    })
    it('los rechazos de siempre se conservan (autoaprobación, ya resuelta, inexistente)', () => {
      expect(rechazoDeRetiro({ mensaje: 'x', codigo: 'AP-CU11-10', estado: 422 }).mensaje).toBe(textosRetiros.autoaprobacion)
      expect(rechazoDeRetiro({ mensaje: 'x', estado: 409 }).mensaje).toBe(textosRetiros.yaResuelta)
      expect(rechazoDeRetiro({ mensaje: 'x', estado: 404 }).mensaje).toBe(textosRetiros.noExiste)
    })
  })
})
