import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { PartidasAAclarar } from './partidas-a-aclarar'

/** **UI contra HTTP simulado** de las partidas a aclarar (CU-29). Datos sintéticos. */
const LISTA = `${GW}/garantia/partidas-a-aclarar`
const ID = '29000000-0000-4000-8000-000000000001'
const partida = (cambios: object = {}) => ({ partidaId: ID, grupoId: '29000000-0000-4000-8000-000000000002', monto: '37.50', moneda: 'BOB', origen: 'APORTE', propuesta: false, propuestaPorMi: false, conQuienDevolver: true, ...cambios })
const PREPARA = 'REPARTO_RECARGOS_PREPARAR'
const AUTORIZA = 'REPARTO_RECARGOS_AUTORIZAR'

describe('PartidasAAclarar · [UI contra HTTP simulado] CU-29', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const abrir = async (permisos: string[], partidas: object[]) => {
    const f = await montar(PartidasAAclarar, permisos)
    await responder(f, http.expectOne(LISTA), { partidas })
    return f
  }
  const pulsar = async (f: ComponentFixture<unknown>, nombre: string) => {
    boton(f, nombre)!.click()
    await asentar(f)
  }
  const escribirMotivo = async (f: ComponentFixture<unknown>, valor: string) => {
    const area = (f.nativeElement as HTMLElement).querySelector('textarea')!
    area.value = valor
    area.dispatchEvent(new Event('input'))
    await asentar(f)
  }

  it('propone con motivo, ve importe y destino, y manda una sola vez', async () => {
    const f = await abrir([PREPARA], [partida()])
    await pulsar(f, 'Proponer devolución')
    expect(texto(f)).toContain('37,50')
    expect(texto(f)).toContain('Billetera de quien la pagó')
    expect(boton(f, 'Enviar propuesta')!.disabled).toBe(true)
    await escribirMotivo(f, 'pago de más')
    boton(f, 'Enviar propuesta')!.click()
    boton(f, 'Enviar propuesta')?.click()
    const pedido = http.expectOne(`${LISTA}/${ID}/propuesta`)
    expect(pedido.request.body).toEqual({ motivo: 'pago de más' })
    await responder(f, pedido, { partidaId: ID, yaEstaba: false })
    await responder(f, http.expectOne(LISTA), { partidas: [partida({ propuesta: true, propuestaPorMi: true })] })
    expect(texto(f)).toContain('Propuesta enviada')
  })

  it('quien propuso no ve autorizar, aunque tenga las dos firmas', async () => {
    const f = await abrir([PREPARA, AUTORIZA], [partida({ propuesta: true, propuestaPorMi: true })])
    expect(boton(f, 'Autorizar devolución')).toBeUndefined()
    expect(texto(f)).toContain('La propusiste vos')
  })

  it('cada permiso ofrece solo su firma', async () => {
    const soloAutoriza = await abrir([AUTORIZA], [partida()])
    expect(boton(soloAutoriza, 'Proponer devolución')).toBeUndefined()
    const soloPrepara = await abrir([PREPARA], [partida({ propuesta: true })])
    expect(boton(soloPrepara, 'Autorizar devolución')).toBeUndefined()
  })

  it('autoriza otra persona y el rechazo del servidor se muestra en palabras', async () => {
    const f = await abrir([AUTORIZA], [partida({ propuesta: true })])
    await pulsar(f, 'Autorizar devolución')
    expect(texto(f)).toContain('no se puede deshacer')
    await escribirMotivo(f, 'revisado')
    await pulsar(f, 'Autorizar y devolver')
    await responder(f, http.expectOne(`${LISTA}/${ID}/autorizacion`), { codigo: 'AP-CU29-08', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(texto(f)).toContain('No se pudo autorizar.')
    expect(texto(f)).not.toContain('crudo')
    expect((f.nativeElement as HTMLElement).querySelector('textarea')!.value).toBe('revisado')
  })

  it('mientras la firma viaja no se cierra con Cancelar ni Escape, y el doble clic manda una sola', async () => {
    const f = await abrir([AUTORIZA], [partida({ propuesta: true })])
    await pulsar(f, 'Autorizar devolución')
    await escribirMotivo(f, 'revisado')
    boton(f, 'Autorizar y devolver')!.click()
    boton(f, 'Autorizar y devolver')?.click()
    await asentar(f)
    const pedido = http.expectOne(`${LISTA}/${ID}/autorizacion`)
    boton(f, 'Cancelar')!.click()
    ;(f.nativeElement as HTMLElement).querySelector('dialog')!.dispatchEvent(new Event('cancel', { cancelable: true }))
    await asentar(f)
    expect((f.nativeElement as HTMLElement).querySelector('textarea')).not.toBeNull()
    http.expectNone(LISTA)
    await responder(f, pedido, { partidaId: ID, yaEstaba: false })
    await responder(f, http.expectOne(LISTA), { partidas: [] })
    expect(texto(f)).toContain('Devolución autorizada.')
  })

  it('un 400 queda en el campo del motivo', async () => {
    const f = await abrir([PREPARA], [partida()])
    await pulsar(f, 'Proponer devolución')
    await escribirMotivo(f, 'x')
    await pulsar(f, 'Enviar propuesta')
    await responder(f, http.expectOne(`${LISTA}/${ID}/propuesta`), { codigo: 'AP-CU00-10', mensaje: 'crudo', trazaId: 't' }, 400)
    expect(texto(f)).toContain('Revisá el motivo')
  })

  it('límite: sin quién la pagó no ofrece firma; vacío orienta', async () => {
    const sin = await abrir([PREPARA, AUTORIZA], [partida({ conQuienDevolver: false })])
    expect(boton(sin, 'Proponer devolución')).toBeUndefined()
    expect(texto(sin)).toContain('No consta quién la pagó')
    const vacia = await abrir([PREPARA], [])
    expect(texto(vacia)).toContain('No hay partidas a aclarar.')
  })

  it('apagado: lo explica y no muestra una falla', async () => {
    const f = await montar(PartidasAAclarar, [PREPARA])
    expect((f.nativeElement as HTMLElement).querySelector('ap-esqueleto')).not.toBeNull()
    await responder(f, http.expectOne(LISTA), { codigo: 'AP-CU29-08', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(texto(f)).toContain('están apagadas')
    expect(texto(f)).not.toContain('Volver a intentar')
  })

  it('error: ofrece reintentar', async () => {
    const f = await montar(PartidasAAclarar, [PREPARA])
    await responder(f, http.expectOne(LISTA), { codigo: 'AP-GW-500', mensaje: 'crudo', trazaId: 'traza-1' }, 500)
    expect(texto(f)).toContain('no se pudo cargar')
    expect(texto(f)).not.toContain('crudo')
  })
})
