import { describe, expect, it } from 'vitest'
import { asentar, bandejaDe, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import type { Bandeja } from '../compartido/bandeja-por-cursor'
import type { FilaDeDerecho } from '../dominio/cu07-derechos'
import { BandejaDeDerechos } from './bandeja-de-derechos'
import { textosDerechos as T } from './textos'

const URL = `${GW}/auditoria/derechos`
const fila = (n: number, cambios: object = {}) => ({ solicitudId: `s-${n}`, titularEnmascarado: '****beef', tipo: 'ACCESO', estado: 'RECIBIDA', recibidaEn: '2026-12-24T12:00:00Z', vence: '2999-01-15T23:59:59Z', esperaConfirmacion: false, borradoAprobado: false, ...cambios })
const abrir = () => montar(BandejaDeDerechos, ['DERECHOS_DATOS_ATENDER'])

/** CU-07 · la cola, contra un doble HTTP con la forma de auditoria 1.1.0. */
describe('BandejaDeDerechos · CU-07', () => {
  it('correcto: muestra qué pide, el plazo y lo que falta, sin nombrar a la persona', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === URL).flush({ items: [fila(1), fila(2, { tipo: 'CANCELACION', estado: 'EN_PROCESO', esperaConfirmacion: true }), fila(3, { vence: '2020-01-01T00:00:00Z' })] })
    await asentar(fixture)
    expect(filasDe<FilaDeDerecho>(fixture)).toHaveLength(3)
    for (const t of ['Ver sus datos', 'Borrar sus datos', T.esperaFirma, T.vencida, '****beef']) expect(textoDe(fixture)).toContain(t)
  })

  it('límite: pide los cerrados al servidor y sigue la página con su cursor', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === URL && !r.params.has('abiertas')).flush({ items: [fila(1)], proximoDespuesDe: '2027-01-15T23:59:59Z', proximoDespuesDeId: 's-1' })
    await asentar(fixture)
    const b = bandejaDe<Bandeja<FilaDeDerecho>>(fixture)
    b.irAPagina(2)
    await asentar(fixture)
    http.expectOne((r) => r.params.get('despuesDe') === '2027-01-15T23:59:59Z' && r.params.get('despuesDeId') === 's-1').flush({ items: [fila(2)] })
    await asentar(fixture)
    b.filtrar('abiertas', 'false')
    await asentar(fixture)
    http.expectOne((r) => r.params.get('abiertas') === 'false').flush({ items: [] })
    await asentar(fixture)
  })

  it('vacío, sin permiso y error: cada uno dice qué hacer', async () => {
    const { fixture, http } = abrir()
    http.expectOne((r) => r.url === URL).flush({ items: [] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain(T.lista.vacio)
    bandejaDe<Bandeja<FilaDeDerecho>>(fixture).recargar()
    await asentar(fixture)
    rechazar(http.expectOne((r) => r.url === URL), 500, 'AP-INT-01')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Volver a intentar')
    bandejaDe<Bandeja<FilaDeDerecho>>(fixture).recargar()
    await asentar(fixture)
    rechazar(http.expectOne((r) => r.url === URL), 403, 'AP-SEG-01')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No tenés acceso a esta bandeja')
  })
})
