import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { PantallaDePagosSinAplicar } from './pantalla-de-pagos-sin-aplicar'

const YO = 'bbbbbbbb-0000-4000-8000-0000000000b2'
const OTRA = 'aaaaaaaa-0000-4000-8000-0000000000a1'
const RUTA = `${GW}/billetera/recargas-sin-acreditar`
const RECARGA = {
  id: 'eeeeeeee-0000-4000-8000-000000000001',
  ordenId: 'eeeeeeee-0000-4000-8000-000000000009',
  monto: { monto: '200.00', moneda: 'BOB' },
  referencia: 'COBRO-1',
  motivo: 'LIMITE_SUPERADO',
  estado: 'PENDIENTE',
  pagadaEn: '2026-12-24T12:00:00Z',
  recibidaEn: '2026-12-25T12:00:00Z',
}
const PROPUESTA = { id: 'eeeeeeee-0000-4000-8000-000000000002', accion: 'ACREDITAR', motivo: 'Subió de nivel y ya no supera el tope', propuestaPor: OTRA, propuestaEn: '2026-12-25T13:00:00Z' }

describe('CU-174 · la pestaña de recargas', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function enRecargas(items: object[], estado = 200): Promise<ComponentFixture<PantallaDePagosSinAplicar>> {
    const f = await montar(PantallaDePagosSinAplicar, ['TESORERIA_OPERAR'])
    TestBed.inject(Sesion).abrir('t', ['TESORERIA_OPERAR'], 'r', YO)
    await responder(f, http.expectOne((r) => r.url === `${GW}/pagos/sin-aplicar`), { items: [] })
    const pestana = [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLElement>('[role=tab]')].find((t) => t.textContent!.includes('Recargas'))!
    pestana.click()
    await asentar(f)
    await responder(f, http.expectOne((r) => r.url === RUTA), estado === 200 ? { items } : { codigo: 'X', mensaje: 'crudo', trazaId: 't' }, estado)
    return f
  }

  it('correcto: la lista dice por qué no entró al saldo, y proponer acreditarla va a la billetera', async () => {
    const f = await enRecargas([RECARGA])
    expect(texto(f)).toContain('Superaba su tope el día en que pagó')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    boton(f, 'Proponer')!.click()
    await asentar(f)
    const radio = [...(f.nativeElement as HTMLElement).querySelectorAll('label')].find((l) => l.textContent!.includes('Sumarla al saldo'))!
    radio.click()
    const area = (f.nativeElement as HTMLElement).querySelector('textarea')!
    area.value = 'Subió de nivel y ya no supera el tope'
    area.dispatchEvent(new Event('input'))
    f.detectChanges()
    boton(f, 'Enviar a revisión')!.click()
    const pedido = http.expectOne(`${RUTA}/${RECARGA.id}/resoluciones`)
    expect(pedido.request.body).toEqual({ accion: 'ACREDITAR', motivo: 'Subió de nivel y ya no supera el tope' })
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
  })

  it('límite: si todavía supera el tope, lo dice y deja reintentar', async () => {
    const f = await enRecargas([{ ...RECARGA, propuesta: PROPUESTA }])
    boton(f, 'Aprobar')!.click()
    await asentar(f)
    boton(f, 'Aprobar y ejecutar')!.click()
    await responder(f, http.expectOne(`${RUTA}/resoluciones/${PROPUESTA.id}/aprobacion`), { codigo: 'AP-CU174-04', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(texto(f)).toContain('La billetera todavía no admite este importe')
    expect(texto(f)).not.toContain('crudo')
    expect(boton(f, 'Aprobar y ejecutar')!.disabled).toBe(false)
  })

  it('vacío y error: orienta y ofrece reintentar', async () => {
    expect(texto(await enRecargas([]))).toContain('No hay recargas pagadas sin acreditar.')
    expect(texto(await enRecargas([], 500))).toContain('no se pudo cargar la información')
  })
})
