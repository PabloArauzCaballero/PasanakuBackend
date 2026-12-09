import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { DineroMonedaEnum } from 'clientes/angular/nucleo-financiero/model/dinero'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { configurar, GW, responder } from '../comun/bandeja.apoyo'
import { FichaDeRecarga } from './ficha-de-recarga'

/** Accesibilidad (axe) de la ficha de una recarga: con datos y discrepancias, sin asiento en una acreditada, y con error. */
const ID = 'aaaaaaaa-0000-4000-8000-000000000001'
const URL = `${GW}/billetera/recargas/${ID}/operacion`
const d = (monto: string) => ({ monto, moneda: DineroMonedaEnum.Bob })
const ORDEN = {
  ordenRecargaId: ID,
  cuentaBilleteraId: 'aaaaaaaa-0000-4000-8000-000000000002',
  estado: 'ACREDITADA',
  medio: 'QR',
  bruto: d('500.00'),
  acreditara: d('495.00'),
  solicitadaEn: '2026-12-08T12:00:00Z',
  expiraEn: '2026-12-08T12:30:00Z',
  acreditadaEn: '2026-12-08T12:05:00Z',
}

describe('FichaDeRecarga · accesibilidad', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function montar() {
    TestBed.inject(Sesion).abrir('t', ['RECARGA_VER'], 'r')
    const f = TestBed.createComponent(FichaDeRecarga)
    f.componentRef.setInput('ordenId', ID)
    f.detectChanges()
    await f.whenStable()
    return f
  }

  it('con datos y discrepancias: sin violaciones', async () => {
    const f = await montar()
    await responder(f, http.expectOne(URL), {
      orden: ORDEN,
      asientoContableId: 'cccccccc-0000-4000-8000-000000000003',
      discrepancias: [{ tipo: 'MONTO_DISTINTO', detectadaEn: '2026-12-08T12:10:00Z' }],
    })
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('acreditada sin asiento (descuadre): sin violaciones', async () => {
    const f = await montar()
    await responder(f, http.expectOne(URL), { orden: ORDEN, asientoContableId: null, discrepancias: [] })
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('con el error del servidor: sin violaciones', async () => {
    const f = await montar()
    await responder(f, http.expectOne(URL), { codigo: 'AP-GW-500', mensaje: 'x', trazaId: 't' }, 500)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })
})
