import { SituacionDelAviso } from 'clientes/angular/cumplimiento'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, boton, GW, montar } from '../compartido/pruebas.apoyo'
import { aviso, cierre, conFallidos, estimacion, INCIDENTE, lista } from './incidente.pruebas'
import { PantallaDeIncidente } from './pantalla-de-incidente'
import { textosDeIncidente as T } from './textos'

describe('Aviso a los afectados · accesibilidad', () => {
  it.each([
    ['sin lista, con error en el campo', aviso(), T.carga.enviar],
    ['por confirmar, con el diálogo abierto', aviso({ situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista() }), T.lista.confirmar],
    ['con fallidos, con error en el motivo', conFallidos(), T.cierre.pedir],
    ['cierre pedido por otra persona, con el diálogo abierto', { ...conFallidos(), cierre: cierre() }, T.cierre.confirmar],
    ['baja de la cantidad por confirmar', { ...conFallidos(), estimaciones: [estimacion('PEDIDA'), estimacion('APLICADA', { estimacionId: INCIDENTE })] }, T.estimacion.cambiar],
  ])('%s: sin violaciones', async (_caso, estado, accion) => {
    const { fixture, http } = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
    http.expectOne(`${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}/afectados`).flush(estado)
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    boton(fixture, accion)!.click()
    await asentar(fixture)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('el registro por otro medio, con sus errores: sin violaciones', async () => {
    const { fixture, http } = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
    const url = `${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}/afectados`
    http.expectOne(url).flush(conFallidos())
    await asentar(fixture)
    boton(fixture, T.personas.ver)!.click()
    http.expectOne((r) => r.url === `${url}/personas`).flush({ items: [{ usuarioId: INCIDENTE }] })
    await asentar(fixture)
    for (const accion of [T.otroMedio.registrar, T.otroMedio.guardar]) {
      boton(fixture, accion)!.click()
      await asentar(fixture)
      expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    }
  })
})
