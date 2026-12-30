import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { RepartoDeRecargosSobrantes } from './reparto-de-recargos'

/** **UI contra HTTP simulado** del reparto de recargos sobrantes (CU-29). Datos sintéticos. */
const GRUPO = '29000000-0000-4000-8000-000000000001'
const PREPARAR = `${GW}/garantia/fondos/${GRUPO}/reparto-de-recargos`
const AUTORIZAR = `${PREPARAR}/autorizacion`
const RESPUESTA = { grupoId: GRUPO, monto: '15.00' }

type Pantalla = ComponentFixture<RepartoDeRecargosSobrantes>

describe('RepartoDeRecargosSobrantes · [UI contra HTTP simulado] CU-29', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  const escribir = async (f: Pantalla, valor: string) => {
    f.componentInstance['escribir'](valor)
    await asentar(f)
  }
  const pulsar = async (f: Pantalla, nombre: string) => {
    boton(f, nombre)!.click()
    await asentar(f)
  }

  it('cada permiso ofrece solo su firma', async () => {
    const prepara = await montar(RepartoDeRecargosSobrantes, ['REPARTO_RECARGOS_PREPARAR'])
    expect(boton(prepara, 'Preparar el reparto')).toBeDefined()
    expect(boton(prepara, 'Autorizar el reparto')).toBeUndefined()
    const autoriza = await montar(RepartoDeRecargosSobrantes, ['REPARTO_RECARGOS_AUTORIZAR'])
    expect(boton(autoriza, 'Preparar el reparto')).toBeUndefined()
    expect(boton(autoriza, 'Autorizar el reparto')).toBeDefined()
  })

  it('límite: un identificador incompleto no llega a pedir nada', async () => {
    const f = await montar(RepartoDeRecargosSobrantes, ['REPARTO_RECARGOS_PREPARAR'])
    await escribir(f, '2900')
    await pulsar(f, 'Preparar el reparto')
    expect(texto(f)).toContain('Ese identificador no está completo.')
    http.expectNone(() => true)
  })

  it('pide confirmación; cancelar no manda nada y confirmar manda una sola vez', async () => {
    const f = await montar(RepartoDeRecargosSobrantes, ['REPARTO_RECARGOS_AUTORIZAR'])
    await escribir(f, GRUPO)
    await pulsar(f, 'Autorizar el reparto')
    expect(texto(f)).toContain('no se puede deshacer')
    await pulsar(f, 'Cancelar')
    http.expectNone(() => true)
    await pulsar(f, 'Autorizar el reparto')
    boton(f, 'Sí, confirmar')!.click()
    boton(f, 'Sí, confirmar')!.click()
    const pedido = http.expectOne(AUTORIZAR)
    expect(pedido.request.method).toBe('POST')
    await responder(f, pedido, RESPUESTA)
    expect(texto(f)).toContain('Reparto autorizado:')
    expect(texto(f)).toContain('15,00')
  })

  it('error: el importe cambió ⇒ lo explica en palabras y no dice que quedó hecho', async () => {
    const f = await montar(RepartoDeRecargosSobrantes, ['REPARTO_RECARGOS_PREPARAR'])
    await escribir(f, GRUPO)
    await pulsar(f, 'Preparar el reparto')
    await pulsar(f, 'Sí, confirmar')
    await responder(f, http.expectOne(PREPARAR), { codigo: 'AP-CU29-08', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(texto(f)).toContain('con el mismo importe')
    expect(texto(f)).not.toContain('crudo')
    expect(texto(f)).not.toContain('Quedó preparado')
  })
})
