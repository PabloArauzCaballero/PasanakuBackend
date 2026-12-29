import type { AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { asentar, boton, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { conFallidos, estimacion, INCIDENTE, LISTA } from './incidente.pruebas'
import { PantallaDeIncidente } from './pantalla-de-incidente'
import { textosDeIncidente as T } from './textos'

const AFECTADOS = `${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}/afectados`

async function abrir(estado: AvisoALosAfectados) {
  const m = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
  m.http.expectOne(AFECTADOS).flush(estado)
  await asentar(m.fixture)
  return m
}
const tarjeta = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).querySelector('ap-estimacion-de-afectados')!

async function enviar(f: ComponentFixture<unknown>, cantidad: string, motivo: string) {
  for (const [campo, valor] of [[tarjeta(f).querySelector('input')!, cantidad], [tarjeta(f).querySelector('textarea')!, motivo]] as const) {
    campo.value = valor
    campo.dispatchEvent(new Event('input'))
  }
  tarjeta(f).querySelector('form')!.dispatchEvent(new Event('submit'))
  await asentar(f)
}

/** CU-55 · cambiar la cantidad de afectados, dentro de su pantalla **[UI contra HTTP simulado: contrato real de cumplimiento 2.5.0]**. */
describe('EstimacionDeAfectados · CU-55', () => {
  it('cantidad o motivo mal escritos: el error va a su campo y no se pide nada', async () => {
    const { fixture, http } = await abrir(conFallidos())
    expect(tarjeta(fixture).textContent).toContain('Hoy se declaran 12 personas afectadas.')
    boton(fixture, T.estimacion.cambiar)!.click()
    await asentar(fixture)
    for (const [cantidad, error] of [['0', T.estimacion.cantidadInvalida], ['3,5', T.estimacion.cantidadInvalida], ['', T.estimacion.cantidadInvalida], ['12', T.estimacion.misma]]) {
      await enviar(fixture, cantidad!, 'Dos eran cuentas de prueba')
      expect(tarjeta(fixture).textContent).toContain(error)
    }
    await enviar(fixture, '14', 'corto')
    expect(tarjeta(fixture).textContent).toContain(T.cierre.motivoCorto)
    http.verify()
  })

  it.each([['14', T.estimacion.guardadaTexto], ['10', T.estimacion.bajaPedida]])('cambiar a %s: manda cantidad y motivo, y dice si falta alguien', async (cantidad, dicho) => {
    const { fixture, http } = await abrir(conFallidos())
    boton(fixture, T.estimacion.cambiar)!.click()
    await asentar(fixture)
    await enviar(fixture, cantidad, 'Dos eran cuentas de prueba')
    rechazar(http.expectOne(`${AFECTADOS}/estimacion`), 422, 'AP-CU55-11')
    await asentar(fixture)
    expect(tarjeta(fixture).querySelector('input')!.value).toBe(cantidad)
    await enviar(fixture, cantidad, 'Dos eran cuentas de prueba')
    const pedido = http.expectOne(`${AFECTADOS}/estimacion`)
    expect(pedido.request.body).toEqual({ cantidad: Number(cantidad), motivo: 'Dos eran cuentas de prueba' })
    pedido.flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(conFallidos())
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(dicho)
  })

  it.each([
    ['CONFIRMAR', T.estimacion.confirmar, T.estimacion.confirmada],
    ['DESCARTAR', T.estimacion.descartar, T.estimacion.descartada],
  ])('otra persona resuelve la baja (%s): pregunta antes', async (decision, accion, hecho) => {
    const { fixture, http } = await abrir({ ...conFallidos(), estimaciones: [estimacion('PEDIDA')] })
    expect(tarjeta(fixture).textContent).toContain('Falta confirmar que baje de 12 a 10.')
    boton(fixture, accion)!.click()
    await asentar(fixture)
    http.verify()
    botonConfirmar(fixture).click()
    const pedido = http.expectOne(`${AFECTADOS}/estimacion/${LISTA}/resolucion`)
    expect(pedido.request.body).toEqual({ decision })
    pedido.flush(null)
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush({ ...conFallidos(), declarados: 10, estimaciones: [estimacion('APLICADA')] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(hecho)
    expect(tarjeta(fixture).textContent).toContain('de 12 a 10, vigente desde entonces.')
  })

  it('quien la pidió no la confirma, y puede descartarla', async () => {
    const { fixture } = await abrir({ ...conFallidos(), estimaciones: [estimacion('PEDIDA', { laPuedeConfirmar: false })] })
    expect(tarjeta(fixture).textContent).toContain(T.estimacion.propia)
    expect(tarjeta(fixture).textContent).not.toContain(T.estimacion.confirmar)
    expect(tarjeta(fixture).textContent).toContain(T.estimacion.descartar)
  })
})
