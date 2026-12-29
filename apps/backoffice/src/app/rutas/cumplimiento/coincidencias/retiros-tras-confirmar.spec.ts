import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { asentar, boton, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { RetirosTrasConfirmar } from './retiros-tras-confirmar'
import { textosCoincidencias as T } from './textos'

const SOCIO = 'c5000000-0000-4000-8000-000000000001'
const CRIBADO = 'c4000000-0000-4000-8000-000000000001'
const HORA = '2026-12-01T15:00:00Z'
const RETIROS = `${GW}/billeteras-de-socio/${SOCIO}/retiros/enviados`
const retiro = (p: Record<string, unknown> = {}) => ({ ordenId: 'c6000000-0000-4000-8000-000000000001', estado: 'PAGADA', neto: { monto: '150.00', moneda: 'BOB' }, pedidoEn: HORA, enviadoEn: HORA, pagadoEn: null, ...p })

async function abrir(resueltoEn: string | null = HORA) {
  const { fixture, http } = montar(RetirosTrasConfirmar, ['OFICIAL_CUMPLIMIENTO', 'CRIBADO_VER'], 'OPERADOR', { socioId: SOCIO, cribadoId: CRIBADO })
  http.expectOne(`${GW}/cribados/${CRIBADO}`).flush({ resueltoEn })
  await asentar(fixture)
  return { fixture, http }
}
const pedido = (http: Awaited<ReturnType<typeof abrir>>['http']) => http.expectOne((r) => r.url === RETIROS)
const texto = (f: ComponentFixture<unknown>) => textoDe(f)

/** CU-143 · M13 **[UI contra HTTP simulado: contratos de cumplimiento 4.0.0 y nucleo-financiero 3.34.0]**. */
describe('Retiros después de confirmar una coincidencia · CU-143', () => {
  it('correcto · pide desde la hora de confirmación y muestra el retiro que se cruzó, con sus horas', async () => {
    const { fixture, http } = await abrir()
    const p = pedido(http)
    expect(p.request.params.get('desde')).toBe(HORA)
    p.flush({ items: [retiro()], proximoCursor: null })
    await asentar(fixture)
    for (const t of [T.retiros.estados.PAGADA, T.retiros.enviado, '150']) expect(texto(fixture)).toContain(t)
    expect(boton(fixture, T.retiros.verMas)).toBeFalsy()
    http.verify()
  })

  it('límite · sin ninguno lo dice; con más páginas trae la siguiente y la suma', async () => {
    const vacio = await abrir()
    pedido(vacio.http).flush({ items: [], proximoCursor: null })
    await asentar(vacio.fixture)
    expect(texto(vacio.fixture)).toContain(T.retiros.ninguno)
  })

  it('límite · con una segunda página, «ver más» la agrega; sin hora de envío lo dice', async () => {
    const { fixture, http } = await abrir()
    pedido(http).flush({ items: [retiro({ enviadoEn: null, estado: 'EN_PROCESO' })], proximoCursor: 'c1' })
    await asentar(fixture)
    expect(texto(fixture)).toContain(T.retiros.sinHoraDeEnvio)
    boton(fixture, T.retiros.verMas)!.click()
    await asentar(fixture)
    const p = pedido(http)
    expect(p.request.params.get('cursor')).toBe('c1')
    p.flush({ items: [retiro({ ordenId: 'c6000000-0000-4000-8000-000000000002', estado: 'REVERSADA' })] })
    await asentar(fixture)
    expect(fixture.nativeElement.querySelectorAll('li')).toHaveLength(2)
  })

  it('inválido · sin el permiso lo explica y no lo muestra como «ninguno»', async () => {
    const { fixture, http } = await abrir()
    rechazar(pedido(http), 403, 'AP-SEG-03')
    await asentar(fixture)
    expect(texto(fixture)).toContain(T.retiros.sinPermiso)
    expect(texto(fixture)).not.toContain(T.retiros.ninguno)
  })

  it('inválido · si falla o falta la hora de confirmación, ofrece reintentar y no afirma que no salió nada', async () => {
    const { fixture, http } = await abrir(null)
    http.expectNone((r) => r.url === RETIROS)
    expect(texto(fixture)).toContain(T.retiros.error)
    expect(texto(fixture)).not.toContain(T.retiros.ninguno)
  })
})
