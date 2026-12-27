import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, GW, montar } from '../compartido/pruebas.apoyo'
import { expediente, ID } from './descargo.pruebas'
import { PantallaDeAnulacion } from './pantalla-de-anulacion'

const LECTURA = `${GW}/incumplimientos/${ID}`

describe('R-GAR-32 · accesibilidad', () => {
  it.each([
    ['el formulario', null],
    ['la propuesta de otra persona', { propuestaId: ID, motivo: 'Cuota equivocada', propuestaEn: '2026-12-27T10:00:00Z', esMia: false }],
  ])('%s no tiene violaciones', async (_caso, propuesta) => {
    const { fixture, http } = montar(PantallaDeAnulacion, ['INCUMPLIMIENTO_RESOLVER'], 'OPERADOR', { expedienteId: ID })
    http.expectOne(LECTURA).flush(expediente())
    await asentar(fixture)
    http.expectOne(`${LECTURA}/anulacion`).flush({ expedienteId: ID, anulado: false, impedimento: null, propuesta })
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })
})
