import { describe, expect, it } from 'vitest'
import type { RequerimientoEnLista } from 'clientes/angular/cumplimiento'
import type { Bandeja } from '../compartido/bandeja-por-cursor'
import { asentar, bandejaDe, filasDe, GW, montar, rechazar, textoDe } from '../compartido/pruebas.apoyo'
import { avisoDePlazo } from '../dominio/cu45-requerimientos'
import { BandejaDeRequerimientos } from './bandeja-de-requerimientos'

const URL = `${GW}/uif/requerimientos`
const REQ = {
  requerimientoId: '6b0c1d00-0000-4000-8000-000000000001',
  autoridad: 'FISCALIA',
  numeroOficio: 'OF-2026-114',
  fechaRecepcion: '2026-10-01T13:00:00Z',
  plazoRespuesta: '2026-10-15T13:00:00Z',
  estado: 'RECIBIDO',
  usuarioAfectadoId: '1a2b3c4d-0000-4000-8000-000000000099',
  conBloqueoDeSaldo: true,
}

describe('BandejaDeRequerimientos · CU-45 listarRequerimientosDeAutoridad', () => {
  it('correcto: filas del contrato; la persona alcanzada no se muestra; acciones solo con su permiso', async () => {
    const { fixture, http } = montar(BandejaDeRequerimientos, ['AUDITORIA_LEER', 'REQUERIMIENTO_AUTORIDAD_GESTIONAR'], 'OFICIAL_CUMPLIMIENTO')
    const pedido = http.expectOne((r) => r.url === URL)
    expect(pedido.request.params.get('limite')).toBe('25')
    pedido.flush({ items: [REQ], proximoAntesDe: REQ.fechaRecepcion, proximoAntesDeId: REQ.requerimientoId })
    await asentar(fixture)
    expect(filasDe<RequerimientoEnLista>(fixture)[0]?.numeroOficio).toBe('OF-2026-114')
    expect(textoDe(fixture)).not.toContain(REQ.usuarioAfectadoId)
    expect(textoDe(fixture)).toContain('Registrar un requerimiento')
    http.verify()
  })

  it('con AUDITORIA_LEER se lee, pero no se registra, ni se prepara, ni se aprueba', async () => {
    const { fixture, http } = montar(BandejaDeRequerimientos, ['AUDITORIA_LEER'], 'AUDITOR_INTERNO')
    http.expectOne((r) => r.url === URL).flush({ items: [REQ] })
    await asentar(fixture)
    expect(textoDe(fixture)).not.toContain('Registrar un requerimiento')
    expect(fixture.nativeElement.querySelector('ap-preparar-respuesta, ap-aprobar-respuesta')).toBeNull()
  })

  it('límite: vacío con su porqué; el filtro de estado viaja al servidor', async () => {
    const { fixture, http } = montar(BandejaDeRequerimientos, ['AUDITORIA_LEER'], 'AUDITOR_INTERNO')
    http.expectOne((r) => r.url === URL).flush({ items: [] })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No hay requerimientos en estos estados.')
    bandejaDe<Bandeja<RequerimientoEnLista>>(fixture).filtrar('estados', 'VENCIDO')
    const pedido = http.expectOne((r) => r.url === URL)
    expect(pedido.request.params.getAll('estados')).toEqual(['VENCIDO'])
    pedido.flush({ items: [] })
  })

  it('inválido: 403 → «sin acceso»', async () => {
    const { fixture, http } = montar(BandejaDeRequerimientos, ['AUDITORIA_LEER'], 'AUDITOR_INTERNO')
    rechazar(http.expectOne((r) => r.url === URL), 403)
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('No tenés acceso a esta bandeja.')
  })

  it('inválido: 422 AP-CU45-05 → filtro inválido', async () => {
    const { fixture, http } = montar(BandejaDeRequerimientos, ['AUDITORIA_LEER'], 'AUDITOR_INTERNO')
    rechazar(http.expectOne((r) => r.url === URL), 422, 'AP-CU45-05')
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('El filtro de la lista no es válido')
  })

  const boton = (f: { nativeElement: HTMLElement }, nombre: string) => f.nativeElement.querySelector<HTMLButtonElement>(`[aria-label="${nombre}"]`)

  it('acciones de fila: sin respuesta se prepara; preparada se aprueba o se cambia; respondida, nada', async () => {
    const { fixture, http } = montar(BandejaDeRequerimientos, ['REQUERIMIENTO_AUTORIDAD_GESTIONAR', 'REQUERIMIENTO_AUTORIDAD_APROBAR'], 'OFICIAL_CUMPLIMIENTO')
    http.expectOne((r) => r.url === URL).flush({
      items: [REQ, { ...REQ, requerimientoId: 'r-2', numeroOficio: 'OF-2', estado: 'EN_PROCESO', preparadaPor: 'usr-9' }, { ...REQ, requerimientoId: 'r-3', numeroOficio: 'OF-3', estado: 'RESPONDIDO', preparadaPor: 'usr-9' }],
    })
    await asentar(fixture)
    expect(textoDe(fixture)).toContain('Falta aprobar')
    expect(boton(fixture, 'Revisar y aprobar la respuesta al oficio OF-2026-114')).toBeNull()
    expect(boton(fixture, 'Revisar y aprobar la respuesta al oficio OF-2')).not.toBeNull()
    expect(boton(fixture, 'Cambiar respuesta al oficio OF-2')).not.toBeNull()
    expect(boton(fixture, 'Cambiar respuesta al oficio OF-3')).toBeNull()
    boton(fixture, 'Preparar respuesta al oficio OF-2026-114')!.click()
    fixture.detectChanges()
    expect(fixture.componentInstance['elegido']()?.numeroOficio).toBe('OF-2026-114')
    expect(textoDe(fixture)).not.toMatch(/Editar|Eliminar/)
  })

  it('el plazo avisa: vencido, menos de un día, dos días; lejos o respondido no dice nada', () => {
    const ahora = Date.parse('2026-12-25T12:00:00Z')
    const con = (plazoRespuesta: string, estado = 'RECIBIDO') => avisoDePlazo({ ...REQ, plazoRespuesta, estado } as RequerimientoEnLista, ahora)?.texto
    expect(con('2026-12-25T11:59:00Z')).toBe('Vencido')
    expect(con('2026-12-26T11:59:00Z')).toBe('Vence en menos de un día')
    expect(con('2026-12-27T12:00:00Z')).toBe('Vence en 2 días')
    expect(con('2026-12-30T12:00:00Z')).toBeUndefined()
    expect(con('2026-12-20T12:00:00Z', 'RESPONDIDO')).toBeUndefined()
  })
})
