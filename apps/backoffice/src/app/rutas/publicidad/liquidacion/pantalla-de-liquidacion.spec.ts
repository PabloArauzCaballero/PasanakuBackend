import { ActivatedRoute, convertToParamMap } from '@angular/router'
import { of } from 'rxjs'
import { describe, expect, it } from 'vitest'
import { anunciante, boton, configurar, esperar, GW, montar, pagina, texto } from '../publicidad.apoyo'
import { PantallaDeLiquidacion } from './pantalla-de-liquidacion'

const CUENTA = '1c2d00f1-f282-4b27-8115-0942a0eaf6c1'
const LIQUIDAR = `${GW}/publicidad/cuentas/${CUENTA}/liquidaciones`

const PENDIENTES = `${GW}/publicidad/liquidaciones-pendientes?limite=100`
const fila = (extra = {}) => ({ cuentaPublicitariaId: CUENTA, razonSocialFacturacion: 'Panadería de prueba', periodo: '2026-08', consumo: '200.00', facturado: '100.00', pendiente: '100.00', facturadoDeMas: '0.00', moneda: 'BOB', liquidado: true, ...extra })

async function consultado(total: string, extra: Record<string, unknown> = {}, pendientes: unknown[] = []) {
  const http = configurar([], [{ provide: ActivatedRoute, useValue: { queryParamMap: of(convertToParamMap({ cuenta: CUENTA, periodo: '2026-09' })) } }])
  const f = await montar(PantallaDeLiquidacion)
  http.expectOne(`${GW}/publicidad/anunciantes?limite=100`).flush(pagina([anunciante({ cuentaPublicitariaId: CUENTA })]))
  await esperar(f)
  http.expectOne(`${GW}/publicidad/cuentas/${CUENTA}/consumo?periodo=2026-09`).flush({ cuentaPublicitariaId: CUENTA, periodo: '2026-09', total, aFacturar: total, liquidado: false, cuentaFrenada: false, ...extra })
  http.expectOne(PENDIENTES).flush({ items: pendientes })
  await esperar(f)
  return { http, f }
}

/** CU-114 · Liquidación: append-only, sin editar ni eliminar; el error ya no se pierde y la factura se muestra con su moneda. */
describe('PantallaDeLiquidacion · CU-114', () => {
  it('aceptado · liquidar manda el período, muestra la factura con su moneda y deja de ofrecer liquidar', async () => {
    const { http, f } = await consultado('320.00')
    boton(f.nativeElement.querySelector('section')!, 'Liquidar período')!.click()
    await esperar(f)
    boton(document.querySelector('ap-dialogo')!, 'Liquidar período')!.click()
    await esperar(f)
    const req = http.expectOne(LIQUIDAR)
    expect(req.request.body).toEqual({ periodo: '2026-09' })
    req.flush({ facturaPublicidadId: 'fp-1', montoTotal: '320.00', moneda: 'USD', estado: 'GENERADA' }, { status: 201, statusText: 'Created' })
    await esperar(f)
    http.expectOne(PENDIENTES).flush({ items: [] })
    await esperar(f)
    expect(texto(f)).toContain('320.00 USD')
    expect(texto(f)).toContain('Generada (sin comprobante)')
    expect(boton(f.nativeElement.querySelector('section')!, 'Liquidar período')).toBeUndefined()
    expect(boton(f.nativeElement, /^Eliminar/)).toBeUndefined()
  })

  it('límite · consumo cero: no ofrece liquidar y lo explica', async () => {
    const { f } = await consultado('0.00')
    expect(boton(f.nativeElement.querySelector('section')!, 'Liquidar período')).toBeUndefined()
    expect(texto(f)).toContain('no hay obligación de facturar cero')
  })

  it('error · R-PUB-06 (período ya liquidado) queda en el diálogo, que sigue abierto y libre', async () => {
    const { http, f } = await consultado('320.00')
    boton(f.nativeElement.querySelector('section')!, 'Liquidar período')!.click()
    await esperar(f)
    boton(document.querySelector('ap-dialogo')!, 'Liquidar período')!.click()
    await esperar(f)
    http.expectOne(LIQUIDAR).flush({ codigo: 'AP-CU114-01', mensaje: 'El período ya fue liquidado', trazaId: 'tz-l' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect((document.querySelector('ap-dialogo dialog') as HTMLDialogElement).open).toBe(true)
    expect(document.querySelector('ap-error-de-envio')?.textContent).toContain('tz-l')
    expect(boton(document.querySelector('ap-dialogo')!, 'Liquidar período')!.disabled).toBe(false)
  })

  it('límite · lo que llegó tarde de otro mes se muestra sumado y explicado antes de liquidar', async () => {
    const { f } = await consultado('30.00', { aFacturar: '130.00' })
    expect(texto(f)).toContain('130,00')
    expect(texto(f)).toContain('Incluye consumo de meses ya liquidados')
  })

  it('límite · si la cuenta tiene un mes facturado de más, dice que está frenada y no ofrece liquidar', async () => {
    const { f } = await consultado('320.00', { cuentaFrenada: true }, [fila({ facturado: '240.00', pendiente: '0.00', facturadoDeMas: '40.00' })])
    expect(boton(f.nativeElement.querySelector('section')!, 'Liquidar período')).toBeUndefined()
    expect(texto(f)).toContain('Esta cuenta no se puede liquidar')
    expect(texto(f)).toContain('Se facturó 40,00 BOB de más')
  })

  it('límite · un mes ya liquidado no ofrece liquidar de nuevo', async () => {
    const { f } = await consultado('320.00', { aFacturar: '0.00', liquidado: true })
    expect(boton(f.nativeElement.querySelector('section')!, 'Liquidar período')).toBeUndefined()
    expect(texto(f)).toContain('ya fue liquidado')
  })

  it('meses por facturar · el ya liquidado espera la próxima factura y el otro se puede revisar', async () => {
    const { http, f } = await consultado('320.00', {}, [fila(), fila({ periodo: '2026-07', facturado: '0.00', pendiente: '200.00', liquidado: false })])
    expect(texto(f)).toContain('va en la próxima factura')
    expect(texto(f)).toContain('200,00 BOB')
    boton(f.nativeElement.querySelector('ap-meses-por-facturar')!, 'Revisar 2026-07 de Panadería de prueba')!.click()
    await esperar(f)
    http.expectOne(`${GW}/publicidad/cuentas/${CUENTA}/consumo?periodo=2026-07`)
  })

  it('meses por facturar · lo cobrado de más dice cuánto y que la cuenta espera la corrección, sin ofrecer liquidar', async () => {
    const { f } = await consultado('320.00', {}, [fila({ facturado: '240.00', pendiente: '0.00', facturadoDeMas: '40.00' })])
    const lista = f.nativeElement.querySelector('ap-meses-por-facturar')! as HTMLElement
    expect(lista.textContent).toContain('Se facturó 40,00 BOB de más')
    expect(boton(lista, /^Revisar/)).toBeUndefined()
  })

  it('meses por facturar · error y vacío se dicen, sin tapar la consulta de arriba', async () => {
    const http = configurar([], [{ provide: ActivatedRoute, useValue: { queryParamMap: of(convertToParamMap({})) } }])
    const f = await montar(PantallaDeLiquidacion)
    http.expectOne(PENDIENTES).flush({ codigo: 'X', mensaje: 'No se pudo', trazaId: 'tz-p' }, { status: 500, statusText: 'x' })
    await esperar(f)
    expect(f.nativeElement.querySelector('ap-meses-por-facturar [role=alert]')?.textContent).toContain('tz-p')
    boton(f.nativeElement.querySelector('ap-meses-por-facturar')!, /olver a intentar/)!.click()
    await esperar(f)
    http.expectOne(PENDIENTES).flush({ items: [] })
    await esperar(f)
    expect(texto(f)).toContain('No queda consumo sin facturar')
  })
})
