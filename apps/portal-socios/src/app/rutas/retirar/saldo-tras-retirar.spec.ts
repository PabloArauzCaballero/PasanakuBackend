import { TestBed } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { estabilizar, fallar, pedido } from '../../../../pruebas/entorno'
import { error } from '../../../../pruebas/doble/comunes'
import { billetera, evidencia, retiro } from '../../../../pruebas/doble/nucleo'
import { BILLETERA, RETIROS, VERIFICACION, boton, escribirCodigo, hastaElCodigo, montar } from '../../../../pruebas/retiro'

describe('El saldo después de retirar (CU-149)', () => {
  it('tras confirmar, el disponible se vuelve a leer solo; si esa lectura falla, el comprobante sigue a la vista y el saldo viejo no', async () => {
    for (const falla of [false, true]) {
      TestBed.resetTestingModule()
      const { ctrl, el } = await montar()
      await hastaElCodigo(el, ctrl)
      await escribirCodigo(el, '123456')
      boton(el, 'Confirmar retiro')?.click()
      await estabilizar()
      pedido(ctrl, 'POST', VERIFICACION).flush(evidencia)
      await estabilizar()
      pedido(ctrl, 'POST', RETIROS).flush(retiro)
      await estabilizar()
      const relectura = pedido(ctrl, 'GET', BILLETERA)
      if (falla) fallar(relectura, 503, error('AP-CU148-02'))
      else relectura.flush({ ...billetera.ok, disponible: { monto: '1340.50', moneda: 'BOB' } })
      await estabilizar()
      expect(el.textContent).toContain('Pedimos tu retiro')
      expect(el.textContent).not.toMatch(/1\.?840,50/)
      if (!falla) expect(el.querySelector('ap-tarjeta-kpi')!.textContent).toMatch(/1\.?340,50/)
      ctrl.expectNone((r) => r.method === 'GET' && r.url.endsWith(BILLETERA))
    }
  })
})
