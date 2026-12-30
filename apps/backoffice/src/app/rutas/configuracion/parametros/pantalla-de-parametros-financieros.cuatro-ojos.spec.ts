import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import type { ParametroFinanciero, VersionDeParametro } from '../dominio/cu132-parametros'
import type { RevisionDePropuestas } from './revision-de-propuestas'
import { PantallaDeParametrosFinancieros } from './pantalla-de-parametros-financieros'

/**
 * L10 · El cuatro ojos visible, contra un doble HTTP con la forma del OpenAPI de tarifas 5.1.0 (regla 65: correcto,
 * límite e inválido). La persistencia del rechazo la prueba CU132RechazoTest contra PostgreSQL. Datos sintéticos.
 */
const GW = 'http://gw/api/v1'
const CATALOGO = `${GW}/tarifas/parametros`
const [YO, OTRA] = ['c1320000-0000-4000-8000-00000000a001', 'c1320000-0000-4000-8000-00000000b002']
const MOTIVO = 'La referencia del acta no coincide con el valor.'
const propuesta = (id: string, propuestoPor: string) => ({ id, codigo: 'DIAS_DE_GRACIA', valor: id === 'v-mia' ? '6' : '9', moneda: null, nivel: null, vigenteDesde: '2030-01-01T00:00:00Z', estado: 'PROPUESTA', propuestoPor, aprobadoPor: null }) as unknown as VersionDeParametro
const DE_OTRA = propuesta('v-otra', OTRA)
const MIA = propuesta('v-mia', YO)
const PARAMETRO = { codigo: 'DIAS_DE_GRACIA', descripcion: 'Días de gracia', unidad: 'DIAS', porNivel: false, vigentes: [], propuestas: [MIA, DE_OTRA] } as unknown as ParametroFinanciero

describe('PantallaDeParametrosFinancieros · L10 cuatro ojos visible [UI con API simulada]', () => {
  let http: HttpTestingController

  function preparar(permisos: string[]): void {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    TestBed.inject(Sesion).abrir('token', permisos, 'ADMIN_PLATAFORMA', YO)
    http = TestBed.inject(HttpTestingController)
  }

  beforeEach(() => preparar(['TARIFARIO_ADMINISTRAR', 'TARIFARIO_PARAMETRO_DECIDIR']))

  async function montar(lista: ParametroFinanciero[] = [PARAMETRO]): Promise<ComponentFixture<PantallaDeParametrosFinancieros>> {
    const fixture = TestBed.createComponent(PantallaDeParametrosFinancieros)
    fixture.detectChanges()
    http.expectOne(`${GW}/grupos/backoffice`).flush([])
    http.expectOne(CATALOGO).flush(lista)
    http.match(`${GW}/usuarios-internos/nombres`).forEach((r) => r.flush([]))
    await estable(fixture)
    return fixture
  }

  async function estable(fixture: ComponentFixture<unknown>): Promise<void> {
    await fixture.whenStable()
    fixture.detectChanges()
  }

  const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? ''
  const botones = (f: ComponentFixture<unknown>, nombre: string) => [...(f.nativeElement as HTMLElement).querySelectorAll('button')].filter((b) => b.textContent?.trim() === nombre)
  const revision = (f: ComponentFixture<PantallaDeParametrosFinancieros>) => (f.componentInstance as unknown as { revision: RevisionDePropuestas }).revision

  it('correcto: «Proponer cambio» es visible y la bandeja separa lo que reviso de lo mío', async () => {
    const f = await montar()
    expect(botones(f, 'Proponer cambio')).toHaveLength(1)
    expect(texto(f)).toContain('Pendientes de mi aprobación (1)')
    expect(texto(f)).toContain('Mis propuestas en espera (1)')
    expect(texto(f)).toContain('1 propuesta espera tu revisión · 1 propuesta tuya espera a otra persona')
    expect(texto(f)).toContain('Pendiente')
  })

  it('inválido: sobre lo mío no hay Aprobar ni Rechazar, y si igual lo intento se explica sin llamar al servidor', async () => {
    const f = await montar()
    // Aprobar y Rechazar aparecen una vez en la bandeja y una en la ficha: solo para la propuesta de la otra persona.
    expect(botones(f, 'Aprobar')).toHaveLength(2)
    expect(texto(f)).toContain('La propusiste vos')
    revision(f).pedirAprobacion(MIA)
    revision(f).pedirRechazo(MIA)
    await estable(f)
    http.expectNone((r) => r.method === 'POST')
    expect(texto(f)).toContain('No podés aprobar ni rechazar una propuesta tuya')
  })

  it('inválido: si el servidor responde AP-CU132-03 se muestra el mismo mensaje claro, no el genérico', async () => {
    const f = await montar()
    revision(f).aprobar(DE_OTRA)
    http.expectOne(`${CATALOGO}/versiones/v-otra/aprobacion`).flush({ codigo: 'AP-CU132-03' }, { status: 422, statusText: 'Unprocessable Entity' })
    await estable(f)
    expect(texto(f)).toContain('No podés aprobar ni rechazar una propuesta tuya')
  })

  it('límite: un motivo de 9 caracteres se marca en su campo y no se envía', async () => {
    const f = await montar()
    revision(f).pedirRechazo(DE_OTRA)
    revision(f).rechazar(DE_OTRA, '123456789')
    await estable(f)
    http.expectNone((r) => r.url.endsWith('/rechazo'))
    expect(revision(f).errorDeMotivo()).toContain('al menos 10')
    expect(revision(f).dialogoDeRechazo()).toBe(true)
  })

  it('correcto: rechaza con motivo e Idempotency-Key, avisa y recarga el catálogo', async () => {
    const f = await montar()
    revision(f).pedirRechazo(DE_OTRA)
    revision(f).rechazar(DE_OTRA, `  ${MOTIVO}  `)
    const pedido = http.expectOne(`${CATALOGO}/versiones/v-otra/rechazo`)
    expect(pedido.request.method).toBe('POST')
    expect(pedido.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(pedido.request.body).toEqual({ motivo: MOTIVO })
    pedido.flush({ ...DE_OTRA, estado: 'RECHAZADA', rechazadoPor: YO, motivoRechazo: MOTIVO })
    await estable(f)
    expect(texto(f)).toContain('La propuesta quedó rechazada con su motivo')
    http.expectOne(CATALOGO).flush([{ ...PARAMETRO, propuestas: [MIA] }])
    await estable(f)
    expect(texto(f)).toContain('Pendientes de mi aprobación (0)')
    expect(texto(f)).toContain('No tenés propuestas para revisar')
  })

  it('inválido: sin conexión el diálogo sigue abierto con un error accionable', async () => {
    const f = await montar()
    revision(f).pedirRechazo(DE_OTRA)
    revision(f).rechazar(DE_OTRA, MOTIVO)
    http.expectOne(`${CATALOGO}/versiones/v-otra/rechazo`).error(new ProgressEvent('error'), { status: 0 })
    await estable(f)
    expect(revision(f).dialogoDeRechazo()).toBe(true)
    expect(revision(f).errorDeRechazo()).toContain('Tu motivo sigue escrito')
  })

  it('correcto: el historial muestra quién rechazó, el motivo, y distingue aplicada de aprobada', async () => {
    const f = await montar()
    ;(f.componentInstance as unknown as { alternarHistorial(c: string): void }).alternarHistorial('DIAS_DE_GRACIA')
    http.expectOne(`${CATALOGO}/DIAS_DE_GRACIA/versiones`).flush([
      { ...DE_OTRA, id: 'r', estado: 'RECHAZADA', rechazadoPor: YO, motivoRechazo: MOTIVO },
      { ...MIA, id: 'f', estado: 'APROBADA', aprobadoPor: OTRA, vigenteDesde: '2099-01-01T00:00:00Z' },
      { ...MIA, id: 'a', estado: 'APROBADA', aprobadoPor: OTRA, vigenteDesde: '2020-01-01T00:00:00Z' },
    ])
    http.match(`${GW}/usuarios-internos/nombres`).forEach((r) => r.flush([]))
    await estable(f)
    expect(texto(f)).toContain(`Motivo: «${MOTIVO}»`)
    expect(texto(f)).toContain('Aprobada · todavía no rige')
    expect(texto(f)).toContain('Aplicada · rige')
    expect(texto(f)).toContain('Rechazada')
  })

  it('sin permiso: modo consulta explicado, sin bandeja ni «Proponer cambio»', async () => {
    TestBed.resetTestingModule()
    preparar([])
    const f = await montar()
    expect(texto(f)).toContain('Estás en modo consulta')
    expect(texto(f)).not.toContain('Pendientes de mi aprobación')
    expect(botones(f, 'Proponer cambio')).toHaveLength(0)
  })

  it('límite: quien solo propone ve «Proponer cambio» y no decide ni lo ajeno', async () => {
    TestBed.resetTestingModule()
    preparar(['TARIFARIO_ADMINISTRAR'])
    const fixture = await montar()
    const textos = Array.from((fixture.nativeElement as HTMLElement).querySelectorAll('button')).map((b) => b.textContent?.trim())
    expect(textos).toContain('Proponer cambio')
    expect(textos).not.toContain('Aprobar')
    expect(textos).not.toContain('Rechazar')
  })
})
