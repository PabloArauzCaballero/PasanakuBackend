import type { ComponentFixture } from '@angular/core/testing'
import { EstimacionDeAfectadosEstadoEnum, SituacionDelAviso, type AvisoALosAfectados } from 'clientes/angular/cumplimiento'
import { describe, expect, it } from 'vitest'
import { asentar, boton, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { aviso, cierre, conFallidos, estimacion, INCIDENTE, lista, PERSONA } from './incidente.pruebas'
import { PantallaDeIncidente } from './pantalla-de-incidente'
import { textosDeIncidente as T } from './textos'

const BASE = `${GW}/cumplimiento/seguridad/incidentes/${INCIDENTE}`
const AFECTADOS = `${BASE}/afectados`

async function abrir(estado: AvisoALosAfectados) {
  const m = montar(PantallaDeIncidente, [], 'RESPONSABLE_SEGURIDAD', { incidenteId: INCIDENTE })
  document.body.append(m.fixture.nativeElement as HTMLElement)
  m.http.expectOne(AFECTADOS).flush(estado)
  await asentar(m.fixture)
  return m
}

const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
const carga = (f: ComponentFixture<unknown>) => raiz(f).querySelector<HTMLElement>('ap-carga-de-afectados')!
const area = (f: ComponentFixture<unknown>) => carga(f).querySelector('textarea')!
const contrasena = (f: ComponentFixture<unknown>) => [...carga(f).querySelectorAll('ap-casilla')].find((c) => c.textContent?.includes('Contraseña'))!.querySelector('input')!

async function escribir(f: ComponentFixture<unknown>) {
  contrasena(f).click()
  area(f).value = PERSONA
  area(f).dispatchEvent(new Event('input'))
  await asentar(f)
}

async function enviar(f: ComponentFixture<unknown>, donde: HTMLElement) {
  donde.querySelector('form')!.dispatchEvent(new Event('submit'))
  await asentar(f)
}

/** Regla 95.3.3 · lo escrito sobrevive a un corte, a actualizar y a lo que se guarda en otra tarjeta. **[UI contra HTTP simulado]**. */
describe('PantallaDeIncidente · conserva lo escrito', () => {
  it('corte al cargar y «Actualizar»: la lista y las casillas siguen, y el «no sabemos» se va al releer', async () => {
    const { fixture, http } = await abrir(aviso())
    await escribir(fixture)
    await enviar(fixture, carga(fixture))
    http.expectOne(AFECTADOS).error(new ProgressEvent('error'))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.sinConfirmar)

    boton(fixture, T.actualizar)!.click()
    await asentar(fixture)
    expect(area(fixture).value).toBe(PERSONA)
    http.expectOne(AFECTADOS).flush(aviso())
    await asentar(fixture)

    expect(area(fixture).value).toBe(PERSONA)
    expect(contrasena(fixture).checked).toBe(true)
    expect(textoDe(fixture)).not.toContain(T.sinConfirmar)
  })

  it('si no se puede actualizar: lo dice, y no se pierde ni la pantalla ni lo escrito', async () => {
    const { fixture, http } = await abrir(conFallidos())
    await escribir(fixture)
    boton(fixture, T.actualizar)!.click()
    await asentar(fixture)
    rechazar(http.expectOne(AFECTADOS), 503)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.noSeActualizo)
    expect(area(fixture).value).toBe(PERSONA)
  })

  it('guardar otra cantidad, o que otra persona cargue una lista, no borra la que se estaba escribiendo', async () => {
    const { fixture, http } = await abrir(aviso())
    await escribir(fixture)
    boton(fixture, T.estimacion.cambiar)!.click()
    await asentar(fixture)
    const tarjeta = raiz(fixture).querySelector<HTMLElement>('ap-estimacion-de-afectados')!
    const cantidad = tarjeta.querySelector('input')!
    cantidad.value = '5'
    cantidad.dispatchEvent(new Event('input'))
    const motivo = tarjeta.querySelector('textarea')!
    motivo.value = 'Aparecieron tres más en el registro'
    motivo.dispatchEvent(new Event('input'))
    await enviar(fixture, tarjeta)
    http.expectOne((r) => r.method === 'POST').flush(estimacion(EstimacionDeAfectadosEstadoEnum.Aplicada))
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(aviso({ declarados: 5, situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista() }))
    await asentar(fixture)
    expect(area(fixture).value).toBe(PERSONA)
    expect(carga(fixture).style.display).toBe('none')
    expect(tarjeta.querySelector('form')).toBeNull()

    boton(fixture, T.actualizar)!.click()
    http.expectOne(AFECTADOS).flush(aviso())
    await asentar(fixture)
    expect(carga(fixture).style.display).toBe('')
    expect(area(fixture).value).toBe(PERSONA)
  })

  it('cargada bien: el formulario queda vacío y el foco va al resultado', async () => {
    const { fixture, http } = await abrir(aviso())
    await escribir(fixture)
    await enviar(fixture, carga(fixture))
    http.expectOne(AFECTADOS).flush(lista(false))
    await asentar(fixture)
    http.expectOne(AFECTADOS).flush(aviso({ situacion: SituacionDelAviso.PorConfirmar, listaPorConfirmar: lista(false) }))
    await asentar(fixture)
    expect(area(fixture).value).toBe('')
    expect(contrasena(fixture).checked).toBe(false)
    expect(document.activeElement?.textContent).toContain(T.carga.cargada)
  })

  it('ya cerrado con personas sin constancia: no manda a avisarles', async () => {
    const { fixture } = await abrir({ ...conFallidos(), sePuedeCerrar: false, notificadoEn: '2026-12-27T14:00:00Z', cierre: cierre() })
    expect(textoDe(fixture)).toContain(T.cerrado)
    expect(textoDe(fixture)).not.toContain('Avisales por otro medio y registralo acá')
  })
})
