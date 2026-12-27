import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { asentar, configurar, GW, texto } from '../comun/bandeja.apoyo'
import { abrir, comision, enDialogo, enTarjeta, ID, reembolso, reverso } from './por-autorizar.apoyo'

describe('Rechazar o retirar lo que espera la segunda firma · CU-14, CU-19 y CU-33', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  it('límite · si no queda nada por devolver no se autoriza, pero sí se puede rechazar', async () => {
    const f = await abrir({ comisiones: [comision({ impedimento: 'NO_QUEDA' })] })
    expect(texto(f)).toContain('Este importe es más de lo que queda por devolver.')
    expect(enTarjeta(f, 'Autorizar')).toBeUndefined()
    expect(enTarjeta(f, 'Rechazar')).toBeDefined()
  })

  const escribir = (f: ComponentFixture<unknown>, motivo: string) => {
    const area = (f.nativeElement as HTMLElement).querySelector<HTMLTextAreaElement>('dialog[open] textarea')!
    area.value = motivo
    area.dispatchEvent(new Event('input'))
  }
  const MOTIVO = 'El cobro estaba bien hecho, no corresponde.'

  it.each([
    ['reversos', { reversos: [reverso()] }, `/billetera/reversos/${ID(1)}/rechazo`, 'se puede volver a pedir'],
    ['comisiones', { comisiones: [comision()] }, `/comisiones/devoluciones/${ID(4)}/rechazo`, 'a quien lo atiende le queda una tarea'],
    ['reembolsos', { reembolsos: [reembolso()] }, `/pagos/reembolsos/${ID(6)}/rechazo`, 'la cuota sigue como está'],
  ] as const)('rechazar %s · exige un motivo de 20 letras, dice qué pasa y manda un solo pedido', async (_, cuerpos, ruta, explica) => {
    const f = await abrir(cuerpos as never)
    enTarjeta(f, 'Rechazar')!.click()
    await asentar(f)
    expect(f.nativeElement.querySelector('dialog[open]').textContent).toContain(explica)
    escribir(f, 'no va')
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    http.expectNone((r) => r.method === 'POST')
    expect(texto(f)).toContain('Contá por qué, con al menos 20 letras.')
    escribir(f, MOTIVO)
    enDialogo(f, 'Rechazar').click()
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    const p = http.expectOne((r) => r.method === 'POST' && r.url === `${GW}${ruta}`)
    expect(p.request.body).toEqual({ motivo: MOTIVO })
    p.flush(null, { status: 204, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Listo: quedó rechazado.')
    expect(f.nativeElement.querySelectorAll('ap-tarjeta-de-pendiente')).toHaveLength(0)
  })

  it('correcto · lo propio se retira con sus palabras, y si otra persona ganó, lo dice', async () => {
    const f = await abrir({ reembolsos: [reembolso({ impedimento: 'LA_PEDISTE' })] })
    expect(enTarjeta(f, 'Rechazar')).toBeUndefined()
    enTarjeta(f, 'Retirar mi pedido')!.click()
    await asentar(f)
    expect(f.nativeElement.querySelector('dialog[open]').textContent).toContain('Por qué lo retirás')
    escribir(f, MOTIVO)
    enDialogo(f, 'Retirar').click()
    await asentar(f)
    http.expectOne((r) => r.url === `${GW}/pagos/reembolsos/${ID(6)}/rechazo`).flush({ codigo: 'AP-CU19-03', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Ese reembolso ya se resolvió. Actualizá la lista.')
  })

  it('error · si el rechazo no sale, el diálogo sigue abierto con lo escrito y el motivo, y se reintenta', async () => {
    const f = await abrir({ reembolsos: [reembolso()] })
    enTarjeta(f, 'Rechazar')!.click()
    await asentar(f)
    escribir(f, MOTIVO)
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    const ruta = `${GW}/pagos/reembolsos/${ID(6)}/rechazo`
    http.expectOne((r) => r.url === ruta).flush({}, { status: 503, statusText: 'x' })
    await asentar(f)
    const dialogo = f.nativeElement.querySelector('dialog[open]') as HTMLElement
    expect(dialogo.querySelector('textarea')!.value).toBe(MOTIVO)
    expect(dialogo.querySelector('ap-alerta')).not.toBeNull()
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    const otra = http.expectOne((r) => r.url === ruta)
    expect(otra.request.body).toEqual({ motivo: MOTIVO })
    otra.flush(null, { status: 204, statusText: 'x' })
    await asentar(f)
    expect(f.nativeElement.querySelector('dialog[open]')).toBeNull()
  })
})
