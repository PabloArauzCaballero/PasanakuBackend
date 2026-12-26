import { describe, expect, it } from 'vitest'
import type { Bandeja } from '../compartido/bandeja-por-cursor'
import { asentar, bandejaDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { cuantoFalta, type PlazoPendiente } from '../dominio/cu06-plazos'
import { BandejaDePlazos } from './bandeja-de-plazos'
import { textosPlazos as T } from './textos'

const URL = `${GW}/uif/plazos`
const plazo = (n: number, cambios: object = {}) => ({ tipo: 'RECLAMO', referenciaId: `p-${n}`, referencia: `REC-${n}`, venceEl: '2020-01-01', situacion: 'VENCIDO', ...cambios })
const pagina = (items: object[], cambios: object = {}) => ({ items, vencidos: 0, porVencer: 0, sinPlazo: 0, proximoDespuesDe: null, proximoDespuesDeId: null, ...cambios })
const abrir = (permisos: string[] = ['CUMPLIMIENTO_REPORTAR']) => montar(BandejaDePlazos, permisos)
const enlaces = (fixture: ReturnType<typeof abrir>['fixture']) => [...(fixture.nativeElement as HTMLElement).querySelectorAll('td a, li a')].map((a) => a.getAttribute('href'))

/** CU-06 · la pantalla de plazos, contra un doble HTTP con la forma de cumplimiento 3.5.0. */
describe('BandejaDePlazos · CU-06', () => {
  it('correcto: dice qué hay que hacer, cuánto se pasó y a dónde ir, con los totales de todo', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === URL).flush(pagina([plazo(1), plazo(2, { tipo: 'REPORTE', referencia: 'PCC-01 2026-12', venceEl: '2999-01-15', situacion: 'POR_VENCER' })], { vencidos: 7, porVencer: 3 }))
    await asentar(fixture)
    for (const t of ['Responder un reclamo', 'REC-1', 'Enviar un reporte', '7 vencidos y 3 por vencer']) expect(textoDe(fixture)).toContain(t)
    expect(enlaces(fixture), 'el de reclamos no se ofrece: esta sesión no lo puede abrir').toEqual(['/cumplimiento/uif/reportes'])
  })

  it('sin plazo definido lo dice, y no muestra una fecha inventada', async () => {
    const { fixture, http } = abrir(['CUMPLIMIENTO_REPORTAR', 'CUMPLIMIENTO_ALERTAS'])
    http.expectOne((r) => r.url === URL).flush(pagina([plazo(1, { tipo: 'ALERTA_SIN_ANALISTA', referencia: 'ALTA', venceEl: null, situacion: 'SIN_PLAZO' }), plazo(2, { tipo: 'REVISION_CONOCIMIENTO', referencia: null })], { sinPlazo: 1, vencidos: 1 }))
    await asentar(fixture)
    for (const t of ['Plazo sin definir', T.sinDefinir, 'Severidad alta', 'Registrar la revisión']) expect(textoDe(fixture)).toContain(t)
    expect(enlaces(fixture)).toEqual(['/cumplimiento/alertas'])
  })

  it('límite: la página siguiente va con su cursor', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === URL && !r.params.has('despuesDe')).flush(pagina([plazo(1)], { proximoDespuesDe: '9999-12-31T00:00:00Z', proximoDespuesDeId: 'p-1' }))
    await asentar(fixture)
    bandejaDe<Bandeja<PlazoPendiente>>(fixture).irAPagina(2)
    await asentar(fixture)
    http.expectOne((r) => r.params.get('despuesDe') === '9999-12-31T00:00:00Z' && r.params.get('despuesDeId') === 'p-1').flush(pagina([plazo(2)]))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('REC-2')
  })

  it('vacío, error y sin permiso: cada uno dice qué pasa', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === URL).flush(pagina([]))
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.vacio)
    for (const [estado, codigo, espera] of [[500, 'AP-INT-01', 'Volver a intentar'], [403, 'AP-SEG-01', 'No tenés acceso a esta bandeja']] as const) {
      void bandejaDe<Bandeja<PlazoPendiente>>(fixture).recargar()
      await asentar(fixture)
      rechazar(http.expectOne((r) => r.url === URL), estado, codigo)
      await asentar(fixture)
      expect(textoDe(fixture)).toContain(espera)
    }
  })

  it('dominio: los días se cuentan en Bolivia, no en la hora de quien mira', () => {
    // 23:30 del 14 en Bolivia ya es el 15 en Greenwich.
    const ahora = new Date('2026-12-15T03:30:00Z')
    const dice = (situacion: string, venceEl: string) => cuantoFalta({ situacion: situacion as PlazoPendiente['situacion'], venceEl }, ahora).texto
    expect(dice('POR_VENCER', '2026-12-14')).toBe('Vence hoy')
    expect(dice('POR_VENCER', '2026-12-15')).toBe('Vence mañana')
    expect(dice('POR_VENCER', '2026-12-20')).toBe('Vence en 6 días')
    expect(dice('VENCIDO', '2026-12-14')).toBe('Venció hoy')
    expect(dice('VENCIDO', '2026-12-13')).toBe('Venció ayer')
    expect(dice('VENCIDO', '2026-12-04')).toBe('Venció hace 10 días')
  })
})
