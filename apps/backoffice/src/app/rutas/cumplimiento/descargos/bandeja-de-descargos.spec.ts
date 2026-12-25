import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { describe, expect, it, vi } from 'vitest'
import { asentar, boton, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { BandejaDeDescargos } from './bandeja-de-descargos'
import { ID } from './descargo.pruebas'
import type { ResumenDeDescargoPendiente } from './dominio/descargos'
import { textosDescargos as T } from './textos'

const URL = `${GW}/incumplimientos`
const FILA = { expedienteId: ID, codigoExpediente: 'EXP-PRUEBA-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', estadoDelDescargo: 'PRESENTADO', montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, presentadoEn: '2026-12-02T10:00:00Z' }

/** P-12 · la cola de descargos **[UI contra HTTP simulado: contrato real de garantía 1.6.0]**. Cuatro estados. */
describe('BandejaDeDescargos · P-12 listarDescargosPendientes', () => {
  it('correcto: pide la página 1 con límite 25, muestra la fila con nombres legibles y «Revisar» abre su expediente', async () => {
    const { fixture, http } = montar(BandejaDeDescargos, ['INCUMPLIMIENTO_RESOLVER'])
    const pedido = http.expectOne((r) => r.url === URL)
    expect(pedido.request.params.get('pagina')).toBe('1')
    expect(pedido.request.params.get('limite')).toBe('25')
    pedido.flush({ items: [FILA], pagina: 1, limite: 25, total: 1 })
    await asentar(fixture)
    expect(filasDe<ResumenDeDescargoPendiente>(fixture).map((f) => f.codigoExpediente)).toEqual(['EXP-PRUEBA-0001'])
    expect(textoDe(fixture)).toContain('Aporte impago')
    expect(textoDe(fixture)).toContain('Grave')
    expect(textoDe(fixture)).toContain('500.00 BOB')
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    ;(fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button[aria-label*="EXP-PRUEBA-0001"]')!.click()
    expect(navegar).toHaveBeenCalledWith(['/cumplimiento/descargos', ID])
  })

  it('vacío: dice por qué está vacío y que no hay nada que hacer', async () => {
    const { fixture, http } = montar(BandejaDeDescargos, ['INCUMPLIMIENTO_RESOLVER'])
    http.expectOne((r) => r.url === URL).flush({ items: [], pagina: 1, limite: 25, total: 0 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.lista.vacio)
    expect(textoDe(fixture)).toContain(T.lista.explicacionVacio)
  })

  it('cargando: mientras no responde, hay un estado de carga con nombre y ninguna fila', async () => {
    const { fixture } = montar(BandejaDeDescargos, ['INCUMPLIMIENTO_RESOLVER'])
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-esqueleto')).toBeTruthy()
    expect(filasDe(fixture)).toEqual([])
  })

  it('error: un 500 ofrece reintentar con código de seguimiento, sin el texto crudo del servidor, y reintentar vuelve a pedir', async () => {
    const { fixture, http } = montar(BandejaDeDescargos, ['INCUMPLIMIENTO_RESOLVER'])
    rechazar(http.expectOne((r) => r.url === URL), 500)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No se pudo cargar')
    expect(textoDe(fixture)).not.toContain('texto del servidor')
    boton(fixture, 'Volver a intentar')!.click()
    http.expectOne((r) => r.url === URL).flush({ items: [FILA], pagina: 1, limite: 25, total: 1 })
    await asentar(fixture)
    expect(filasDe(fixture)).toHaveLength(1)
  })

  it('sin permiso: un 403 dice que no tiene acceso en vez de mostrar una lista vacía', async () => {
    const { fixture, http } = montar(BandejaDeDescargos, [])
    rechazar(http.expectOne((r) => r.url === URL), 403)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No tenés acceso')
    expect(filasDe(fixture)).toEqual([])
  })

  it('límite: la página 2 se pide con pagina=2 y el mismo límite', async () => {
    const { fixture, http } = montar(BandejaDeDescargos, ['INCUMPLIMIENTO_RESOLVER'])
    http.expectOne((r) => r.url === URL).flush({ items: [FILA], pagina: 1, limite: 25, total: 30 })
    await asentar(fixture)
    boton(fixture, 'Siguiente')!.click()
    await asentar(fixture)
    const segundo = http.expectOne((r) => r.url === URL)
    expect(segundo.request.params.get('pagina')).toBe('2')
    expect(segundo.request.params.get('limite')).toBe('25')
    segundo.flush({ items: [], pagina: 2, limite: 25, total: 30 })
    http.verify()
  })
})
