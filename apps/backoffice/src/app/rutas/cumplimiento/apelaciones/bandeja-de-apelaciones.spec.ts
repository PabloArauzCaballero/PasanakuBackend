import { Router } from '@angular/router'
import { TestBed } from '@angular/core/testing'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { ID } from '../descargos/descargo.pruebas'
import { FILA } from './apelacion.pruebas'
import { BandejaDeApelaciones } from './bandeja-de-apelaciones'
import { diasHasta } from './dominio/apelaciones'
import { textosApelaciones } from './textos'

const T = textosApelaciones.lista
const URL = `${GW}/incumplimientos/apelaciones`
const HOY = '2026-12-10T15:00:00Z'

async function con(items: unknown[]) {
  const m = montar(BandejaDeApelaciones, ['INCUMPLIMIENTO_RESOLVER'])
  m.http.expectOne((r) => r.url === URL).flush({ items, pagina: 1, limite: 25, total: items.length })
  await asentar(m.fixture)
  return m
}

/** CU-25 · la cola de apelaciones **[UI contra HTTP simulado: contrato real de garantía 5.3.0]**. */
describe('BandejaDeApelaciones · listarApelacionesPendientes', () => {
  beforeEach(() => vi.spyOn(Date, 'now').mockReturnValue(new Date(HOY).getTime()))
  afterEach(() => vi.restoreAllMocks())

  it('con datos: dice hace cuánto espera, cuánto queda y que la podés resolver; «Ver» abre el caso', async () => {
    const { fixture } = await con([FILA])
    const t = textoDe(fixture)
    expect(t).toContain('EXP-PRUEBA-0001')
    expect(t).toContain('hace 2 días')
    expect(t).toContain('quedan 3 días')
    expect(t).toContain(T.podesVos)
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true)
    ;(fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('ap-acciones-de-fila button')!.click()
    expect(ir).toHaveBeenCalledWith(['/cumplimiento/apelaciones', ID])
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('límite: a quien resolvió el descargo le dice, sin decir quién fue, que le toca a otra persona', async () => {
    const { fixture } = await con([{ ...FILA, impedimento: 'RESOLVIO_EL_DESCARGO' }])
    expect(textoDe(fixture)).toContain(T.otraPersona)
    expect(textoDe(fixture)).not.toContain(T.podesVos)
  })

  it('límite: el plazo vencido se dice con palabras', async () => {
    const { fixture } = await con([{ ...FILA, resolverAntesDe: '2026-12-10T14:59:59Z' }])
    expect(textoDe(fixture)).toContain(T.vencida)
  })

  it.each([
    ['2026-12-10T15:00:00Z', 0],
    ['2026-12-11T03:59:59Z', 0],
    ['2026-12-11T04:00:00Z', 1],
    ['2026-12-10T14:59:59Z', null],
  ])('límite: hasta %s quedan %s días contados en La Paz', (plazo, dias) => {
    expect(diasHasta(plazo, new Date(HOY).getTime())).toBe(dias)
  })

  it('cargando y vacío: primero la espera, después un vacío que orienta', async () => {
    const { fixture, http } = montar(BandejaDeApelaciones, ['INCUMPLIMIENTO_RESOLVER'])
    expect((fixture.nativeElement as HTMLElement).querySelector('ap-esqueleto')).toBeTruthy()
    http.expectOne((r) => r.url === URL).flush({ items: [], pagina: 1, limite: 25, total: 0 })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.vacio)
    expect(textoDe(fixture)).toContain(T.explicacionVacio)
  })

  it.each([
    [403, 'No tenés acceso a esta bandeja'],
    [500, 'No se pudo cargar la bandeja'],
  ])('error: un %i se explica sin el texto del servidor', async (estado, dice) => {
    const { fixture, http } = montar(BandejaDeApelaciones, ['INCUMPLIMIENTO_RESOLVER'])
    rechazar(http.expectOne((r) => r.url === URL), estado, 'AP-X')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(dice)
    expect(textoDe(fixture)).not.toContain('texto del servidor')
    expect(filasDe(fixture)).toHaveLength(0)
  })
})
