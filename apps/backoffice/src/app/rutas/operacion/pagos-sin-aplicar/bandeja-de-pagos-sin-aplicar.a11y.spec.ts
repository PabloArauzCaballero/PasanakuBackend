import type { HttpTestingController } from '@angular/common/http/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, GW, montar, responder } from '../comun/bandeja.apoyo'
import { BandejaDePagosSinAplicar } from './bandeja-de-pagos-sin-aplicar'

const PAGO = { id: 'eeeeeeee-0000-4000-8000-000000000001', monto: { monto: '500.00', moneda: 'BOB' }, referencia: 'QR-1', motivo: 'CUOTA_CERRADA', estado: 'PENDIENTE', recibidoEn: '2026-12-25T12:00:00Z', sePuedeAplicar: true }
const PROPUESTA = { id: 'eeeeeeee-0000-4000-8000-000000000002', accion: 'ANULAR', motivo: 'El extracto no muestra ese ingreso', propuestaPor: 'aaaaaaaa-0000-4000-8000-0000000000a1', propuestaEn: '2026-12-25T13:00:00Z' }

describe('CU-173 · bandeja de pagos sin aplicar · accesibilidad', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  for (const [que, pago, abrir] of [
    ['proponer', PAGO, 'Proponer'],
    ['rechazar', { ...PAGO, propuesta: PROPUESTA }, 'Rechazar'],
  ] as const) {
    it(`sin violaciones en la lista ni con el diálogo de ${que} abierto`, async () => {
      const f = await montar(BandejaDePagosSinAplicar, ['TESORERIA_OPERAR'])
      await responder(f, http.expectOne((r) => r.url === `${GW}/pagos/sin-aplicar`), { items: [pago] })
      expect(await axe(f.nativeElement)).toHaveNoViolations()
      boton(f, abrir)!.click()
      await asentar(f)
      expect(await axe(f.nativeElement)).toHaveNoViolations()
    })
  }
})
