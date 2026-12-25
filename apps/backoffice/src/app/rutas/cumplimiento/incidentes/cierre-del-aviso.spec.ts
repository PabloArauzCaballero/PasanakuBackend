import type { AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import { describe, expect, it } from 'vitest'
import { asentar, boton, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { cierre, conFallidos, INCIDENTE, LISTA } from './incidente.pruebas'
import { PantallaDeIncidente } from './pantalla-de-incidente'
import { textosDeIncidente as T } from './textos'

const AFECTADOS = `${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}/afectados`

async function abrir(estado: AvisoALosAfectados) {
  const m = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
  m.http.expectOne(AFECTADOS).flush(estado)
  await asentar(m.fixture)
  return m
}

/** CU-55 · el cierre con dos personas, dentro de su pantalla **[UI contra HTTP simulado: contrato real de cumplimiento 2.5.0]**. */
describe('CierreDelAviso · CU-55', () => {
  it('pedir el cierre: muestra los dos números, exige motivo, lo conserva si falla y manda solo el motivo', async () => {
    const { fixture, http } = await abrir(conFallidos())
    const tarjeta = () => (fixture.nativeElement as HTMLElement).querySelector('ap-cierre-del-aviso')!
    expect(tarjeta().textContent).toContain('Se declararon 12 afectados y en las listas hay 10. Avisados: 8. Sin avisar: 2.')
    const enviar = async (texto: string) => {
      const area = tarjeta().querySelector('textarea')!
      area.value = texto
      area.dispatchEvent(new Event('input'))
      tarjeta().querySelector('form')!.dispatchEvent(new Event('submit'))
      await asentar(fixture)
    }
    await enviar('  corto   ')
    expect(tarjeta().textContent).toContain(T.cierre.motivoCorto)
    await enviar('a'.repeat(501))
    expect(tarjeta().textContent).toContain('Son 501 letras')
    http.verify()
    await enviar('Dos no tienen canal')
    rechazar(http.expectOne(`${AFECTADOS}/cierre`), 422, 'AP-CU55-08')
    await asentar(fixture)
    expect(tarjeta().querySelector('textarea')!.value).toBe('Dos no tienen canal')
    await enviar('Dos no tienen canal')
    const pedido = http.expectOne(`${AFECTADOS}/cierre`)
    expect(pedido.request.body).toEqual({ motivo: 'Dos no tienen canal' })
    pedido.flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush({ ...conFallidos(), cierre: cierre(false) })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.cierre.pedidoHecho)
    expect(textoDe(fixture)).toContain(T.cierre.propio)
    expect(tarjeta().textContent).not.toContain(T.cierre.confirmar)
    expect(tarjeta().textContent).toContain(T.cierre.descartar)
  })

  it.each([
    ['CONFIRMAR', T.cierre.confirmar, T.cierre.hecho],
    ['DESCARTAR', T.cierre.descartar, T.cierre.descartado],
  ])('otra persona resuelve el cierre (%s): pregunta antes y muestra lo que quedó', async (decision, accion, hecho) => {
    const { fixture, http } = await abrir({ ...conFallidos(), cierre: cierre() })
    expect(textoDe(fixture)).toContain('Dos no tienen canal ni responden')
    boton(fixture, accion)!.click()
    await asentar(fixture)
    http.verify()
    botonConfirmar(fixture).click()
    const pedido = http.expectOne(`${AFECTADOS}/cierre/${LISTA}/resolucion`)
    expect(pedido.request.body).toEqual({ decision })
    pedido.flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush({ ...conFallidos(), sePuedeCerrar: false, cierre: cierre(false), notificadoEn: '2026-12-26T15:00:00Z' })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(hecho)
    expect(textoDe(fixture)).toContain(T.cierre.hechoTitulo)
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-cierre-del-aviso button')).toBeNull()
  })

  it('si los números cambiaron desde el pedido, no ofrece confirmar', async () => {
    const { fixture } = await abrir({ ...conFallidos(), avisados: 9, sinEntregar: 1, cierre: cierre() })
    expect(textoDe(fixture)).toContain(T.cierre.cambio)
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-cierre-del-aviso')!.textContent).not.toContain(T.cierre.confirmar)
  })
})
