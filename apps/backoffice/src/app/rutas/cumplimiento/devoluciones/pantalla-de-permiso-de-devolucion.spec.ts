import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { axe } from 'vitest-axe'
import { beforeEach, describe, expect, it } from 'vitest'
import { configurar, GW, montar, responder, texto } from '../../operacion/comun/bandeja.apoyo'
import { PantallaDePermisoDeDevolucion } from './pantalla-de-permiso-de-devolucion'
import { textosPermiso as T } from './textos'

const ID = 'eeeeeeee-0000-4000-8000-000000000084'
const URL = `${GW}/contabilidad/reversos/${ID}/permiso-de-devolucion`
const MOTIVO = 'Compra sintética no entregada, se devuelve'

/** CU-14 · R-BIL-65 · las dos firmas. **[UI contra HTTP simulado]**. */
describe('PantallaDePermisoDeDevolucion', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const raiz = (f: ComponentFixture<unknown>) => f.nativeElement as HTMLElement
  const boton = (f: ComponentFixture<unknown>, rotulo: string) => [...raiz(f).querySelectorAll<HTMLButtonElement>('button')].find((b) => b.textContent?.trim() === rotulo)!
  const campo = (f: ComponentFixture<unknown>, id: string) => raiz(f).querySelector<HTMLInputElement>(`#${id}`)!
  async function escribir(f: ComponentFixture<unknown>, id: string, valor: string) {
    campo(f, id).value = valor
    campo(f, id).dispatchEvent(new Event('input'))
    await f.whenStable()
  }
  const DETALLE = { solicitudId: ID, socioId: ID, estado: 'SIN_PEDIR', monto: { monto: '250.00', moneda: 'BOB' }, destinos: [{ billeteraId: ID, tipo: 'PERSONA', monto: { monto: '250.00', moneda: 'BOB' } }] }
  async function abrir(solicitud = ID, motivo = MOTIVO, ver = true) {
    const f = await montar(PantallaDePermisoDeDevolucion, ['CUMPLIMIENTO_CASOS_DECIDIR'])
    await escribir(f, 'solicitud', solicitud)
    await escribir(f, 'motivo', motivo)
    if (ver && solicitud === ID) {
      boton(f, T.ver).click()
      await responder(f, http.expectOne(URL), DETALLE)
    }
    return f
  }

  it('correcto: pide una sola vez con el motivo y dice que falta la otra firma', async () => {
    const f = await abrir()
    boton(f, T.pedir).click()
    boton(f, T.pedir).click()
    const p = http.expectOne(URL)
    expect(p.request.body).toEqual({ motivo: MOTIVO })
    await responder(f, p, { solicitudId: ID, socioId: ID, estado: 'PEDIDO' }, 201)
    expect(texto(f)).toContain(T.hecho.PEDIDO)
  })

  it('correcto: la otra persona aprueba sin escribir motivo', async () => {
    const f = await abrir(ID, '')
    boton(f, T.aprobar).click()
    await responder(f, http.expectOne(`${URL}/aprobacion`), { solicitudId: ID, socioId: ID, estado: 'APROBADO' })
    expect(texto(f)).toContain(T.hecho.APROBADO)
  })

  it.each([
    ['un motivo corto', ID, 'corto', T.motivoCorto],
  ])('límite: con %s no manda nada y lo dice en el campo', async (_n, solicitud, motivo, dice) => {
    const f = await abrir(solicitud, motivo)
    boton(f, T.pedir).click()
    await f.whenStable()
    f.detectChanges()
    http.expectNone(URL)
    expect(texto(f)).toContain(dice)
  })

  it('límite: un número que no es de solicitud no manda nada y lo dice en el campo', async () => {
    const f = await abrir('123')
    boton(f, T.ver).click()
    await f.whenStable()
    f.detectChanges()
    http.expectNone(URL)
    expect(texto(f)).toContain(T.solicitudInvalida)
  })

  it('correcto: antes de firmar se ve el importe y a dónde vuelve; sin verlo no hay botones de firma', async () => {
    const sinVer = await abrir(ID, MOTIVO, false)
    expect(boton(sinVer, T.pedir)).toBeUndefined()
    boton(sinVer, T.ver).click()
    await responder(sinVer, http.expectOne(URL), DETALLE)
    expect(texto(sinVer)).toContain('250')
    expect(texto(sinVer)).toContain(T.billetera['PERSONA']!)
    await escribir(sinVer, 'solicitud', ID.replace('84', '85'))
    sinVer.detectChanges()
    expect(boton(sinVer, T.pedir)).toBeUndefined()
  })

  it('inválido: un rechazo se dice en palabras de la pantalla y lo escrito no se pierde', async () => {
    const f = await abrir()
    boton(f, T.pedir).click()
    await responder(f, http.expectOne(URL), { codigo: 'AP-CU14-17', mensaje: 'x' }, 422)
    expect(texto(f)).toContain(T.errores['AP-CU14-17']!)
    expect(campo(f, 'motivo').value).toBe(MOTIVO)
  })

  it('correcto: si falta la declaración, la ofrece y después se puede repetir la firma', async () => {
    const f = await abrir()
    boton(f, T.pedir).click()
    await responder(f, http.expectOne(URL), { codigo: 'AP-CU11-29', mensaje: 'x', detalle: { socioId: ID } }, 422)
    boton(f, T.declarar).click()
    const p = http.expectOne(`${GW}/socios/${ID}/declaraciones-sin-vinculo`)
    expect(p.request.body).toEqual({ declaroNoTenerRelacion: true })
    await responder(f, p, { socioId: ID, venceEn: '2027-12-30T00:00:00Z' }, 201)
    expect(texto(f)).toContain(T.declarado)
    expect(boton(f, T.declarar)).toBeUndefined()
  })

  it('límite: sin faltas de accesibilidad', async () => {
    expect((await axe(raiz(await abrir()))).violations).toEqual([])
  })
})
