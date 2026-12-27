import { TestBed } from '@angular/core/testing'
import { Router } from '@angular/router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { axe } from 'vitest-axe'
import { SOCIO, expediente } from '../../publicidad/socios/socios.apoyo'
import { asentar, boton, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { BandejaDeNegocios } from './bandeja-de-negocios'
import { FichaDeNegocio } from './ficha-de-negocio'
import { textosNegocios as T } from './textos'

const URL_DE_LISTA = `${GW}/socios/expedientes`
const URL_DE_FICHA = `${URL_DE_LISTA}/${SOCIO}`
const VER = ['DOCUMENTO_IDENTIDAD_VER']
const doc = (documentoId: string, tipo: 'NIT' | 'PODER_REPRESENTANTE') =>
  ({ documentoId, tipo, tipoContenido: 'application/pdf', tamanoBytes: 2048, huellaSha256: 'a'.repeat(64), estado: 'VIGENTE', creadoEn: '2026-12-01T12:00:00Z', reservado: tipo !== 'NIT' }) as const

/** CU-143 · los negocios vistos por Cumplimiento **[UI contra HTTP simulado: contrato de publicidad 5.5.0]**. */
describe('Negocios de Cumplimiento', () => {
  afterEach(() => vi.restoreAllMocks())

  it('la lista muestra el negocio y su estado, y «Ver» abre la ficha', async () => {
    const { fixture, http } = montar(BandejaDeNegocios, VER)
    http.expectOne((r) => r.url === URL_DE_LISTA).flush({ items: [{ socioId: SOCIO, razonSocial: 'Panadería Sintética SRL', estado: 'EN_REVISION', faltantes: 1, creadoEn: '2026-12-01T12:00:00Z' }] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Panadería Sintética SRL')
    expect(textoDe(fixture)).toContain('En revisión')
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    ;(fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('ap-acciones-de-fila button')!.click()
    expect(ir).toHaveBeenCalledWith(['/cumplimiento/negocios', SOCIO])
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('la lista vacía orienta', async () => {
    const { fixture, http } = montar(BandejaDeNegocios, VER)
    http.expectOne((r) => r.url === URL_DE_LISTA).flush({ items: [] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.vacio)
  })

  it('la ficha ofrece abrir cada documento, con motivo, y no ofrece subir, cribar ni decidir', async () => {
    const { fixture, http } = montar(FichaDeNegocio, VER, 'OPERADOR', { socioId: SOCIO })
    http.expectOne(URL_DE_FICHA).flush(expediente({ documentos: [doc('d-1', 'NIT'), doc('d-2', 'PODER_REPRESENTANTE')] }))
    await asentar(fixture)
    expect(boton(fixture, 'Abrir NIT')).toBeTruthy()
    for (const accion of ['Descargar', 'Subir documento', 'Pedir cribado', 'Aprobar']) expect(boton(fixture, accion)).toBeUndefined()
    boton(fixture, 'Abrir Poder del representante')!.click()
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Para qué lo abrís')
    http.verify()
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it.each([
    [403, T.sinPermiso],
    [404, T.noExiste],
  ])('inválido · %s se explica', async (estado, texto) => {
    const { fixture, http } = montar(FichaDeNegocio, VER, 'OPERADOR', { socioId: SOCIO })
    rechazar(http.expectOne(URL_DE_FICHA), estado)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(texto)
  })
})
