import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, GW, montar } from '../compartido/pruebas.apoyo'
import { BandejaDeDescargos } from './bandeja-de-descargos'
import { expediente, ID } from './descargo.pruebas'
import { PantallaDeDescargo } from './pantalla-de-descargo'

describe('P-12 · accesibilidad', () => {
  it('la cola, con una fila, no tiene violaciones', async () => {
    const { fixture, http } = montar(BandejaDeDescargos, ['INCUMPLIMIENTO_RESOLVER'])
    http.expectOne((r) => r.url === `${GW}/incumplimientos`).flush({ items: [{ expedienteId: ID, codigoExpediente: 'EXP-PRUEBA-0001', tipo: 'APORTE_IMPAGO', severidad: 'GRAVE', estadoDelDescargo: 'PRESENTADO', montoInvolucrado: { monto: '500.00', moneda: 'BOB' }, presentadoEn: '2026-12-02T10:00:00Z' }], pagina: 1, limite: 25, total: 1 })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('el expediente con su formulario, y con errores de campo visibles, no tiene violaciones', async () => {
    const { fixture, http } = montar(PantallaDeDescargo, ['INCUMPLIMIENTO_RESOLVER'], 'OPERADOR', { expedienteId: ID })
    http.expectOne(`${GW}/incumplimientos/${ID}`).flush(expediente())
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    const enviar = [...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find((b) => b.textContent?.trim() === 'Resolver descargo')!
    enviar.click()
    fixture.detectChanges()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
