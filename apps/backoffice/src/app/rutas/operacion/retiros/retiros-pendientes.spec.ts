import type { HttpTestingController } from '@angular/common/http/testing'
import { ejemploDe } from '@aportaya/simulado'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, boton, configurar, filasDe, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import { esperaEnPalabras, estaEnfriando, type RetiroPendiente } from './dominio/cu11-retiros-pendientes'
import { RetirosPendientes } from './retiros-pendientes'

/** **UI contra HTTP simulado** de `listarRetirosPendientes` (CU-11 / CU-149). Página del ejemplo generado del contrato (sintética). */
const URL = `${GW}/contabilidad/retiros-pendientes`
type Pagina = { items: RetiroPendiente[]; proximoDespuesDe: string | null; proximoDespuesDeId: string | null }
const OK = ejemploDe('nucleo-financiero', 'listarRetirosPendientes', 'ok').cuerpo as Pagina
const VACIA: Pagina = { items: [], proximoDespuesDe: null, proximoDespuesDeId: null }
const CURSOR = { proximoDespuesDe: '2026-12-24T10:00:00Z', proximoDespuesDeId: '11111111-1111-4111-8111-111111111111' }
const fila = (n: number, cambios: object) => ({ ...OK.items[0]!, ordenId: `${n}`.repeat(8) + '-0000-4000-8000-000000000000', ...cambios }) as RetiroPendiente
const DEMORADO = fila(1, { horasEsperando: 24, de: 'NEGOCIO', estado: 'AUTORIZADA', noAntesDe: null })
const A_TIEMPO = fila(2, { horasEsperando: 23, de: 'PERSONA', estado: 'EN_PROCESO' })

describe('RetirosPendientes · [UI contra HTTP simulado] condición 133', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))
  const pedido = () => http.expectOne((r) => r.url === URL)
  const l = (f: { componentInstance: RetirosPendientes }) => f.componentInstance['l']
  const filasDeLaTabla = (f: { nativeElement: unknown }) => [...(f.nativeElement as HTMLElement).querySelectorAll('tbody tr')].map((tr) => tr.textContent ?? '')

  it('aceptado: respeta el orden del servidor y Siguiente va con despuesDe y despuesDeId', async () => {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER'])
    const primera = pedido()
    expect(primera.request.params.keys()).toEqual(['limite'])
    await responder(f, primera, { items: [DEMORADO, A_TIEMPO], ...CURSOR })
    expect(filasDe<RetiroPendiente>(f)).toEqual([DEMORADO, A_TIEMPO])
    boton(f, 'Siguiente')!.click()
    const segunda = pedido()
    expect(segunda.request.params.get('despuesDe')).toBe(CURSOR.proximoDespuesDe)
    expect(segunda.request.params.get('despuesDeId')).toBe(CURSOR.proximoDespuesDeId)
    await responder(f, segunda, VACIA)
  })

  it('límite: a las 24 horas se marca con texto y a las 23 no', async () => {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER'])
    await responder(f, pedido(), { ...VACIA, items: [DEMORADO, A_TIEMPO] })
    const [demorado, aTiempo] = filasDeLaTabla(f)
    expect(demorado).toContain('1 día')
    expect(demorado).toContain('Un día o más')
    expect(demorado).toContain('Ya puede salir')
    expect(aTiempo).toContain('23 h')
    expect(aTiempo).toContain('Ya se envió')
    expect(aTiempo).not.toContain('Un día o más')
  })

  it('aceptado: con solo el permiso de auditoría es de lectura: lo único que ofrece la fila es copiar su número; no se descarga', async () => {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER'])
    await responder(f, pedido(), { ...VACIA, items: [DEMORADO] })
    const botones = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-tabla-de-datos button')]
    expect(botones.map((b) => b.getAttribute('aria-label') ?? b.textContent?.trim())).toEqual([`Copiar ${DEMORADO.ordenId}`])
    expect(texto(f)).toContain(DEMORADO.ordenId)
    expect(texto(f)).not.toContain('Exportar')
    expect(texto(f)).not.toContain('Descargar')
  })

  it('aceptado: los filtros de espera, estado y de quién trabajan sobre la página', async () => {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER'])
    await responder(f, pedido(), { ...VACIA, items: [DEMORADO, A_TIEMPO] })
    for (const [filtro, valor] of [['espera', 'Un día o más'], ['estado', 'AUTORIZADA'], ['de', 'NEGOCIO']] as const) {
      l(f).filtrar(filtro, valor)
      await asentar(f)
      expect(filasDe<RetiroPendiente>(f)).toEqual([DEMORADO])
      l(f).limpiar()
      await asentar(f)
    }
  })

  it('límite: sin retiros esperando dice por qué está vacío', async () => {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER'])
    await responder(f, pedido(), VACIA)
    expect(texto(f)).toContain('No hay retiros esperando.')
    expect(texto(f)).toContain('va a aparecer acá')
  })

  it('error: 403 sin acceso y sin tabla; 500 accionable, sin el mensaje crudo y con reintento', async () => {
    const f = await montar(RetirosPendientes, ['AUDITORIA_LEER'])
    await responder(f, pedido(), { codigo: 'AP-GW-403', mensaje: 'x', trazaId: 't' }, 403)
    expect(texto(f)).toContain('No tenés acceso a esta bandeja.')
    expect(filasDe(f)).toBeNull()
    l(f).recargar()
    await responder(f, pedido(), { codigo: 'AP-GW-500', mensaje: 'crudo', trazaId: 'traza-133' }, 500)
    expect(texto(f)).toContain('Retiros pendientes: no se pudo cargar la información.')
    expect(texto(f)).not.toContain('crudo')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, pedido(), OK)
    expect(filasDe<RetiroPendiente>(f)).toEqual(OK.items)
  })

  it('límite: solo espera por seguridad lo que no se envió y cuya fecha no llegó', () => {
    const ahora = Date.parse('2026-12-25T12:00:00Z')
    const con = (cambios: object) => estaEnfriando(fila(3, { estado: 'AUTORIZADA', noAntesDe: '2026-12-25T12:00:01Z', ...cambios }), ahora)
    expect(con({})).toBe(true)
    expect(con({ noAntesDe: '2026-12-25T12:00:00Z' })).toBe(false)
    expect(con({ noAntesDe: null })).toBe(false)
    expect(con({ estado: 'EN_PROCESO' })).toBe(false)
  })

  it.each([[0, 'Menos de 1 h'], [1, '1 h'], [23, '23 h'], [24, '1 día'], [25, '1 día y 1 h'], [51, '2 días y 3 h']])('límite: %i horas se lee «%s»', (horas, leido) => {
    expect(esperaEnPalabras(horas)).toBe(leido)
  })
})
