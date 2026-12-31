import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { asentar, boton, configurar, GW, montar, responder } from '../comun/bandeja.apoyo'
import { PartidasAAclarar } from './partidas-a-aclarar'

/** Accesibilidad (axe) de la bandeja y del diálogo de firma. Datos sintéticos: el ejemplo generado no trae un importe válido. */
const PARTIDA = { partidaId: '29000000-0000-4000-8000-000000000001', grupoId: '29000000-0000-4000-8000-000000000002', monto: '37.50', moneda: 'BOB', origen: 'APORTE', propuesta: false, propuestaPorMi: false, conQuienDevolver: true }

describe('PartidasAAclarar · accesibilidad', () => {
  it('sin violaciones con datos y con el diálogo abierto', async () => {
    const http = configurar()
    const f = await montar(PartidasAAclarar, ['REPARTO_RECARGOS_PREPARAR'])
    await responder(f, http.expectOne(`${GW}/garantia/partidas-a-aclarar`), { partidas: [PARTIDA] })
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    boton(f, 'Proponer devolución')!.click()
    await asentar(f)
    expect(f.nativeElement.querySelector('textarea')).not.toBeNull()
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })
})
