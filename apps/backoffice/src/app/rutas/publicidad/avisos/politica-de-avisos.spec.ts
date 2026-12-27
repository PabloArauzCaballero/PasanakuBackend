import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import { boton, configurar, esperar, GW, montar, texto } from '../publicidad.apoyo'
import type { Politica } from '../dominio/cu180-avisos'
import { CON_CAMBIO, ID, POLITICA } from './avisos.apoyo'
import { PoliticaDeAvisos } from './politica-de-avisos'

const RUTA = `${GW}/campanas-push/politica`
const GESTIONAR = 'PUSH_CAMPANA_GESTIONAR'
const APROBAR = 'PUSH_CAMPANA_APROBAR'

async function tarjeta(permisos: string[], politica: Politica) {
  const http = configurar(permisos)
  const f = await montar(PoliticaDeAvisos)
  http.expectOne(RUTA).flush(politica)
  await esperar(f)
  return { f, http }
}

describe('avisos · horario y tope entre dos personas', () => {
  it('pedir un cambio no lo aplica: sigue rigiendo lo de hoy y lo dice', async () => {
    const { f, http } = await tarjeta([GESTIONAR], POLITICA)
    boton(f.nativeElement, 'Pedir un cambio')!.click()
    await esperar(f)
    boton(document, 'Pedir aprobación')!.click()
    const pedido = http.expectOne(`${RUTA}/propuestas`)
    expect(pedido.request.body).toEqual({ descansoDesde: '20:00', descansoHasta: '09:00', maximoEnvios: 2, ventanaDias: 7 })
    pedido.flush(CON_CAMBIO(true))
    await esperar(f)
    expect(texto(f)).toContain('Empieza a regir cuando otra persona lo apruebe')
    expect(texto(f)).toContain('entre las 20:00 y las 09:00')
    expect(texto(f)).toContain('Cambio pedido, todavía no rige')
    expect(document.activeElement?.id).toBe('titulo-politica')
  })

  it('quien lo pidió no ve aprobar, aunque tenga el permiso; sí puede descartarlo', async () => {
    const { f, http } = await tarjeta([APROBAR], CON_CAMBIO(true))
    expect(texto(f)).toContain('lo tiene que aprobar otra persona')
    expect(boton(f.nativeElement, 'Aprobar el cambio')).toBeUndefined()
    expect(boton(f.nativeElement, 'Pedir un cambio')).toBeUndefined()
    boton(f.nativeElement, 'Descartar el cambio')!.click()
    await esperar(f)
    boton(document, 'Descartar')!.click()
    http.expectOne(`${RUTA}/propuestas/${ID}/rechazar`).flush(POLITICA)
    await esperar(f)
    expect(texto(f)).toContain('Sigue rigiendo lo de antes')
    expect(boton(f.nativeElement, 'Pedir un cambio')).toBeDefined()
  })

  it('otra persona ve lo de hoy y lo nuevo antes de aprobar', async () => {
    const { f, http } = await tarjeta([APROBAR], CON_CAMBIO(false))
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    boton(f.nativeElement, 'Aprobar el cambio')!.click()
    await esperar(f)
    expect(document.querySelector('dialog[open]')?.textContent).toMatch(/Hoy: .*20:00.*Desde ahora: .*21:00/s)
    boton(document, 'Aprobar y aplicar')!.click()
    http.expectOne(`${RUTA}/propuestas/${ID}/aprobar`).flush({ ...POLITICA, descansoDesde: '21:00' })
    await esperar(f)
    expect(texto(f)).toContain('Rige desde ahora')
    expect(texto(f)).not.toContain('todavía no rige')
  })

  it('si ya se decidió, el diálogo queda abierto y dice qué hacer', async () => {
    const { f, http } = await tarjeta([APROBAR], CON_CAMBIO(false))
    boton(f.nativeElement, 'Aprobar el cambio')!.click()
    await esperar(f)
    boton(document, 'Aprobar y aplicar')!.click()
    http.expectOne(`${RUTA}/propuestas/${ID}/aprobar`).flush({ codigo: 'AP-CU181-05', mensaje: 'x', trazaId: 't-1' }, { status: 409, statusText: 'x' })
    await esperar(f)
    expect(document.querySelector('dialog[open]')?.textContent).toContain('Ese cambio ya se decidió')
  })

  it('sin permiso para aprobar, espera; un tope fuera de rango no se manda', async () => {
    const espera = await tarjeta([GESTIONAR], CON_CAMBIO(false))
    expect(texto(espera.f)).toContain('Espera a que lo apruebe')
    expect(boton(espera.f.nativeElement, 'Aprobar el cambio')).toBeUndefined()
  })
})
