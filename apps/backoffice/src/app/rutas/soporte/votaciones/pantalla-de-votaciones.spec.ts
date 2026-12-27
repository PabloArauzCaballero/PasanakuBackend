import type { ComponentFixture } from '@angular/core/testing'
import { describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { boton, configurar, esperar, GW, montar, texto } from '../../publicidad/publicidad.apoyo'
import { PantallaDeVotaciones } from './pantalla-de-votaciones'
import type { Votacion } from '../dominio/cu63-votaciones'

const URL = `${GW}/acuerdos/votaciones`
const ID = '00000000-0000-4000-8000-0000000000c1'
const MOTIVO = 'El grupo avisó que votaron con una cuenta ajena.'

/** Datos SINTÉTICOS con la forma de `grupos.yaml` 3.18.0; el backend es un doble declarado (regla 65). */
const votacion = (p: Partial<Record<keyof Votacion, unknown>> = {}): Votacion =>
  ({
    acuerdoId: ID, grupoId: '00000000-0000-4000-8000-0000000000d1', grupoCodigo: 'GRP-0007', grupoNombre: 'Las vecinas', tipo: 'DISOLUCION', estado: 'ABIERTO',
    descripcion: 'Terminar en marzo', propuestoPor: '00000000-0000-4000-8000-0000000000e1', votos: 2, abiertaEn: '2026-12-26T13:00:00Z', cierraEn: '2026-12-29T13:00:00Z', ...p,
  }) as Votacion

/** CU-63 · Soporte y Riesgos buscan una votación y la detienen, contra el cliente generado. */
describe('PantallaDeVotaciones · CU-63', () => {
  async function preparar() {
    const http = configurar(['VOTACION_FRENAR'])
    const f = await montar(PantallaDeVotaciones)
    const pedido = () => http.expectOne((r) => r.method === 'GET' && r.url === URL)
    return { http, f, pedido }
  }
  async function buscarGrupo(f: ComponentFixture<unknown>, valor: string) {
    const campo = (f.nativeElement as HTMLElement).querySelector('input[type=search]') as HTMLInputElement
    campo.value = valor
    campo.dispatchEvent(new Event('input'))
    ;(f.nativeElement as HTMLElement).querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    await esperar(f)
  }
  async function abrirDialogo(f: ComponentFixture<unknown>, motivo: string) {
    boton(f.nativeElement, /^Detener votación de/)!.click()
    await esperar(f)
    const caja = document.querySelector('ap-dialogo-de-freno textarea') as HTMLTextAreaElement
    caja.value = motivo
    caja.dispatchEvent(new Event('input'))
    await esperar(f)
  }
  const confirmar = () => boton(document.querySelector('ap-dialogo-de-freno')!, 'Detener votación')!

  it('correcto · busca, detiene con su motivo y vuelve a leer la lista', async () => {
    const { http, f, pedido } = await preparar()
    http.expectNone((r) => r.url === URL)
    expect(texto(f)).toContain('Buscá un grupo para ver sus votaciones.')
    await buscarGrupo(f, '  vecinas ')
    const p = pedido()
    expect(p.request.params.get('texto')).toBe('vecinas')
    expect(p.request.params.get('soloAbiertas')).toBe('true')
    p.flush([votacion()])
    await esperar(f)
    expect(texto(f)).toContain('Votaron 2 personas')
    expect(texto(f)).not.toContain('0000-4000-8000')
    expect(await axe(f.nativeElement)).toHaveNoViolations()
    await abrirDialogo(f, MOTIVO)
    expect(document.body.textContent).toContain('No se puede volver a abrir.')
    confirmar().click()
    confirmar().click()
    await esperar(f)
    const envio = http.expectOne({ method: 'POST', url: `${GW}/acuerdos/${ID}/freno` })
    expect(envio.request.body).toEqual({ motivo: MOTIVO })
    expect(envio.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    envio.flush({ motivo: MOTIVO, frenadoPor: 'x', frenadoEn: '2026-12-27T13:00:00Z' })
    await esperar(f)
    pedido().flush([])
    await esperar(f)
    expect(texto(f)).toContain('La votación quedó detenida.')
    expect(document.querySelector('ap-dialogo-de-freno dialog[open]')).toBeNull()
  })

  it('límite · una búsqueda corta no pide nada; un motivo corto no se manda', async () => {
    const { http, f, pedido } = await preparar()
    await buscarGrupo(f, 've')
    http.expectNone((r) => r.url === URL)
    expect(texto(f)).toContain('Escribí al menos 3 letras.')
    await buscarGrupo(f, 'vecinas')
    pedido().flush([votacion()])
    await esperar(f)
    await abrirDialogo(f, 'corto    ')
    confirmar().click()
    await esperar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(document.body.textContent).toContain('Contá el motivo con al menos 10 caracteres.')
  })

  it('límite · una detenida muestra cuándo y por qué, sin ofrecer detenerla; vacío dice qué hacer', async () => {
    const { f, pedido } = await preparar()
    await buscarGrupo(f, 'vecinas')
    pedido().flush([])
    await esperar(f)
    expect(texto(f)).toContain('No encontramos votaciones abiertas con esa búsqueda.')
    ;(f.nativeElement as HTMLElement).querySelector<HTMLInputElement>('input[type=checkbox]')!.click()
    await esperar(f)
    const p = pedido()
    expect(p.request.params.get('soloAbiertas')).toBe('false')
    p.flush([votacion({ estado: 'CANCELADO', freno: { motivo: MOTIVO, frenadoPor: 'x', frenadoEn: '2026-12-27T13:00:00Z' } })])
    await esperar(f)
    expect(texto(f)).toContain(MOTIVO)
    expect(boton(f.nativeElement, /^Detener votación de/)).toBeUndefined()
  })

  it('error · otra persona la detuvo antes: lo dice, no deja repetir y actualiza la lista', async () => {
    const { http, f, pedido } = await preparar()
    await buscarGrupo(f, 'vecinas')
    pedido().flush([votacion()])
    await esperar(f)
    await abrirDialogo(f, MOTIVO)
    confirmar().click()
    await esperar(f)
    http.expectOne({ method: 'POST', url: `${GW}/acuerdos/${ID}/freno` }).flush({ codigo: 'AP-CU63-11', mensaje: 'x' }, { status: 422, statusText: 'x' })
    await esperar(f)
    expect(document.body.textContent).toContain('Esta votación ya terminó o ya la detuvo otra persona.')
    expect(confirmar().disabled).toBe(true)
    pedido().flush([])
  })

  it('error · sin respuesta conserva el motivo y el reintento usa la misma clave; la lista caída ofrece reintentar', async () => {
    const { http, f, pedido } = await preparar()
    await buscarGrupo(f, 'vecinas')
    pedido().flush({ mensaje: 'x' }, { status: 503, statusText: 'x' })
    await esperar(f)
    boton(f.nativeElement, 'Volver a intentar')!.click()
    await esperar(f)
    pedido().flush([votacion()])
    await esperar(f)
    await abrirDialogo(f, MOTIVO)
    const claves: (string | null)[] = []
    while (claves.length < 2) {
      confirmar().click()
      await esperar(f)
      const envio = http.expectOne({ method: 'POST', url: `${GW}/acuerdos/${ID}/freno` })
      claves.push(envio.request.headers.get('Idempotency-Key'))
      envio.flush({ mensaje: 'x' }, { status: 503, statusText: 'x' })
      await esperar(f)
    }
    expect(claves[0]).toBe(claves[1])
    expect((document.querySelector('ap-dialogo-de-freno textarea') as HTMLTextAreaElement).value).toBe(MOTIVO)
  })
})
