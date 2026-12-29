import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, GW, montar } from '../compartido/pruebas.apoyo'
import { expediente } from '../../publicidad/socios/socios.apoyo'
import { PantallaDeCoincidencia } from './pantalla-de-coincidencia'

const ID = 'c4000000-0000-4000-8000-000000000001'

describe('PantallaDeCoincidencia · accesibilidad (axe, [UI contra HTTP simulado])', () => {
  it('sin violaciones al abrir, con las faltas a la vista y pidiendo datos', async () => {
    const { fixture, http } = montar(PantallaDeCoincidencia, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'], 'OPERADOR', { cribadoId: ID })
    http.expectOne(`${GW}/socios/coincidencias/${ID}`).flush({ cribadoId: ID, socioId: expediente().socioId, razonSocial: 'P', sobre: 'NEGOCIO', nombre: 'P', documentoEnmascarado: '***567', estado: 'POR_RESOLVER', intervine: false, listasSimuladas: true, desde: '2026-12-01T12:00:00Z' })
    await asentar(fixture)
    http.expectOne(`${GW}/socios/expedientes/${expediente().socioId}`).flush(expediente())
    await asentar(fixture)
    const el = fixture.nativeElement as HTMLElement
    expect(await axe(el)).toHaveNoViolations()
    ;(el.querySelector('form button[type=submit]') as HTMLButtonElement).click()
    fixture.detectChanges()
    expect(await axe(el)).toHaveNoViolations()
    ;(el.querySelector('input[value=PEDIR_DATOS]') as HTMLInputElement).click()
    fixture.detectChanges()
    expect(await axe(el)).toHaveNoViolations()
  })
})
