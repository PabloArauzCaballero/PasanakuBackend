import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { TestBed } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { Sesion } from '../../../nucleo/sesion'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { PantallaDePagosSinAplicar } from './pantalla-de-pagos-sin-aplicar'
import { RecargosPorDevolver } from './recargos-por-devolver'

const YO = 'bbbbbbbb-0000-4000-8000-0000000000b2'
const RUTA = `${GW}/pagos/recargos-por-devolver`
const RECARGO = {
  pagoId: 'eeeeeeee-0000-4000-8000-000000000261',
  recargoId: 'eeeeeeee-0000-4000-8000-000000000262',
  grupoId: 'eeeeeeee-0000-4000-8000-000000000263',
  monto: { monto: '10.00', moneda: 'BOB' },
  pagadoEn: '2026-12-24T12:00:00Z',
  sePuedePedir: true,
}
const pedidaPor = (quien: string) => ({ ...RECARGO, pedida: { reembolsoId: 'eeeeeeee-0000-4000-8000-000000000264', pedidaPor: quien, pedidaEn: '2026-12-25T12:00:00Z' } })

describe('CU-19 · recargos por devolver', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function con(items: object[], permisos = ['TESORERIA_OPERAR'], estado = 200): Promise<ComponentFixture<RecargosPorDevolver>> {
    const f = await montar(RecargosPorDevolver, permisos)
    TestBed.inject(Sesion).abrir('t', permisos, 'r', YO)
    await responder(f, http.expectOne((r) => r.url === RUTA), estado === 200 ? { items } : { codigo: 'X', mensaje: 'crudo', trazaId: 't' }, estado)
    return f
  }

  it('correcto: pide la devolución con clave y sin mandar el importe, avisa y actualiza la lista', async () => {
    const f = await con([RECARGO])
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    boton(f, 'Pedir devolución')!.click()
    f.detectChanges()
    const pedido = http.expectOne(`${RUTA}/${RECARGO.pagoId}/devolucion`)
    expect(pedido.request.body).toBeNull()
    expect(pedido.request.headers.get('Idempotency-Key')).toBeTruthy()
    await responder(f, pedido, { reembolsoId: 'x', estado: 'SOLICITADO' }, 201)
    await responder(f, http.expectOne((r) => r.url === RUTA), { items: [pedidaPor(YO)] })
    expect(texto(f)).toContain('La plata sale cuando otra persona la apruebe')
    expect(texto(f)).toContain('La pediste vos')
    expect(boton(f, 'Pedir devolución')).toBeUndefined()
  })

  it('límite: no ofrece pedir lo ya pedido, lo que no se pagó con saldo, ni a quien solo mira', async () => {
    const f = await con([pedidaPor('aaaaaaaa-0000-4000-8000-0000000000a1'), { ...RECARGO, pagoId: 'eeeeeeee-0000-4000-8000-000000000999', sePuedePedir: false }])
    expect(texto(f)).toContain('Pedida: espera a otra persona')
    expect(texto(f)).toContain('No se pagó con saldo')
    expect(boton(f, 'Pedir devolución')).toBeUndefined()
    TestBed.resetTestingModule()
    http = configurar()
    expect(boton(await con([RECARGO], ['AUDITORIA_LEER']), 'Pedir devolución')).toBeUndefined()
  })

  it('error: si otra persona se adelantó lo dice y actualiza; si falla, deja reintentar', async () => {
    const f = await con([RECARGO])
    boton(f, 'Pedir devolución')!.click()
    await responder(f, http.expectOne(`${RUTA}/${RECARGO.pagoId}/devolucion`), { codigo: 'AP-CU19-02', mensaje: 'crudo', trazaId: 't' }, 422)
    await responder(f, http.expectOne((r) => r.url === RUTA), { items: [RECARGO] })
    expect(texto(f)).toContain('ya se pidió o ya se devolvió')
    boton(f, 'Pedir devolución')!.click()
    await responder(f, http.expectOne(`${RUTA}/${RECARGO.pagoId}/devolucion`), { codigo: 'X', mensaje: 'crudo', trazaId: 't' }, 500)
    expect(texto(f)).toContain('No pudimos pedir la devolución')
    expect(texto(f)).not.toContain('crudo')
    expect(boton(f, 'Pedir devolución')!.disabled).toBe(false)
  })

  it('vacío, error de carga y sin permiso: cada uno orienta', async () => {
    for (const [estado, dice] of [[200, 'No hay recargos por devolver.'], [500, 'no se pudo cargar la información'], [403, 'Esta bandeja es de Tesorería.']] as const) {
      expect(texto(await con([], undefined, estado))).toContain(dice)
      TestBed.resetTestingModule()
      http = configurar()
    }
  })

  it('la pantalla la muestra en su propia pestaña', async () => {
    const f = await montar(PantallaDePagosSinAplicar, ['TESORERIA_OPERAR'])
    await responder(f, http.expectOne((r) => r.url === `${GW}/pagos/sin-aplicar`), { items: [] })
    ;[...(f.nativeElement as HTMLElement).querySelectorAll<HTMLElement>('[role=tab]')].find((t) => t.textContent!.includes('Recargos por devolver'))!.click()
    await asentar(f)
    await responder(f, http.expectOne((r) => r.url === RUTA), { items: [RECARGO] })
    expect(texto(f)).toContain(RECARGO.pagoId)
  })
})
