import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { BandejaDeVinculos } from './bandeja-de-vinculos'
import { textosVinculos as T } from './textos'

const ID = 'c5000000-0000-4000-8000-000000000001'
const caso = (p: Record<string, unknown> = {}) => ({
  vinculoId: ID, socioId: 's-1', razonSocial: 'Panadería Sintética SRL', persona: 'Persona Del Equipo', dueno: 'Dueña Sintética', documentoEnmascarado: '***567',
  parecido: 'IGUAL', estado: 'ABIERTO', esSobreMi: false, yaDecidio: false, desde: '2026-12-01T12:00:00Z', ...p,
})
const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
const deLista = (r: { url: string; method: string }) => r.url === `${GW}/socios/posibles-vinculos` && r.method === 'GET'

async function abrir(casos: unknown[]) {
  const { fixture, http } = montar(BandejaDeVinculos, ['SUPERVISOR_CUMPLIMIENTO'])
  http.expectOne(deLista).flush({ items: casos, proximoCursor: null })
  await asentar(fixture)
  return { fixture, http }
}
function tocar(f: ComponentFixture<unknown>, nombre: string) {
  const boton = [...el(f).querySelectorAll('button')].find((b) => (b.getAttribute('aria-label') ?? b.textContent ?? '').includes(nombre))
  boton!.click()
  f.detectChanges()
}
function llenar(f: ComponentFixture<unknown>, decision: string, motivo: string) {
  ;(el(f).querySelector(`input[type=radio][value=${decision}]`) as HTMLInputElement).click()
  const area = el(f).querySelector('textarea')!
  area.value = motivo
  area.dispatchEvent(new Event('input'))
  f.detectChanges()
}

/** CU-143, flujos 6a.5 a 6a.9 **[UI contra HTTP simulado: contrato de publicidad 5.0.0]**. */
describe('Equipo y dueños de negocios · CU-143', () => {
  it('correcto · se resuelve comparando el documento, viaja una sola vez y la lista se actualiza', async () => {
    const { fixture, http } = await abrir([caso({ yaDecidio: true })])
    tocar(fixture, 'Resolver el caso de Persona Del Equipo')
    expect(textoDe(fixture)).toContain(T.dialogo.efecto.IGUAL)
    expect(textoDe(fixture)).toContain(T.dialogo.yaDecidio)
    expect(await axe(el(fixture))).toHaveNoViolations()
    llenar(fixture, 'OTRA_PERSONA', 'Cédula comparada el 25/12')
    tocar(fixture, T.dialogo.guardar)
    tocar(fixture, T.dialogo.guardar)
    const p = http.expectOne(`${GW}/socios/posibles-vinculos/${ID}/resolucion`)
    expect(p.request.body).toEqual({ decision: 'OTRA_PERSONA', motivo: 'Cédula comparada el 25/12' })
    expect(p.request.headers.get('Idempotency-Key')).toBeTruthy()
    p.flush(caso({ estado: 'OTRA_PERSONA' }))
    await asentar(fixture)
    http.expectOne(deLista).flush({ items: [], proximoCursor: null })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.hecho.OTRA_PERSONA)
    expect(textoDe(fixture)).toContain(T.explicacionVacio)
  })

  it('límite · mi propio caso me avisa y no se puede resolver', async () => {
    const { fixture } = await abrir([caso({ esSobreMi: true })])
    expect(textoDe(fixture)).toContain(T.aviso.ABIERTO)
    expect(textoDe(fixture)).toContain(T.mio)
    expect([...el(fixture).querySelectorAll('button')].some((b) => b.textContent?.includes(T.resolver))).toBe(false)
  })

  it('inválido · sin opción ni motivo no sale nada y dice qué falta en cada campo', async () => {
    const { fixture, http } = await abrir([caso()])
    tocar(fixture, 'Resolver el caso de')
    tocar(fixture, T.dialogo.guardar)
    expect(textoDe(fixture)).toContain(T.errores.decision)
    expect(textoDe(fixture)).toContain(T.errores.motivo)
    http.expectNone(`${GW}/socios/posibles-vinculos/${ID}/resolucion`)
  })

  it.each([
    [403, 'AP-CU143-15', T.errores.noPodes],
    [409, 'AP-CU143-17', T.errores.yaResuelto],
    [503, 'AP-CU143-08', T.errores.noSePudo],
  ])('rechazo %s %s: lo dice y conserva lo escrito', async (estado, codigo, mensaje) => {
    const { fixture, http } = await abrir([caso()])
    tocar(fixture, 'Resolver el caso de')
    llenar(fixture, 'MISMA_PERSONA', 'Cédula comparada el 25/12')
    tocar(fixture, T.dialogo.guardar)
    rechazar(http.expectOne(`${GW}/socios/posibles-vinculos/${ID}/resolucion`), estado, codigo)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(mensaje)
    expect(el(fixture).querySelector('textarea')!.value).toBe('Cédula comparada el 25/12')
  })
})
