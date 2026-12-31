import { describe, expect, it, vi } from 'vitest'
import { asentar, botonConfirmar, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { RegistrarRequerimiento } from './registrar-requerimiento'
import { AprobarRespuesta } from './aprobar-respuesta'
import { PrepararRespuesta } from './preparar-respuesta'

const HASH = 'a'.repeat(64)
const HUELLA = 'b'.repeat(64)
const REQ = { requerimientoId: '6b0c1d00-0000-4000-8000-000000000001', numeroOficio: 'OF-2026-114', estado: 'RECIBIDO' }

function registrar() {
  const m = montar(RegistrarRequerimiento, ['AUDITORIA_LEER'], 'OFICIAL_CUMPLIMIENTO')
  const c = m.fixture.componentInstance
  c.abierto.set(true)
  m.fixture.detectChanges()
  const emitido = vi.fn()
  c.registro.subscribe(emitido)
  const llenar = (extra: Record<string, unknown> = {}) =>
    c['d'].set({ autoridad: 'FISCALIA', numeroOficio: ' OF-2026-114 ', plazoLocal: '2026-10-20T17:30', usuarioAfectadoId: '', alcance: 'Movimientos de septiembre', documentoUrl: 'minio://oficios/of-114.pdf', hashDocumento: HASH, exigeBloqueoDeSaldo: true, ...extra })
  return { ...m, c, emitido, llenar }
}

describe('RegistrarRequerimiento · CU-45 registrarRequerimientoDeAutoridad', () => {
  it('correcto: cuerpo exacto, plazo en hora de La Paz (−04:00), sin persona si no se cargó, con Idempotency-Key y botón bloqueado', async () => {
    const { fixture, http, c, emitido, llenar } = registrar()
    llenar()
    void c.enviar()
    fixture.detectChanges()
    const pedido = http.expectOne(`${GW}/uif/requerimientos`)
    expect(pedido.request.body).toEqual({
      autoridad: 'FISCALIA',
      numeroOficio: 'OF-2026-114',
      plazoRespuesta: '2026-10-20T17:30:00-04:00',
      alcance: 'Movimientos de septiembre',
      documentoUrl: 'minio://oficios/of-114.pdf',
      hashDocumento: HASH,
      exigeBloqueoDeSaldo: true,
    })
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(botonConfirmar(fixture).disabled).toBe(true)
    pedido.flush({ requerimientoId: REQ.requerimientoId }, { status: 201, statusText: 'Created' })
    await asentar(fixture)
    expect(emitido).toHaveBeenCalledWith({ salida: { requerimientoId: REQ.requerimientoId }, yaExistia: false })
  })

  it('límite: hash de 63 caracteres o en mayúscula no sale; 200 es el mismo oficio ya registrado', async () => {
    const { fixture, http, c, emitido, llenar } = registrar()
    llenar({ hashDocumento: 'a'.repeat(63) })
    await c.enviar()
    llenar({ hashDocumento: 'A'.repeat(64) })
    await c.enviar()
    fixture.detectChanges()
    http.expectNone(`${GW}/uif/requerimientos`)
    expect(textoDe(fixture)).toContain('64 caracteres hexadecimales en minúscula')
    llenar()
    void c.enviar()
    http.expectOne(`${GW}/uif/requerimientos`).flush({ requerimientoId: REQ.requerimientoId }, { status: 200, statusText: 'OK' })
    await asentar(fixture)
    expect(emitido).toHaveBeenCalledWith({ salida: { requerimientoId: REQ.requerimientoId }, yaExistia: true })
  })

  it('inválido: 422 AP-CU45-03 se marca en el alcance y no hay éxito', async () => {
    const { fixture, http, c, emitido, llenar } = registrar()
    llenar()
    void c.enviar()
    rechazar(http.expectOne(`${GW}/uif/requerimientos`), 422, 'AP-CU45-03')
    await asentar(fixture)
    expect(emitido).not.toHaveBeenCalled()
    expect(c['errores']().alcance).toContain('pedí una aclaración')
    expect(c['d']().numeroOficio).toBe(' OF-2026-114 ')
  })

  it('inválido: 403 sin éxito', async () => {
    const { fixture, http, c, emitido, llenar } = registrar()
    llenar()
    void c.enviar()
    rechazar(http.expectOne(`${GW}/uif/requerimientos`), 403)
    await asentar(fixture)
    expect(emitido).not.toHaveBeenCalled()
    expect(textoDe(fixture)).toContain('No tenés acceso a esto.')
  })
})

describe('PrepararRespuesta · CU-45 prepararRespuestaDeRequerimiento', () => {
  function responder() {
    const m = montar(PrepararRespuesta, ['AUDITORIA_LEER'], 'OFICIAL_CUMPLIMIENTO', { requerimiento: REQ })
    const c = m.fixture.componentInstance
    c.abierto.set(true)
    m.fixture.detectChanges()
    const emitido = vi.fn()
    c.preparo.subscribe(emitido)
    return { ...m, c, emitido }
  }
  const URL = `${GW}/uif/requerimientos/${REQ.requerimientoId}/respuesta`

  it('correcto: cuerpo exacto (solo el enlace: plazo y oficio son los registrados), Idempotency-Key, botón bloqueado', async () => {
    const { fixture, http, c, emitido } = responder()
    c['respuestaUrl'].set(' minio://respuestas/of-114.pdf ')
    c['huella'].set(HUELLA)
    void c.enviar()
    fixture.detectChanges()
    const pedido = http.expectOne(URL)
    expect(pedido.request.body).toEqual({ respuestaUrl: 'minio://respuestas/of-114.pdf', hashRespuesta: HUELLA })
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(botonConfirmar(fixture).disabled).toBe(true)
    pedido.flush({ requerimientoId: REQ.requerimientoId }, { status: 201, statusText: 'Created' })
    await asentar(fixture)
    expect(emitido).toHaveBeenCalledTimes(1)
  })

  it('límite e inválido: vacío no sale; 422 AP-CU45-01 sin éxito', async () => {
    const { fixture, http, c, emitido } = responder()
    await c.enviar()
    http.expectNone(URL)
    c['respuestaUrl'].set('minio://r.pdf')
    await c.enviar()
    http.expectNone(URL)
    fixture.detectChanges()
    expect(textoDe(fixture)).toContain('Elegí el archivo que vas a entregar.')
    c['huella'].set(HUELLA)
    void c.enviar()
    rechazar(http.expectOne(URL), 422, 'AP-CU45-01')
    await asentar(fixture)
    expect(emitido).not.toHaveBeenCalled()
    expect(textoDe(fixture)).toContain('Ese oficio ya fue registrado o ya se respondió.')
  })
})

describe('AprobarRespuesta · CU-45 aprobarRespuestaDeRequerimiento', () => {
  const URL = `${GW}/uif/requerimientos/${REQ.requerimientoId}/respuesta`
  const PREPARADA = { requerimientoId: REQ.requerimientoId, autoridad: 'FISCALIA', numeroOficio: REQ.numeroOficio, plazoRespuesta: '2099-01-01T00:00:00Z', alcance: 'Movimientos de septiembre', documentoUrl: 'minio://oficios/of-114.pdf', respuestaUrl: 'https://respuestas.example/114', hashRespuesta: 'b'.repeat(64), preparadaPor: 'usr-9', preparadaEn: '2026-12-25T10:00:00Z', laPreparoQuienConsulta: false }

  async function abrir(preparada: object) {
    const m = montar(AprobarRespuesta, [], 'OFICIAL_CUMPLIMIENTO', { requerimiento: REQ })
    const c = m.fixture.componentInstance
    c.abierto.set(true)
    m.fixture.detectChanges()
    const emitido = vi.fn()
    c.aprobo.subscribe(emitido)
    m.http.expectOne(URL).flush(preparada)
    await asentar(m.fixture)
    return { ...m, c, emitido }
  }

  it('correcto: muestra qué se pidió y qué se entrega, y aprueba exactamente esa respuesta', async () => {
    const { fixture, http, c, emitido } = await abrir(PREPARADA)
    expect(textoDe(fixture)).toContain('Movimientos de septiembre')
    expect(fixture.nativeElement.querySelector('a')!.getAttribute('href')).toBe(PREPARADA.respuestaUrl)
    expect(botonConfirmar(fixture).disabled).toBe(true)
    c['huella'].set(HUELLA)
    fixture.detectChanges()
    void c.enviar()
    fixture.detectChanges()
    const pedido = http.expectOne(`${URL}/aprobacion`)
    expect(pedido.request.body).toEqual({ respuestaUrl: PREPARADA.respuestaUrl, hashRespuesta: HUELLA })
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    pedido.flush({ requerimientoId: REQ.requerimientoId }, { status: 201, statusText: 'Created' })
    await asentar(fixture)
    expect(emitido).toHaveBeenCalledTimes(1)
  })

  it('límite: quien la preparó la ve, pero no puede aprobarla', async () => {
    const { fixture, http, c } = await abrir({ ...PREPARADA, laPreparoQuienConsulta: true })
    expect(textoDe(fixture)).toContain('la tiene que aprobar otra persona')
    expect(botonConfirmar(fixture).disabled).toBe(true)
    await c.enviar()
    http.expectNone(`${URL}/aprobacion`)
  })

  it('inválido: con otro archivo, o sin huella preparada, no se puede aprobar', async () => {
    const otro = await abrir(PREPARADA)
    otro.c['huella'].set('c'.repeat(64))
    otro.fixture.detectChanges()
    expect(textoDe(otro.fixture)).toContain('Este no es el archivo que se preparó.')
    expect(botonConfirmar(otro.fixture).disabled).toBe(true)
    await otro.c.enviar()
    otro.http.expectNone(`${URL}/aprobacion`)
  })

  it('límite: una respuesta preparada sin huella se vuelve a preparar', async () => {
    const { fixture, http, c } = await abrir({ ...PREPARADA, hashRespuesta: undefined })
    expect(textoDe(fixture)).toContain('hay que prepararla de nuevo')
    await c.enviar()
    http.expectNone(`${URL}/aprobacion`)
  })

  it('inválido: si la cambiaron mientras tanto lo dice y no hay éxito', async () => {
    const { fixture, http, c, emitido } = await abrir(PREPARADA)
    c['huella'].set(HUELLA)
    void c.enviar()
    rechazar(http.expectOne(`${URL}/aprobacion`), 422, 'AP-CU45-08')
    await asentar(fixture)
    expect(emitido).not.toHaveBeenCalled()
    expect(textoDe(fixture)).toContain('La respuesta cambió después de que la abriste')
  })
})
