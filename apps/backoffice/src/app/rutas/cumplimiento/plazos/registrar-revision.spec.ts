import { describe, expect, it, vi } from 'vitest'
import { asentar, boton, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { BandejaDePlazos } from './bandeja-de-plazos'
import { RegistrarRevision } from './registrar-revision'

const ID = '06000000-0000-4000-8000-000000000001'
const PERSONA = '06000000-0000-4000-8000-0000000000a1'
const URL = `${GW}/uif/revisiones-de-conocimiento/${ID}`
const REVISION = { calificacionId: ID, usuarioId: PERSONA, nivelDeRiesgo: 'ALTO', cadaCuantosMeses: 6, venceEl: '2026-12-10', anteriorEl: null, anteriorResultado: null }
const DATOS = { resultado: 'RATIFICADA', fundamento: '  Datos, ocupación y movimientos sin cambios ', respaldo: ' EXP-1 ' }
const SALIDA = { revisionId: 'r-1', resultado: 'RATIFICADA', registradaEl: '2026-12-26', proximaEl: '2027-06-26' }

/** CU-06 · registrar una revisión de conocimiento, contra un doble HTTP con la forma de cumplimiento 3.6.0. */
describe('RegistrarRevision · CU-06', () => {
  async function abrir(responder = true, permisos = ['CUMPLIMIENTO_REPORTAR', 'PARTICIPANTES_LEER']) {
    const m = montar(RegistrarRevision, permisos, 'OPERADOR', { calificacionId: ID })
    const emitido = vi.fn()
    m.fixture.componentInstance.registro.subscribe(emitido)
    if (responder) {
      m.http.expectOne(URL).flush(REVISION)
      await asentar(m.fixture)
    }
    return { ...m, c: m.fixture.componentInstance, emitido }
  }

  it('correcto: muestra riesgo y plazo, y registra con el cuerpo exacto, sin quién ni cuándo', async () => {
    const { fixture, http, c, emitido } = await abrir()
    for (const t of ['Alto', 'Es la primera', 'La próxima vence en 6 meses']) expect(textoDe(fixture)).toContain(t)
    expect(textoDe(fixture), 'el identificador no se muestra').not.toContain(PERSONA)
    c['d'].set(DATOS)
    void c.enviar()
    fixture.detectChanges()
    const pedido = http.expectOne({ method: 'POST', url: URL })
    expect(pedido.request.body).toEqual({ resultado: 'RATIFICADA', fundamento: 'Datos, ocupación y movimientos sin cambios', respaldo: 'EXP-1' })
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(botonConfirmar(fixture).disabled).toBe(true)
    void c.enviar()
    http.expectNone({ method: 'POST', url: URL })
    pedido.flush(SALIDA, { status: 201, statusText: 'Created' })
    await asentar(fixture)
    expect(emitido).toHaveBeenCalledWith({ salida: SALIDA, yaExistia: false, usuarioId: PERSONA })
    expect(c.calificacionId()).toBeNull()
  })

  it('límite: cada dato que falta se señala en su campo y no sale nada', async () => {
    const { fixture, http, c } = await abrir()
    c['d'].set({ resultado: null, fundamento: 'x'.repeat(29), respaldo: 'ab' })
    await c.enviar()
    fixture.detectChanges()
    for (const t of ['Elegí cómo terminó', 'entre 30 y 1.000', 'entre 3 y 255']) expect(textoDe(fixture)).toContain(t)
    http.expectNone({ method: 'POST', url: URL })
  })

  it('inválido: si el servidor la rechaza lo dice y conserva lo escrito', async () => {
    const { fixture, http, c, emitido } = await abrir()
    c['d'].set(DATOS)
    void c.enviar()
    rechazar(http.expectOne({ method: 'POST', url: URL }), 422, 'AP-CU06-04')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('ya no está pendiente')
    expect(c['d']()).toEqual(DATOS)
    expect(emitido).not.toHaveBeenCalled()
  })

  it('no carga: 500 se puede reintentar; la propia cuenta lo explica y no deja registrar', async () => {
    const { fixture, http } = await abrir(false)
    expect(botonConfirmar(fixture).disabled).toBe(true)
    rechazar(http.expectOne(URL), 500, 'AP-INT-01')
    await asentar(fixture)
    boton(fixture, 'Volver a intentar')?.click()
    await asentar(fixture)
    rechazar(http.expectOne(URL), 422, 'AP-CU06-03')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No podés revisar tu propia cuenta')
    expect(boton(fixture, 'Volver a intentar')).toBeUndefined()
    expect(botonConfirmar(fixture).disabled).toBe(true)
  })

  it('la ficha se ofrece solo a quien la puede abrir', async () => {
    const enlace = (f: { nativeElement: HTMLElement }) => f.nativeElement.querySelector(`a[href="/cumplimiento/participantes/${PERSONA}"]`)
    expect(enlace((await abrir()).fixture)).not.toBeNull()
  })

  it('sin permiso para ver participantes, no hay enlace', async () => {
    const { fixture } = await abrir(true, ['CUMPLIMIENTO_REPORTAR'])
    expect(textoDe(fixture)).not.toContain('Ver la ficha')
  })

  it('desde Plazos: se abre, se registra, avisa la próxima fecha y recarga la lista', async () => {
    const { fixture, http } = montar(BandejaDePlazos, ['CUMPLIMIENTO_REPORTAR', 'PARTICIPANTES_LEER'])
    const plazos = (items: object[]) => http.expectOne((r) => r.url === `${GW}/uif/plazos`).flush({ items, vencidos: items.length, porVencer: 0, sinPlazo: 0, proximoDespuesDe: null, proximoDespuesDeId: null })
    plazos([{ tipo: 'REVISION_CONOCIMIENTO', referenciaId: ID, referencia: null, venceEl: '2026-12-10', situacion: 'VENCIDO' }])
    await asentar(fixture)
    http.expectNone(URL)
    boton(fixture, 'Registrar la revisión')?.click()
    await asentar(fixture)
    http.expectOne(URL).flush(REVISION)
    await asentar(fixture)
    ;(fixture.componentInstance as unknown as { alRegistrar(r: object): void }).alRegistrar({ salida: { ...SALIDA, resultado: 'OBSERVADA' }, yaExistia: false, usuarioId: PERSONA })
    await asentar(fixture)
    plazos([])
    await asentar(fixture)
    for (const t of ['Revisión registrada.', 'Pedilo desde su ficha']) expect(textoDe(fixture)).toContain(t)
  })
})
