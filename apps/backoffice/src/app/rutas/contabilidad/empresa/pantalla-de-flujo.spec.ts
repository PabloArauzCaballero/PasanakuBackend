import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { configurarListado, textoDe } from '../listado/listado.apoyo'
import { montarConsulta, responder } from './consulta.apoyo'
import { PantallaDeFlujo } from './pantalla-de-flujo'

const bob = (monto: string) => ({ monto, moneda: 'BOB' })

describe('PantallaDeFlujo', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_REPORTES'])))

  it('aceptado · muestra el saldo del libro y el proyectado, aunque sea negativo', async () => {
    const f = await montarConsulta(PantallaDeFlujo)
    await responder(f, http, '/erp/flujo-de-caja', { fecha: '2026-12-15', saldoHoySegunMayor: bob('1000.00'), vencidoPorCobrar: bob('100.00'), vencidoPorPagar: bob('0.00'), realizado: [], previsto: [{ mes: '2026-12', porCobrar: bob('0.00'), porPagar: bob('1100.00'), saldoProyectado: bob('-100.00') }] })
    expect(textoDe(f)).toContain('BOB -100.00')
    expect(textoDe(f)).toContain('Todavía no hay movimientos')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('inválido · si el libro no responde no muestra un saldo en cero', async () => {
    const f = await montarConsulta(PantallaDeFlujo)
    await responder(f, http, '/erp/flujo-de-caja', {}, 503)
    expect(textoDe(f)).toContain('Volver a intentar')
    expect(textoDe(f)).not.toContain('BOB 0.00')
  })
})
