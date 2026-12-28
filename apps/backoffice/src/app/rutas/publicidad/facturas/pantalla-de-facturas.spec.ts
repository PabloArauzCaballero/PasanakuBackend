import { provideHttpClient, withInterceptors } from '@angular/common/http'
import type { NotaDeCredito } from 'clientes/angular/publicidad/model/notaDeCredito'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { GATEWAY } from '../../../nucleo/gateway'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { filaDeFactura } from '../dominio/cu114-facturas'
import { PantallaDeFacturas } from './pantalla-de-facturas'

const base = { facturaPublicidadId: 'f1', razonSocial: 'Tienda Uno', periodo: '2026-01', montoTotal: '100.00', moneda: 'BOB', generadaEn: '2026-02-01T12:00:00Z', conCobros: false, acreditada: false }
const nota = { notaId: 'n1', facturaPublicidadId: 'f1', monto: '100.00', moneda: 'BOB', estado: 'PENDIENTE' as NotaDeCredito['estado'] }

async function montar() {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: 'https://gw' }],
  })
  const f = TestBed.createComponent(PantallaDeFacturas)
  f.detectChanges()
  TestBed.tick()
  return { f, nodo: f.nativeElement as HTMLElement, http: TestBed.inject(HttpTestingController) }
}

const botones = (nodo: HTMLElement) => [...nodo.querySelectorAll('tbody button')].map((b) => b.textContent!.trim())

describe('PantallaDeFacturas · CU-114', () => {
  it('cada situación ofrece solo lo que se puede hacer', () => {
    expect(filaDeFactura(base).situacion).toBe('corregible')
    expect(filaDeFactura({ ...base, conCobros: true }).situacion).toBe('con-cobros')
    expect(filaDeFactura({ ...base, correccion: nota, pedidaPorMi: true }).situacion).toBe('espera-a-otra')
    expect(filaDeFactura({ ...base, correccion: nota, pedidaPorMi: false }).situacion).toBe('por-resolver')
    expect(filaDeFactura({ ...base, correccion: { ...nota, estado: 'APROBADA' as NotaDeCredito['estado'] }, acreditada: true }).situacion).toBe('corregida')
    expect(filaDeFactura({ ...base, correccion: { ...nota, estado: 'APROBADA' as NotaDeCredito['estado'] } }).situacion).toBe('sin-confirmar')
  })

  it('lista con la moneda, ofrece aprobar o rechazar lo que pidió otra persona y no tiene faltas de accesibilidad', async () => {
    const { f, nodo, http } = await montar()
    http.expectOne('https://gw/publicidad/facturas?limite=100').flush({ aprobacionHabilitada: true, items: [{ ...base, correccion: nota, pedidaPorMi: false, motivo: 'se cobró dos veces' }] })
    await f.whenStable()
    expect(nodo.textContent).toContain('BOB 100.00')
    expect(botones(nodo).join(' ')).toMatch(/Aprobar.*Rechazar/)
    expect(await axe(nodo)).toHaveNoViolations()
  })

  it('con la aprobación apagada lo dice y no ofrece aprobar, pero sí rechazar', async () => {
    const { f, nodo, http } = await montar()
    http.expectOne(() => true).flush({ aprobacionHabilitada: false, items: [{ ...base, correccion: nota, pedidaPorMi: false, motivo: 'se cobró dos veces' }] })
    await f.whenStable()
    expect(nodo.textContent).toContain('no se puede aprobar ninguna corrección')
    expect(botones(nodo).join(' ')).not.toMatch(/Aprobar/)
    expect(botones(nodo).join(' ')).toMatch(/Rechazar/)
  })

  it('sin facturas orienta, y con error no muestra el mensaje crudo', async () => {
    const vacia = await montar()
    vacia.http.expectOne(() => true).flush({ aprobacionHabilitada: true, items: [] })
    await vacia.f.whenStable()
    expect(vacia.nodo.textContent).toContain('Todavía no hay facturas')
    TestBed.resetTestingModule()
    const rota = await montar()
    rota.http.expectOne(() => true).flush({ mensaje: 'org.postgresql.PSQLException' }, { status: 500, statusText: 'x' })
    await rota.f.whenStable()
    expect(rota.nodo.textContent).not.toContain('PSQLException')
  })
})
