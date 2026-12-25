import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { BandejaDePagosSinAplicar } from './bandeja-de-pagos-sin-aplicar'

const ANA = 'aaaaaaaa-0000-4000-8000-0000000000a1'
const BETO = 'bbbbbbbb-0000-4000-8000-0000000000b2'
const PAGO = {
  id: 'eeeeeeee-0000-4000-8000-000000000001',
  monto: { monto: '500.00', moneda: 'BOB' },
  referencia: 'QR-1',
  motivo: 'CUOTA_CERRADA',
  estado: 'PENDIENTE',
  recibidoEn: '2026-12-25T12:00:00Z',
  sePuedeAplicar: true,
}
const PROPUESTA = { id: 'eeeeeeee-0000-4000-8000-000000000002', accion: 'ANULAR', motivo: 'El extracto no muestra ese ingreso', propuestaPor: ANA, propuestaEn: '2026-12-25T13:00:00Z' }

describe('CU-173 · bandeja de pagos sin aplicar', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function con(items: object[], yo = BETO, permisos = ['TESORERIA_OPERAR']): Promise<ComponentFixture<BandejaDePagosSinAplicar>> {
    const f = await montar(BandejaDePagosSinAplicar, permisos)
    TestBed.inject(Sesion).abrir('t', permisos, 'r', yo)
    await responder(f, http.expectOne((r) => r.url === `${GW}/pagos/sin-aplicar`), { items })
    return f
  }
  const escribir = (f: ComponentFixture<unknown>, que: string) => {
    const area = (f.nativeElement as HTMLElement).querySelector('textarea')!
    area.value = que
    area.dispatchEvent(new Event('input'))
    f.detectChanges()
  }
  const elegir = (f: ComponentFixture<unknown>, etiqueta: string) => {
    const radio = [...(f.nativeElement as HTMLElement).querySelectorAll('label')].find((l) => (l.textContent ?? '').includes(etiqueta))!
    radio.click()
    f.detectChanges()
  }

  it('correcto: muestra por qué no se aplicó y deja proponer; al enviarlo avisa que falta otra persona y recarga', async () => {
    const f = await con([PAGO])
    expect(texto(f)).toContain('La cuota ya no se debía')
    boton(f, 'Proponer')!.click()
    await asentar(f)
    elegir(f, 'Anularlo')
    expect(boton(f, 'Enviar a revisión')!.disabled).toBe(true)
    escribir(f, 'El extracto de hoy no muestra ese ingreso')
    boton(f, 'Enviar a revisión')!.click()
    const pedido = http.expectOne(`${GW}/pagos/sin-aplicar/${PAGO.id}/resoluciones`)
    expect(pedido.request.body).toEqual({ accion: 'ANULAR', motivo: 'El extracto de hoy no muestra ese ingreso' })
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
    await responder(f, pedido, PROPUESTA, 201)
    http.expectOne((r) => r.url === `${GW}/pagos/sin-aplicar`)
    expect(texto(f)).toContain('La tiene que revisar otra persona de Tesorería')
  })

  it('correcto: otra persona aprueba; quien lo propuso solo ve que está en espera', async () => {
    const mia = await con([{ ...PAGO, propuesta: PROPUESTA }], ANA)
    expect(texto(mia)).toContain('Espera a otra persona')
    expect(boton(mia, 'Aprobar')).toBeUndefined()

    const f = await con([{ ...PAGO, propuesta: PROPUESTA }], BETO)
    boton(f, 'Aprobar')!.click()
    await asentar(f)
    expect(texto(f)).toContain('El extracto no muestra ese ingreso')
    boton(f, 'Aprobar y ejecutar')!.click()
    const pedido = http.expectOne(`${GW}/pagos/sin-aplicar/resoluciones/${PROPUESTA.id}/aprobacion`)
    pedido.flush(null, { status: 204, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('el pago quedó resuelto')
  })

  it('límite: sin orden o sin importe no se ofrece acreditarlo, y dice «Sin importe»', async () => {
    const f = await con([{ ...PAGO, monto: undefined, motivo: 'IMPORTE_ILEGIBLE', sePuedeAplicar: false }])
    expect(texto(f)).toContain('Sin importe')
    boton(f, 'Proponer')!.click()
    await asentar(f)
    expect(texto(f)).not.toContain('Acreditarlo a la cuota')
    expect(texto(f)).toContain('Anularlo')
  })

  it('límite: con solo permiso de auditoría se ve la lista y no hay ninguna acción', async () => {
    const f = await con([PAGO], BETO, ['AUDITORIA_LEER'])
    expect(texto(f)).toContain('QR-1')
    expect(boton(f, 'Proponer')).toBeUndefined()
  })

  it('error: si la cuota ya no lo admite, dice qué hacer, conserva el diálogo y deja reintentar', async () => {
    const f = await con([{ ...PAGO, propuesta: { ...PROPUESTA, accion: 'APLICAR_A_LA_CUOTA' } }])
    boton(f, 'Aprobar')!.click()
    await asentar(f)
    boton(f, 'Aprobar y ejecutar')!.click()
    await responder(f, http.expectOne(`${GW}/pagos/sin-aplicar/resoluciones/${PROPUESTA.id}/aprobacion`), { codigo: 'AP-CU173-04', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(texto(f)).toContain('La cuota ya no admite este pago')
    expect(texto(f)).not.toContain('crudo')
    expect(boton(f, 'Aprobar y ejecutar')!.disabled).toBe(false)
  })

  it('vacío y error de carga: orienta y ofrece reintentar', async () => {
    expect(texto(await con([]))).toContain('No hay pagos sin aplicar.')
    const f = await montar(BandejaDePagosSinAplicar, ['TESORERIA_OPERAR'])
    await responder(f, http.expectOne((r) => r.url === `${GW}/pagos/sin-aplicar`), { codigo: 'X', mensaje: 'crudo', trazaId: 't' }, 500)
    expect(texto(f)).toContain('no se pudo cargar la información')
  })
})
