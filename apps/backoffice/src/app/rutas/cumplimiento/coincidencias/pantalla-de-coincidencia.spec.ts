import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { asentar, boton, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { expediente } from '../../publicidad/socios/socios.apoyo'
import { BandejaDeCoincidencias } from './bandeja-de-coincidencias'
import { PantallaDeCoincidencia } from './pantalla-de-coincidencia'
import { textosCoincidencias as T } from './textos'

const ID = 'c4000000-0000-4000-8000-000000000001'
const coincidencia = (p: Record<string, unknown> = {}) => ({
  cribadoId: ID, socioId: expediente().socioId, razonSocial: 'Panadería Sintética SRL', sobre: 'BENEFICIARIO', nombre: 'Dueña Sintética', documentoEnmascarado: '***567',
  estado: 'POR_RESOLVER', intervine: false, listasSimuladas: true, desde: '2026-12-01T12:00:00Z', ...p,
})
const el = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement

async function abrir(p: Record<string, unknown> = {}) {
  const { fixture, http } = montar(PantallaDeCoincidencia, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'], 'OPERADOR', { cribadoId: ID })
  http.expectOne(`${GW}/socios/coincidencias/${ID}`).flush(coincidencia(p))
  await asentar(fixture)
  http.expectOne(`${GW}/socios/expedientes/${expediente().socioId}`).flush(expediente())
  await asentar(fixture)
  return { fixture, http }
}
function llenar(f: ComponentFixture<unknown>, decision: string | null, textos: string[]) {
  if (decision) (el(f).querySelector(`input[type=radio][value=${decision}]`) as HTMLInputElement).click()
  f.detectChanges()
  el(f).querySelectorAll('textarea').forEach((t, i) => {
    t.value = textos[i] ?? ''
    t.dispatchEvent(new Event('input'))
  })
  f.detectChanges()
}
const enviar = (f: ComponentFixture<unknown>) => {
  ;(el(f).querySelector('form button[type=submit]') as HTMLButtonElement).click()
  f.detectChanges()
}
const confirmar = (f: ComponentFixture<unknown>, texto: string) => {
  const dialogo = el(f).querySelector('dialog[open]')!
  ;([...dialogo.querySelectorAll('button')].find((b) => b.textContent?.includes(texto)) as HTMLButtonElement).click()
  f.detectChanges()
}

/** CU-143 paso 6a **[UI contra HTTP simulado: contratos de publicidad 5.0.0 y cumplimiento 3.0.0]**. */
describe('Coincidencias de negocios · CU-143', () => {
  it('bandeja: muestra quién coincide y su estado', async () => {
    const { fixture, http } = montar(BandejaDeCoincidencias, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'])
    http.expectOne((r) => r.url === `${GW}/socios/coincidencias`).flush({ items: [coincidencia({ estado: 'ESPERA_DATOS' })], proximoCursor: null })
    await asentar(fixture)
    for (const t of ['Dueña Sintética', 'Beneficiario final', 'Espera datos']) expect(textoDe(fixture)).toContain(t)
  })

  it('bandeja vacía: dice cuándo aparece algo', async () => {
    const vacia = montar(BandejaDeCoincidencias, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'])
    vacia.http.expectOne((r) => r.url === `${GW}/socios/coincidencias`).flush({ items: [], proximoCursor: null })
    await asentar(vacia.fixture)
    expect(textoDe(vacia.fixture)).toContain(T.lista.explicacionVacio)
  })

  it('correcto · descartar pide confirmación, manda motivo y evidencia una sola vez y dice qué sigue', async () => {
    const { fixture, http } = await abrir()
    expect(textoDe(fixture)).toContain('Listas simuladas: no sirve como control real')
    llenar(fixture, 'DESCARTADA', ['Homónimo: otra fecha de nacimiento', 'Cédula revisada el 25/12'])
    enviar(fixture)
    http.expectNone(`${GW}/cribados/${ID}/resolucion`)
    confirmar(fixture, 'Descartar coincidencia')
    confirmar(fixture, '')
    const p = http.expectOne(`${GW}/cribados/${ID}/resolucion`)
    expect(p.request.body).toEqual({ decision: 'DESCARTADA', fundamento: 'Homónimo: otra fecha de nacimiento', evidencia: 'Cédula revisada el 25/12' })
    expect(p.request.headers.get('Idempotency-Key')).toBeTruthy()
    p.flush({})
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.decidir.hecho.DESCARTADA)
    expect(el(fixture).querySelector('form')).toBeNull()
  })

  it('límite · pedir datos exige elegir alguno, no pide evidencia ni confirmación, y no manda el motivo como dato', async () => {
    const { fixture, http } = await abrir()
    llenar(fixture, 'PEDIR_DATOS', ['Falta comparar el domicilio'])
    enviar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.datos)
    const casilla = [...el(fixture).querySelectorAll('ap-casilla')].find((c) => c.textContent?.includes('domicilio'))!.querySelector('input')!
    casilla.click()
    enviar(fixture)
    const p = http.expectOne(`${GW}/cribados/${ID}/pedidos-de-datos`)
    expect(p.request.body).toEqual({ datos: ['DOMICILIO'], fundamento: 'Falta comparar el domicilio' })
    p.flush({})
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.decidir.hecho.PEDIR_DATOS)
  })

  it('inválido · sin decidir marca cada campo y no toca la red', async () => {
    const { fixture, http } = await abrir()
    enviar(fixture)
    for (const m of [T.errores.decision, T.errores.fundamento, T.errores.evidencia]) expect(textoDe(fixture)).toContain(m)
    expect(el(fixture).querySelector('dialog[open]')).toBeNull()
    http.verify()
  })

  it('cuatro ojos · quien cargó el alta la mira y no tiene con qué decidir', async () => {
    const { fixture } = await abrir({ intervine: true })
    expect(textoDe(fixture)).toContain(T.errores.intervine)
    expect(el(fixture).querySelector('form')).toBeNull()
  })

  it.each([
    [403, 'AP-CU143-18', T.errores.intervine],
    [409, 'AP-CU143-10', T.errores.yaResuelta],
    [503, 'AP-CU143-08', T.errores.noSePudo],
  ])('inválido · %i %s se explica y lo escrito se conserva', async (estado, codigo, mensaje) => {
    const { fixture, http } = await abrir()
    llenar(fixture, 'CONFIRMADA', ['Es la misma persona de la lista', 'Consulta del registro'])
    enviar(fixture)
    confirmar(fixture, 'Confirmar coincidencia')
    rechazar(http.expectOne(`${GW}/cribados/${ID}/resolucion`), estado, codigo)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(mensaje)
    expect(el(fixture).querySelector('textarea')!.value).toBe('Es la misma persona de la lista')
  })

  it('confirmada · solo ofrece liberar, con motivo, evidencia y confirmación, y lo manda a su operación', async () => {
    const { fixture, http } = await abrir({ estado: 'CONFIRMADA' })
    expect(textoDe(fixture)).toContain(T.estado.CONFIRMADA)
    expect(el(fixture).querySelector('input[type=radio]')).toBeNull()
    enviar(fixture)
    for (const m of [T.errores.fundamento, T.errores.evidencia]) expect(textoDe(fixture)).toContain(m)
    llenar(fixture, null, ['Resolución judicial sintética', 'Expediente sintético 1'])
    enviar(fixture)
    http.expectNone(`${GW}/cribados/${ID}/liberacion`)
    confirmar(fixture, 'Liberar negocio')
    const p = http.expectOne(`${GW}/cribados/${ID}/liberacion`)
    expect(p.request.body).toEqual({ fundamento: 'Resolución judicial sintética', evidencia: 'Expediente sintético 1' })
    rechazar(p, 409, 'AP-CU143-16')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.errores.yaLiberada)
  })

  it('por aclarar · dice que el negocio está frenado sin un control que la respalde y solo ofrece liberar', async () => {
    const { fixture } = await abrir({ estado: 'POR_ACLARAR' })
    expect(textoDe(fixture)).toContain(T.estado.POR_ACLARAR)
    expect(textoDe(fixture)).toContain(T.decidir.explicacionPorAclarar)
    expect(el(fixture).querySelector('input[type=radio]')).toBeNull()
    expect(textoDe(fixture)).toContain('Liberar negocio')
  })

  it('confirmada por quien la mira · dice que la libera otra persona y no ofrece hacerlo', async () => {
    const { fixture } = await abrir({ estado: 'CONFIRMADA', laConfirme: true })
    expect(textoDe(fixture)).toContain(T.errores.laConfirmaste)
    expect(el(fixture).querySelector('form')).toBeNull()
  })

  it('bandeja · el filtro pide al servidor las que frenan a un negocio', async () => {
    const { fixture, http } = montar(BandejaDeCoincidencias, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'])
    http.expectOne((r) => r.url === `${GW}/socios/coincidencias` && !r.params.has('frenan')).flush({ items: [], proximoCursor: null })
    await asentar(fixture)
    const filtro = [...el(fixture).querySelectorAll('select')].find((s) => s.textContent?.includes(T.lista.filtro.frenan))!
    filtro.value = 'si'
    filtro.dispatchEvent(new Event('change'))
    await asentar(fixture)
    http.expectOne((r) => r.url === `${GW}/socios/coincidencias` && r.params.get('frenan') === 'true').flush({ items: [coincidencia({ estado: 'CONFIRMADA' })], proximoCursor: null })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.estado.CONFIRMADA)
  })

  it('ya resuelta (404) y sin permiso (403) se dicen; un 500 ofrece reintentar', async () => {
    for (const [estado, mensaje] of [[404, T.detalle.noExiste], [403, T.detalle.sinPermiso], [500, T.detalle.errorTitulo]] as const) {
      const { fixture, http } = montar(PantallaDeCoincidencia, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'], 'OPERADOR', { cribadoId: ID })
      rechazar(http.expectOne(`${GW}/socios/coincidencias/${ID}`), estado)
      await asentar(fixture)
      expect(textoDe(fixture)).toContain(mensaje)
      expect(!!boton(fixture, 'Volver a intentar')).toBe(estado === 500)
      fixture.destroy()
      const { TestBed } = await import('@angular/core/testing')
      TestBed.resetTestingModule()
    }
  })
})
