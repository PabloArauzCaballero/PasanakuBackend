import { axe } from 'vitest-axe'
import { describe, expect, it } from 'vitest'
import type { CribadoDePersonaEnBandeja } from 'clientes/angular/cumplimiento'
import type { Bandeja } from '../compartido/bandeja-por-cursor'
import { asentar, bandejaDe, boton, botonConfirmar, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { BandejaDeCribados } from './bandeja-de-cribados'
import { PantallaDeCribado } from './pantalla-de-cribado'

const LISTA = `${GW}/cribados/personas`
const CONTROL = `${LISTA}/control`
const ID = '14300000-0000-4000-8000-000000000001'
const PERSONA = '14300000-0000-4000-8000-00000000beef'
const FILA = { cribadoId: ID, tipo: 'PERSONA_NATURAL', persona: '****beef', situacion: 'POR_RESOLVER', resultado: 'COINCIDENCIA_POTENCIAL', fuerza: 'FUERTE', documentoComparado: false, frenada: true, creadoEn: '2026-12-20T16:00:00Z' }
const CUENTA = { estado: 'SOLO_CUENTA', encendidoDesde: '2026-12-20T12:00:00Z', propuesto: false, personas: 120, fuertes: 2, aRevisar: 5, sinDocumento: 7, esperando: 1, esperandoDesde: '2026-12-24T12:00:00Z', recorridoCompleto: true }
const DETALLE = { cribado: FILA, usuarioId: PERSONA, nombre: 'Persona Sintética', versionesListas: 'V-1', puedeResolver: true, puedeLiberar: false, coincidencias: [{ nombreEnLista: 'persona sintetica listada', documento: 'MISMO_NUMERO', fecha: 'SIN_DATO', fuerza: 'FUERTE' }] }
const AMBOS = ['CRIBADO_VER', 'CRIBADO_RESOLVER']
const PORQUE = 'comparé la fecha y el lugar de nacimiento'

async function abrirBandeja(control: object = CUENTA, permisos = AMBOS, items: object[] = [FILA]) {
  const { fixture, http } = montar(BandejaDeCribados, permisos, 'COMPLIANCE_MANAGER')
  const pedido = http.expectOne((r) => r.url === LISTA)
  expect(pedido.request.params.get('situacion')).toBe('POR_RESOLVER')
  pedido.flush({ items })
  http.expectOne(CONTROL).flush(control)
  await asentar(fixture)
  return { fixture, http }
}
async function abrirDetalle(detalle: object = DETALLE, permisos = AMBOS) {
  const { fixture, http } = montar(PantallaDeCribado, permisos, 'COMPLIANCE_MANAGER', { cribadoId: ID })
  http.expectOne(`${LISTA}/${ID}`).flush(detalle)
  await asentar(fixture)
  return { fixture, http }
}

describe('BandejaDeCribados · CU-06', () => {
  it('correcto: persona enmascarada, qué falta comparar y los números del control', async () => {
    const { fixture } = await abrirBandeja()
    expect(filasDe<CribadoDePersonaEnBandeja>(fixture)).toHaveLength(1)
    for (const x of ['****beef', 'Fuerte', 'No se pudo comparar', 'Detenidas', 'Información reservada', 'solo cuenta a quien ya operaba', '120', 'La que más espera']) expect(textoDe(fixture)).toContain(x)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
  })

  it('la situación viaja al servidor y siempre va una', async () => {
    const { fixture, http } = await abrirBandeja()
    const bandeja = bandejaDe<Bandeja<CribadoDePersonaEnBandeja>>(fixture)
    for (const [elegida, viaja] of [['POR_LIBERAR', 'POR_LIBERAR'], ['', 'POR_RESOLVER']] as const) {
      bandeja.filtrar('situacion', elegida)
      const pedido = http.expectOne((r) => r.url === LISTA)
      expect(pedido.request.params.get('situacion')).toBe(viaja)
      pedido.flush({ items: [] })
      await asentar(fixture)
    }
    expect(textoDe(fixture)).toContain('No hay coincidencias en esta situación.')
  })

  it('proponer exige el porqué, y lo escrito queda si el servidor lo rechaza', async () => {
    const { fixture, http } = await abrirBandeja()
    boton(fixture, 'Proponer que se aplique')?.click()
    await asentar(fixture)
    botonConfirmar(fixture).click()
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Contá por qué, con al menos 10 letras.')
    const area = fixture.nativeElement.querySelector('textarea') as HTMLTextAreaElement
    area.value = PORQUE
    area.dispatchEvent(new Event('input'))
    botonConfirmar(fixture).click()
    const pedido = http.expectOne(`${CONTROL}/propuesta`)
    expect(pedido.request.body).toEqual({ fundamento: PORQUE })
    expect(pedido.request.headers.has('Idempotency-Key')).toBe(true)
    rechazar(pedido, 409, 'AP-CU143-21')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No hay nada que decidir ahora')
    expect(area.value).toBe(PORQUE)
    botonConfirmar(fixture).click()
    http.expectOne(`${CONTROL}/propuesta`).flush(null, { status: 204, statusText: 'x' })
    await asentar(fixture)
    http.expectOne(CONTROL).flush({ ...CUENTA, propuesto: true })
    await asentar(fixture)
    for (const x of ['Propuesta guardada', 'esperando que la apruebe otra persona', 'Aprobar la propuesta']) expect(textoDe(fixture)).toContain(x)
  })

  it('límite: sin terminar de contar no se propone; con solo ver, no se ofrece decidir', async () => {
    const contando = await abrirBandeja({ ...CUENTA, recorridoCompleto: false })
    expect(textoDe(contando.fixture)).toContain('Todavía no terminó de comparar')
    expect(boton(contando.fixture, 'Proponer que se aplique')).toBeUndefined()
  })

  it('con solo el permiso de ver, no se ofrece decidir', async () => {
    const { fixture } = await abrirBandeja({ ...CUENTA, propuesto: true }, ['CRIBADO_VER'])
    expect(boton(fixture, 'Aprobar la propuesta')).toBeUndefined()
  })

  it('apagado se dice como problema, y un fallo del control no tapa la lista', async () => {
    const { fixture, http } = await abrirBandeja({ ...CUENTA, estado: 'APAGADO' })
    expect(textoDe(fixture)).toContain('El control está apagado')
    boton(fixture, 'Actualizar el control')?.click()
    rechazar(http.expectOne(CONTROL), 500)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No se pudo cargar el control de personas.')
    expect(textoDe(fixture)).toContain('****beef')
  })
})

describe('PantallaDeCribado · CU-06', () => {
  it('correcto: dice en qué coincide y decide con su porqué', async () => {
    const { fixture, http } = await abrirDetalle()
    for (const x of ['Persona Sintética', 'persona sintetica listada', 'Mismo número, otra extensión', 'Fecha de nacimiento sin dato', 'no la des por limpia']) expect(textoDe(fixture)).toContain(x)
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    boton(fixture, 'Decidir')?.click()
    await asentar(fixture)
    botonConfirmar(fixture).click()
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Elegí una respuesta.')
    expect(await axe(fixture.nativeElement)).toHaveNoViolations()
    ;(fixture.nativeElement.querySelector('input[value="DESCARTADA"]') as HTMLInputElement).click()
    const area = fixture.nativeElement.querySelector('textarea') as HTMLTextAreaElement
    area.value = PORQUE
    area.dispatchEvent(new Event('input'))
    botonConfirmar(fixture).click()
    const pedido = http.expectOne(`${GW}/cribados/${ID}/resolucion`)
    expect(pedido.request.body).toEqual({ decision: 'DESCARTADA', fundamento: PORQUE })
    pedido.flush({})
    await asentar(fixture)
    http.expectOne(`${LISTA}/${ID}`).flush({ ...DETALLE, puedeResolver: false, cribado: { ...FILA, situacion: 'POR_LIBERAR', resultado: 'DESCARTADA' }, fundamento: PORQUE })
    await asentar(fixture)
    for (const x of ['Decisión guardada.', PORQUE, 'Vos decidiste que es otra persona']) expect(textoDe(fixture)).toContain(x)
  })

  it('la segunda persona devuelve las salidas', async () => {
    const { fixture, http } = await abrirDetalle({ ...DETALLE, puedeResolver: false, puedeLiberar: true, cribado: { ...FILA, situacion: 'POR_LIBERAR', resultado: 'DESCARTADA' } })
    boton(fixture, 'Devolver las salidas')?.click()
    await asentar(fixture)
    const area = fixture.nativeElement.querySelector('textarea') as HTMLTextAreaElement
    area.value = PORQUE
    area.dispatchEvent(new Event('input'))
    botonConfirmar(fixture).click()
    http.expectOne(`${GW}/cribados/${ID}/liberacion-de-salidas`).flush({})
    await asentar(fixture)
    http.expectOne(`${LISTA}/${ID}`).flush({ ...DETALLE, puedeResolver: false, cribado: { ...FILA, situacion: 'CERRADO', resultado: 'DESCARTADA', frenada: false } })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('ya no detiene las salidas')
  })

  it('una fuente caída no se lee como «sin coincidencias»', async () => {
    const sinFuentes = { ...DETALLE, nombre: undefined, coincidencias: undefined }
    const { fixture, http } = await abrirDetalle(sinFuentes)
    expect(textoDe(fixture)).toContain('La comparación con las listas no está disponible')
    expect(textoDe(fixture)).toContain('No se pudo leer ahora')
    expect(textoDe(fixture)).not.toContain('ya no coincide')
    expect(boton(fixture, 'Decidir')).toBeUndefined()
    boton(fixture, 'Volver a comparar')?.click()
    http.expectOne(`${LISTA}/${ID}`).flush(DETALLE)
    await asentar(fixture)
    expect(boton(fixture, 'Decidir')).toBeDefined()
  })

  it('inválido: lo que no existe orienta; un fallo se reintenta; con solo ver no se decide', async () => {
    const { fixture, http } = montar(PantallaDeCribado, ['CRIBADO_VER'], 'X', { cribadoId: ID })
    rechazar(http.expectOne(`${LISTA}/${ID}`), 500)
    await asentar(fixture)
    boton(fixture, 'Volver a intentar')?.click()
    http.expectOne(`${LISTA}/${ID}`).flush({ ...DETALLE, puedeResolver: false })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Podés ver esta coincidencia, pero no decidirla.')
    expect(boton(fixture, 'Decidir')).toBeUndefined()
  })

  it('404: no dice si es propia o si no existe', async () => {
    const { fixture, http } = montar(PantallaDeCribado, AMBOS, 'X', { cribadoId: ID })
    rechazar(http.expectOne(`${LISTA}/${ID}`), 404)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No encontramos esa coincidencia.')
  })
})
