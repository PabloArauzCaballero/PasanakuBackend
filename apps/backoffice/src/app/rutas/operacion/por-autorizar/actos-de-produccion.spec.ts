import type { HttpTestingController } from '@angular/common/http/testing'
import type { ComponentFixture } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { axe } from 'vitest-axe'
import { asentar, configurar, GW, montar, texto } from '../comun/bandeja.apoyo'
import { PantallaPorAutorizar } from './pantalla-por-autorizar'

/** Datos SINTÉTICOS con la forma de los contratos (aportes 6.0.0, inversiones 2.0.0, grupos 4.0.0). Backend simulado. */
const ID = (n: number) => `00000000-0000-4000-8000-0000000000${String(n).padStart(2, '0')}`
const comun = { solicitadaPor: ID(3), solicitadaEn: '2026-12-21T15:00:00Z' }
const proveedor = (p: object = {}) => ({
  proveedorId: ID(1), codigo: 'PASARELA_X', nombre: 'Pasarela de prueba', tipo: 'PASARELA', urlBase: 'https://pasarela.test', comisionFija: '0.50', comisionPorcentual: '1.250', soportaWebhook: true, soportaConsultaEstado: false, prioridad: 5,
  solicitadoPor: ID(3), solicitadoEn: '2026-12-21T15:00:00Z', motivo: 'Hace falta otra pasarela.', ...p,
})
const corrida = (p: object = {}) => ({ corridaId: ID(4), operacion: 'DEVENGAR', fecha: '2026-12-20', alcance: 3, motivo: 'El reloj no corrió ese día.', ...comun, ...p })
const sustitucion = (p: object = {}) => ({ pedidoId: ID(5), grupoId: ID(6), grupoNombre: 'Pasanaku de prueba', salienteUsuarioId: ID(7), entranteUsuarioId: ID(8), motivo: 'No responde desde hace un mes.', ...comun, ...p })
const ACTOS = {
  proveedores: { permiso: 'PROVEEDOR_PAGO_REGISTRAR', lista: '/pagos/proveedores/pendientes', firma: `/pagos/proveedores/${ID(1)}/activacion`, rechazo: `/pagos/proveedores/${ID(1)}/rechazo`, fila: proveedor },
  inversiones: { permiso: 'INVERSIONES_PROCESAR', lista: '/inversiones/corridas/pendientes', firma: `/inversiones/corridas/${ID(4)}/aprobacion`, rechazo: `/inversiones/corridas/${ID(4)}/rechazo`, fila: corrida },
  administradores: { permiso: 'GRUPO_ADMINISTRADOR_SUSTITUIR', lista: '/grupos/administrador/sustituciones-pendientes', firma: `/grupos/${ID(6)}/administrador/sustitucion/${ID(5)}/aprobacion`, rechazo: `/grupos/${ID(6)}/administrador/sustitucion/${ID(5)}/rechazo`, fila: sustitucion },
} as const
type Acto = keyof typeof ACTOS
const TODOS = Object.keys(ACTOS) as Acto[]

describe('Esperan una segunda persona · CU-68, CU-99 y CU-123', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  async function abrir(filas: Partial<Record<Acto, object[]>>): Promise<ComponentFixture<PantallaPorAutorizar>> {
    const actos = Object.keys(filas) as Acto[]
    const f = await montar(PantallaPorAutorizar, actos.map((a) => ACTOS[a].permiso))
    for (const a of actos) http.expectOne((r) => r.method === 'GET' && r.url === GW + ACTOS[a].lista).flush({ items: filas[a] })
    await asentar(f)
    return f
  }
  const enTarjeta = (f: ComponentFixture<unknown>, nombre: string) =>
    [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('ap-tarjeta-de-pendiente button')].find((b) => b.textContent?.trim() === nombre)
  const enDialogo = (f: ComponentFixture<unknown>, nombre: string) =>
    [...(f.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('dialog button')].find((b) => b.textContent?.trim() === nombre && b.closest('dialog')?.open)!

  it('correcto · cada pedido dice qué cambia, por qué y quién lo pidió', async () => {
    const f = await abrir({ proveedores: [proveedor()], inversiones: [corrida()], administradores: [sustitucion()] })
    const t = texto(f)
    for (const x of [
      'Pasarela de prueba', 'Apagado: no recibe ningún cobro.', 'recibe cobros, con prioridad 5', '1,250 %', 'Hace falta otra pasarela.',
      'Calcular el interés de un día', '20/12/2026', 'en 3 inversiones', 'El reloj no corrió ese día.',
      'Pasanaku de prueba', 'Administra la persona que entra.', 'No responde desde hace un mes.',
    ]) expect(t).toContain(x)
    expect(await axe(f.nativeElement)).toHaveNoViolations()
  })

  it('límite · sin nada pendiente cada sección lo dice, y uno solo se escribe en singular', async () => {
    const f = await abrir({ proveedores: [], inversiones: [corrida({ operacion: 'REINTENTAR_INSTRUCCIONES', fecha: undefined, alcance: 1 })], administradores: [] })
    for (const x of ['No hay proveedores esperando.', 'No hay cambios de administrador esperando.', 'Hoy hay 1 movimiento sin registrar.']) expect(texto(f)).toContain(x)
  })

  it('límite · cada cargo ve solo las secciones que puede firmar, y no se pide nada de las otras', async () => {
    const f = await abrir({ inversiones: [] })
    expect(f.nativeElement.querySelectorAll('ap-seccion-de-pendientes')).toHaveLength(1)
    http.verify()
  })

  it.each(TODOS)('correcto · %s: autorizar pide confirmación y manda un solo pedido', async (acto) => {
    const f = await abrir({ [acto]: [ACTOS[acto].fila()] })
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    http.expectNone((r) => r.method === 'POST')
    const confirmar = enDialogo(f, 'Autorizar')
    confirmar.click()
    confirmar.click()
    await asentar(f)
    http.expectOne((r) => r.method === 'POST' && r.url === GW + ACTOS[acto].firma).flush({})
    await asentar(f)
    expect(texto(f)).toContain('Listo: quedó autorizado.')
    expect(f.nativeElement.querySelectorAll('ap-tarjeta-de-pendiente')).toHaveLength(0)
  })

  it.each(TODOS)('correcto · %s: rechazar manda el motivo y lo saca de la lista', async (acto) => {
    const f = await abrir({ [acto]: [ACTOS[acto].fila()] })
    enTarjeta(f, 'Rechazar')!.click()
    await asentar(f)
    const area = f.nativeElement.querySelector('dialog[open] textarea') as HTMLTextAreaElement
    area.value = 'No corresponde hacerlo ahora.'
    area.dispatchEvent(new Event('input'))
    enDialogo(f, 'Rechazar').click()
    await asentar(f)
    const p = http.expectOne((r) => r.method === 'POST' && r.url === GW + ACTOS[acto].rechazo)
    expect(p.request.body).toEqual({ motivo: 'No corresponde hacerlo ahora.' })
    p.flush({})
    await asentar(f)
    expect(texto(f)).toContain('Listo: quedó rechazado.')
  })

  it.each(TODOS)('correcto · %s: retirar lo propio manda el motivo al rechazo y lo saca de la lista', async (acto) => {
    const f = await abrir({ [acto]: [ACTOS[acto].fila({ impedimento: 'LA_PEDISTE' })] })
    enTarjeta(f, 'Retirar mi pedido')!.click()
    await asentar(f)
    const area = f.nativeElement.querySelector('dialog[open] textarea') as HTMLTextAreaElement
    area.value = 'Lo pedí por error, no corresponde.'
    area.dispatchEvent(new Event('input'))
    enDialogo(f, 'Retirar').click()
    await asentar(f)
    const p = http.expectOne((r) => r.method === 'POST' && r.url === GW + ACTOS[acto].rechazo)
    expect(p.request.body).toEqual({ motivo: 'Lo pedí por error, no corresponde.' })
    p.flush({})
    await asentar(f)
    expect(texto(f)).toContain('Listo: retiraste tu pedido.')
    expect(f.nativeElement.querySelectorAll('ap-tarjeta-de-pendiente')).toHaveLength(0)
  })

  it.each(TODOS)('límite · %s: lo que pidió uno mismo no se autoriza ni se rechaza, solo se retira', async (acto) => {
    const f = await abrir({ [acto]: [ACTOS[acto].fila({ impedimento: 'LA_PEDISTE' })] })
    expect(texto(f)).toContain('La pediste vos: la firma otra persona.')
    for (const x of ['Autorizar', 'Rechazar']) expect(enTarjeta(f, x)).toBeUndefined()
    expect(enTarjeta(f, 'Retirar mi pedido')).toBeDefined()
  })

  it('inválido · si ya lo resolvió otra persona, la tarjeta dice por qué y no muestra el mensaje interno', async () => {
    const f = await abrir({ administradores: [sustitucion()] })
    enTarjeta(f, 'Autorizar')!.click()
    await asentar(f)
    enDialogo(f, 'Autorizar').click()
    await asentar(f)
    http.expectOne((r) => r.method === 'POST').flush({ codigo: 'AP-CU68-19', mensaje: 'interno' }, { status: 422, statusText: 'x' })
    await asentar(f)
    expect(texto(f)).toContain('Ese pedido ya se resolvió')
    expect(texto(f)).not.toContain('interno')
  })

  it('error · si un servicio no contesta, los otros se ven igual', async () => {
    const f = await montar(PantallaPorAutorizar, TODOS.map((a) => ACTOS[a].permiso))
    http.expectOne((r) => r.url === GW + ACTOS.proveedores.lista).flush({}, { status: 503, statusText: 'x' })
    http.expectOne((r) => r.url === GW + ACTOS.inversiones.lista).flush({ items: [corrida()] })
    http.expectOne((r) => r.url === GW + ACTOS.administradores.lista).flush({ items: [] })
    await asentar(f)
    expect(texto(f)).toContain('No pudimos cargar los proveedores.')
    expect(texto(f)).toContain('El reloj no corrió ese día.')
  })
})
