import type { HttpTestingController } from '@angular/common/http/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, boton, configurar, GW, montar, responder, texto } from '../comun/bandeja.apoyo'
import type { TareaDeReclamo } from '../dominio/cu52-tareas'
import { TareasDeReclamo } from './tareas-de-reclamo'

/** **UI contra HTTP simulado** de las tareas de reclamos (CU-52, R-CON-09), con datos sintéticos. */
const URL = `${GW}/reclamos/tareas`
const BASE = {
  tareaId: '11111111-1111-4111-8111-111111111111', reclamoId: '22222222-2222-4222-8222-222222222222', codigo: 'RC-SINT-1', origen: 'COMISION',
  devolucionId: '33333333-3333-4333-8333-333333333333', motivo: 'RECLAMO_PROCEDENTE', retirada: false, rechazadaEn: '2026-01-10T12:00:00Z',
  venceEn: '2099-01-12T12:00:00Z', estado: 'PENDIENTE', urgente: true, laRechazaste: false, laTenes: false,
} as TareaDeReclamo
const CUOTA = { ...BASE, tareaId: '44444444-4444-4444-8444-444444444444', codigo: 'RC-SINT-2', origen: 'REEMBOLSO', motivo: 'DUPLICADO', urgente: false, venceEn: '2026-01-11T12:00:00Z' } as TareaDeReclamo

describe('TareasDeReclamo · [UI contra HTTP simulado] CU-52', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function abrir(items: TareaDeReclamo[], hayMas = false) {
    const f = await montar(TareasDeReclamo, ['RECLAMO_ATENDER'])
    await responder(f, http.expectOne((r) => r.url === URL), { items, hayMas })
    return f
  }

  it('correcto · urgente dicho con palabras, fecha límite, qué se rechazó y por qué, en el orden del servidor', async () => {
    const f = await abrir([BASE, CUOTA])
    const t = texto(f)
    for (const x of ['Urgente: a la persona ya se le contestó', 'El reclamo todavía no se contestó', 'Devolución de comisión rechazada', 'Reembolso de cuota rechazado', 'Reclamo a favor de la persona', 'Pago duplicado', 'Atender antes de', 'En plazo', 'Vencida']) expect(t).toContain(x)
    expect(t.indexOf('RC-SINT-1')).toBeLessThan(t.indexOf('RC-SINT-2'))
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · vacío explicado; quien la rechazó no tiene «Tomar»', async () => {
    const f = await abrir([])
    expect(texto(f)).toContain('No hay devoluciones rechazadas por atender.')
    const g = await abrir([{ ...BASE, laRechazaste: true }])
    expect(texto(g)).toContain('La rechazaste vos: la atiende otra persona.')
    expect(boton(g, 'Tomar')).toBeUndefined()
  })

  it('límite · «Ver más» sigue desde la última fila', async () => {
    const f = await abrir([BASE], true)
    boton(f, 'Ver más tareas')!.click()
    const req = http.expectOne((r) => r.url === URL)
    expect([req.request.params.get('despuesDeUrgente'), req.request.params.get('despuesDeVence'), req.request.params.get('despuesDeId')]).toEqual(['true', BASE.venceEn, BASE.tareaId])
    await responder(f, req, { items: [CUOTA], hayMas: false })
    expect(texto(f)).toContain('RC-SINT-1')
    expect(texto(f)).toContain('RC-SINT-2')
    expect(boton(f, 'Ver más tareas')).toBeUndefined()
  })

  it('correcto · tomar y cerrar: la nota corta no sale; con decisión y nota se cierra y deja la lista', async () => {
    const f = await abrir([BASE])
    boton(f, 'Tomar')!.click()
    await responder(f, http.expectOne(`${URL}/${BASE.tareaId}/toma`), { ...BASE, estado: 'TOMADA', laTenes: true })
    boton(f, 'Cerrar con una decisión')!.click()
    await asentar(f)
    const hija = f.debugElement.query((d) => d.name === 'ap-resolucion-de-tarea').componentInstance
    hija['decision'].set('NO_CORRESPONDE')
    hija['nota'].set('corta')
    await hija['enviar']()
    await asentar(f)
    http.expectNone(`${URL}/${BASE.tareaId}/resolucion`)
    expect(texto(f)).toContain('La nota necesita al menos 20 letras.')
    hija['nota'].set('  Se revisó con la persona y no corresponde devolver.  ')
    void hija['enviar']()
    void hija['enviar']()
    const post = http.expectOne(`${URL}/${BASE.tareaId}/resolucion`)
    expect(post.request.body).toEqual({ decision: 'NO_CORRESPONDE', nota: 'Se revisó con la persona y no corresponde devolver.' })
    await responder(f, post, { ...BASE, estado: 'RESUELTA' })
    expect(texto(f)).toContain('Quedó cerrada la tarea del reclamo RC-SINT-1.')
    expect(texto(f)).not.toContain('Cerrar con una decisión')
  })

  it('error · no carga: se dice y se reintenta; si otra persona la tomó, el rechazo queda en su tarjeta', async () => {
    const f = await montar(TareasDeReclamo, ['RECLAMO_ATENDER'])
    await responder(f, http.expectOne((r) => r.url === URL), {}, 503)
    expect(texto(f)).toContain('No pudimos cargar las tareas de reclamos.')
    expect(texto(f)).not.toContain('No hay devoluciones rechazadas')
    boton(f, 'Volver a intentar')!.click()
    await responder(f, http.expectOne((r) => r.url === URL), { items: [BASE], hayMas: false })
    boton(f, 'Tomar')!.click()
    await responder(f, http.expectOne(`${URL}/${BASE.tareaId}/toma`), { codigo: 'AP-CU52-13', mensaje: 'crudo', trazaId: 't' }, 422)
    expect(texto(f)).toContain('la tiene otra persona')
    expect(texto(f)).not.toContain('crudo')
  })
})
