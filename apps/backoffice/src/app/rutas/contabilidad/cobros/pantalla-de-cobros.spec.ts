import { HttpTestingController } from '@angular/common/http/testing'
import { By } from '@angular/platform-browser'
import { beforeEach, describe, expect, it } from 'vitest'
import { admiteAnulacion, admiteCobro, saldoPendienteDe, type CuentaPorCobrar } from '../dominio/cu104-cobros'
import { configurarListado, esperar, GW, montarListado, textoDe } from '../listado/listado.apoyo'
import { FichaDeCobro } from './ficha-de-cobro'
import { PantallaDeCobros } from './pantalla-de-cobros'

/**
 * H5.S1.M4 · CU-104 sobre el listado por cursor, contra `HttpTestingController` (doble declarado, regla 65). Datos
 * sintéticos con la forma de `CuentaPorCobrarEnLista`. Tres niveles y la acción de fila.
 */
const URL = `${GW}/erp/cuentas-por-cobrar?limite=10`

const cuenta = (p: Partial<CuentaPorCobrar> = {}): CuentaPorCobrar => ({
  cuentaPorCobrarId: 'cxc-1',
  origenTipo: 'FACTURA_PUBLICIDAD',
  origenId: 'fp-1',
  terceroComercialId: 't-1',
  terceroRazonSocial: 'Anunciante del Valle SA',
  fechaVencimiento: '2026-11-01',
  estado: 'PENDIENTE',
  monto: { monto: '300.00', moneda: 'BOB' },
  cobrado: { monto: '0.00', moneda: 'BOB' },
  saldoPendiente: { monto: '300.00', moneda: 'BOB' },
  ...p,
})

const botonDe = (el: Element | null, texto: string) => Array.from(el?.querySelectorAll('button') ?? []).find((b) => b.textContent?.includes(texto)) as HTMLButtonElement | undefined
type ConListado = { listado: { filtrar(n: string, v: string): void; buscar(t: string): void } }

describe('PantallaDeCobros · CU-104 por cursor', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurarListado(['CONTABILIDAD_ERP_COBRAR'])))

  it('aceptado · el origen se nombra en español y se ofrece cobrar como acción de fila con ícono', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, { cuerpo: { items: [cuenta()] } })
    expect(textoDe(f)).toContain('Factura de publicidad')
    const cobrar = botonDe(f.nativeElement.querySelector('tbody'), 'Registrar el cobro')!
    expect(cobrar.querySelector('ap-icono')).not.toBeNull()
    expect(cobrar.getAttribute('aria-label')).toBe('Registrar el cobro de Anunciante del Valle SA')
  })

  it('aceptado · al volver de «Anulaciones» las cuentas se leen de nuevo: una pudo dejar de contar', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, { cuerpo: { items: [cuenta()] } })
    botonDe(f.nativeElement, 'Anulaciones')!.click()
    await esperar(f)
    http.expectOne((r) => r.url.includes('anulaciones-pendientes')).flush({ items: [], hayMas: false })
    botonDe(f.nativeElement, 'Cuentas')!.click()
    await esperar(f)
    http.expectOne(URL).flush({ items: [cuenta({ estado: 'ANULADA' })] })
    await esperar(f)
    expect(textoDe(f)).toContain('Cuenta anulada: no se cobra')
  })

  it('aceptado · una nota de crédito que cubre la cuenta la deja «Acreditada», con el motivo y sin cobrar ni anular', async () => {
    const cero = { monto: '0.00', moneda: 'BOB' as const }
    const f = await montarListado(http, PantallaDeCobros, URL, { cuerpo: { items: [cuenta({ estado: 'ACREDITADA', acreditado: { monto: '300.00', moneda: 'BOB' }, saldoPendiente: cero })] } })
    const fila = f.nativeElement.querySelector('tbody')
    expect(fila.textContent).toContain('Acreditada')
    expect(fila.textContent).toContain('Una nota de crédito dejó esta cuenta sin saldo')
    expect(botonDe(fila, 'Registrar el cobro')).toBeUndefined()
    expect(botonDe(fila, 'Anular')).toBeUndefined()
  })

  it('límite · el saldo descuenta lo cobrado y lo acreditado, y con una nota parcial se cobra el resto pero no se anula', () => {
    const c = cuenta({ estado: 'COBRADA_PARCIAL', cobrado: { monto: '100.10', moneda: 'BOB' }, acreditado: { monto: '50.20', moneda: 'BOB' }, saldoPendiente: { monto: '149.70', moneda: 'BOB' } })
    expect(saldoPendienteDe(c).monto).toBe('149.70')
    expect(admiteCobro(c)).toBe(true)
    expect(admiteAnulacion(cuenta({ acreditado: { monto: '50.20', moneda: 'BOB' } }))).toBe(false)
  })

  it('aceptado · el origen filtra la página; el tercero se encuentra por búsqueda sin acentos', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, {
      cuerpo: { items: [cuenta(), cuenta({ cuentaPorCobrarId: 'cxc-2', origenTipo: 'VENTA_SERVICIO', terceroRazonSocial: 'Cooperativa Ñuñoa' })] },
    })
    const p = f.componentInstance as unknown as ConListado
    p.listado.filtrar('origen', 'VENTA_SERVICIO')
    await esperar(f)
    expect(f.nativeElement.querySelectorAll('tbody tr')).toHaveLength(1)
    p.listado.filtrar('origen', '')
    p.listado.buscar('nunoa')
    await esperar(f)
    expect(textoDe(f)).toContain('Cooperativa Ñuñoa')
    expect(f.nativeElement.querySelectorAll('tbody tr')).toHaveLength(1)
    http.expectNone(() => true)
  })

  it('aceptado · el cobro confirmado por el servidor recarga la lista y lo dice', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, { cuerpo: { items: [cuenta()] } })
    botonDe(f.nativeElement.querySelector('tbody'), 'Registrar el cobro')!.click()
    await esperar(f)
    f.debugElement.query(By.directive(FichaDeCobro)).componentInstance.cobrado.emit()
    await esperar(f)
    http.expectOne(URL).flush({ items: [cuenta({ estado: 'COBRADA', saldoPendiente: { monto: '0.00', moneda: 'BOB' } })] })
    await esperar(f)
    await esperar(f)
    expect(textoDe(f)).toContain('El cobro de Anunciante del Valle SA quedó registrado')
    expect(botonDe(f.nativeElement.querySelector('tbody'), 'Registrar el cobro')).toBeUndefined()
  })

  it('límite · una cuenta sin tercero (nulable en el contrato) lo dice; una incobrable no ofrece cobrar y cuenta en la cifra', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, {
      cuerpo: { items: [cuenta({ terceroComercialId: null, terceroRazonSocial: null, estado: 'INCOBRABLE' })] },
    })
    expect(textoDe(f)).toContain('Sin tercero registrado')
    expect(botonDe(f.nativeElement.querySelector('tbody'), 'Registrar el cobro')).toBeUndefined()
    expect(textoDe(f)).toContain('Cuenta declarada incobrable')
    const kpis = Array.from(f.nativeElement.querySelectorAll('ap-tarjeta-kpi .valor') as NodeListOf<HTMLElement>).map((k) => k.textContent?.trim())
    expect(kpis).toEqual(['1', '0', '1'])
  })

  it('límite · quien la abrió no la cobra, y sin autor nadie: cada fila dice qué falta', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, {
      cuerpo: { items: [cuenta({ abiertaPorLaSesion: true }), cuenta({ cuentaPorCobrarId: 'cxc-2', sinAutor: true })] },
    })
    expect(botonDe(f.nativeElement.querySelector('tbody'), 'Registrar el cobro')).toBeUndefined()
    expect(textoDe(f)).toContain('Lo tiene que registrar otra persona')
    expect(textoDe(f)).toContain('No consta quién abrió esta cuenta')
  })

  it('límite · dice cuántos movimientos no asentó el libro, y nada si están todos', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, {
      cuerpo: { items: [cuenta({ sinAsentar: 1 }), cuenta({ cuentaPorCobrarId: 'cxc-2', sinAsentar: 3 }), cuenta({ cuentaPorCobrarId: 'cxc-3', sinAsentar: 0 }), cuenta({ cuentaPorCobrarId: 'cxc-4', estado: 'ANULADA', sinAsentar: 0, anulacionSinAsentar: true })] },
    })
    const notas = [...f.nativeElement.querySelectorAll('tbody tr')].map((r) => (r as HTMLElement).querySelector('.sin-asentar')?.textContent?.trim() ?? '')
    expect(notas).toEqual(['Sin asentar', 'Sin asentar: 3 movimientos', '', 'Anulación sin asentar'])
  })

  it('límite · con un cobro vigente la cuenta no se anula: se entra a sus cobros; sin cobros, sí', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, {
      cuerpo: { items: [cuenta({ cobrado: { monto: '50.00', moneda: 'BOB' } }), cuenta({ cuentaPorCobrarId: 'cxc-2', cobrado: { monto: '0.00', moneda: 'BOB' } })] },
    })
    const filas = [...f.nativeElement.querySelectorAll('tbody tr')].map((r) => (r as HTMLElement).textContent ?? '')
    expect(filas.map((x) => x.includes('Pedir anulación'))).toEqual([false, true])
    ;(f.nativeElement.querySelector('button[aria-label^="Cobros de la cuenta"]') as HTMLButtonElement).click()
    f.detectChanges()
    http.expectOne((r) => r.url.endsWith('/cobros')).flush({ items: [] })
    await f.whenStable()
    f.detectChanges()
    expect(textoDe(f)).toContain('Todavía no se cobró')
  })

  it('límite · vacío sin datos', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, { cuerpo: { items: [] } })
    expect(textoDe(f)).toContain('No hay cuentas por cobrar con estos filtros.')
    expect(f.nativeElement.querySelector('ap-paginacion')).toBeNull()
  })

  it('error · 422 AP-CU104-04 con el texto del dominio y reintento', async () => {
    const f = await montarListado(http, PantallaDeCobros, URL, { status: 422, cuerpo: { codigo: 'AP-CU104-04', mensaje: 'x', trazaId: 'tz' } })
    expect(f.nativeElement.querySelector('ap-estado-de-error[role="alert"]')?.textContent).toContain('El filtro de la lista no es válido')
    botonDe(f.nativeElement.querySelector('ap-estado-de-error'), 'Volver a intentar')!.click()
    await esperar(f)
    http.expectOne(URL).flush({ items: [cuenta()] })
    await esperar(f)
    await esperar(f)
    expect(f.nativeElement.querySelectorAll('tbody tr')).toHaveLength(1)
  })
})
