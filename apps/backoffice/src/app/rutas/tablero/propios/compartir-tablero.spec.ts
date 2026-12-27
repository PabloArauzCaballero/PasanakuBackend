import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import type { Tablero } from 'clientes/angular/auditoria'
import { expect, it } from 'vitest'
import { asentar, GW, montar } from '../../cumplimiento/compartido/pruebas.apoyo'
import { CompartirTablero } from './compartir-tablero'

const API = `${GW}/indicadores`
const tablero = (id: string) =>
  ({ id, nombre: 'Mis lunes', granularidad: 'MES', propio: true, areas: [], version: 4, actualizadoEn: '2026-12-25T12:00:00Z', tarjetas: ['SALDO_CARGADO', 'GRUPOS_NUEVOS'].map((codigo) => ({ codigo, forma: 'CIFRA', sinPermiso: false })) }) as unknown as Tablero
const DISPONIBLES = { items: [{ codigo: 'SALDO_CARGADO', familia: 'FINANZAS', formula: 'a', areas: ['FINANCIERO'] }, { codigo: 'GRUPOS_NUEVOS', familia: 'NEGOCIO', formula: 'b', areas: ['FINANCIERO', 'COMERCIAL'] }] }

async function copiar(fixture: ComponentFixture<unknown>, http: HttpTestingController): Promise<string | null> {
  ;(fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('[data-area=COMERCIAL] button')!.click()
  await asentar(fixture)
  const pedido = http.expectOne((r) => r.method === 'POST' && r.url === `${API}/tableros`)
  // Un corte: no se sabe si la copia se guardó, así que el intento sigue abierto.
  pedido.error(new ProgressEvent('error'))
  await asentar(fixture)
  return pedido.request.headers.get('Idempotency-Key')
}

it('límite: el mismo cajón con dos tableros de igual versión usa dos claves; repetir el mismo, la misma', async () => {
  const { fixture, http } = montar(CompartirTablero, ['TABLERO_COMPARTIR'], 'OPERADOR', { tablero: tablero('uno'), abierto: true })
  http.expectOne(`${API}/disponibles`).flush(DISPONIBLES)
  await asentar(fixture)
  const primera = await copiar(fixture, http)
  expect(primera).toBeTruthy()
  expect(await copiar(fixture, http)).toBe(primera)
  fixture.componentRef.setInput('tablero', tablero('dos'))
  await asentar(fixture)
  expect(await copiar(fixture, http)).not.toBe(primera)
})
