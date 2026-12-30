import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { ComponentFixture, TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { GruposQueAfecta } from './grupos-que-afecta'
import { repartirGrupos } from './modelo-pantalla-parametros'

/** Doble HTTP con la forma de `GET /grupos/backoffice` (grupos.yaml). Grupos y códigos sintéticos. */
const GW = 'http://gw/api/v1'
const URL = `${GW}/grupos/backoffice`
const grupo = (n: number, estado: string) => ({ grupoId: `g000000${n}-0000-4000-8000-000000000000`, codigo: `GRP-${n}`, nombre: `Grupo sintético ${n}`, estado, montoAporte: '100.00', moneda: 'BOB', periodicidad: 'MENSUAL', cuposTotales: 10, cuposOcupados: 4, fechaInicio: null })

describe('repartirGrupos · un cambio rige solo para los grupos que todavía no iniciaron', () => {
  it('correcto: por iniciar reciben el cambio; iniciados conservan lo congelado; terminados no cuentan', () => {
    const r = repartirGrupos([grupo(1, 'BORRADOR'), grupo(2, 'ABIERTO_A_INSCRIPCION'), grupo(3, 'CONFORMADO'), grupo(4, 'EN_CURSO'), grupo(5, 'FINALIZADO')])
    expect(r.afectados.map((g) => g.codigo)).toEqual(['GRP-1', 'GRP-2'])
    expect(r.conservan.map((g) => g.codigo)).toEqual(['GRP-3', 'GRP-4'])
    expect(r.cerrados).toBe(1)
  })
  it('límite: lista vacía y un estado que el esquema no conoce no se cuenta como afectado', () => {
    expect(repartirGrupos([])).toEqual({ afectados: [], conservan: [], cerrados: 0 })
    expect(repartirGrupos([grupo(1, 'ESTADO_NUEVO')]).afectados).toEqual([])
  })
  it('inválido: SUSPENDIDO, que ya inició, conserva lo congelado', () => {
    expect(repartirGrupos([grupo(1, 'SUSPENDIDO')]).conservan).toHaveLength(1)
  })
})

describe('GruposQueAfecta · cuatro estados y sin permiso [UI con API simulada]', () => {
  let http: HttpTestingController
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
  })
  const texto = (f: ComponentFixture<unknown>) => (f.nativeElement as HTMLElement).textContent ?? ''
  async function montar(): Promise<ComponentFixture<GruposQueAfecta>> {
    const f = TestBed.createComponent(GruposQueAfecta)
    f.detectChanges()
    return f
  }
  async function resolver(f: ComponentFixture<GruposQueAfecta>): Promise<void> { await f.whenStable(); f.detectChanges() }

  it('cargando: anuncia que carga con nombre accesible', async () => {
    const f = await montar()
    f.detectChanges()
    expect((f.nativeElement as HTMLElement).querySelector('[role="status"][aria-label], [aria-busy="true"], ap-esqueleto')).not.toBeNull()
    http.expectOne((r) => r.url === URL).flush([])
  })

  it('con datos: dice cuántos grupos reciben el cambio y cuántos conservan lo congelado', async () => {
    const f = await montar()
    http.expectOne((r) => r.url === URL).flush([grupo(1, 'BORRADOR'), grupo(2, 'ABIERTO_A_INSCRIPCION'), grupo(3, 'EN_CURSO')])
    await resolver(f)
    expect(texto(f)).toContain('2 grupos recibirían el cambio · 1 grupo conserva lo congelado')
    expect(texto(f)).toContain('Grupo sintético 1')
    expect(texto(f)).not.toContain('Grupo sintético 3')
  })

  it('con la moneda del monto, solo los que no arrancaron en esa moneda', async () => {
    const f = TestBed.createComponent(GruposQueAfecta)
    f.componentRef.setInput('moneda', 'USD')
    f.detectChanges()
    http.expectOne((r) => r.url === URL).flush([grupo(1, 'BORRADOR'), { ...grupo(2, 'BORRADOR'), moneda: 'USD' }, { ...grupo(3, 'EN_CURSO'), moneda: 'USD' }])
    await resolver(f)
    expect(texto(f)).toContain('1 grupo recibiría el cambio · 1 grupo conserva lo congelado')
    expect(texto(f)).toContain('Grupo sintético 2')
    expect(texto(f)).not.toContain('Grupo sintético 1')
    expect(texto(f)).not.toContain('Grupo sintético 3')
  })

  it('con datos pero ninguno por iniciar: orienta en vez de quedar mudo', async () => {
    const f = await montar()
    http.expectOne((r) => r.url === URL).flush([grupo(3, 'EN_CURSO')])
    await resolver(f)
    expect(texto(f)).toContain('Ningún grupo está por iniciar')
  })

  it('vacío: no hay grupos, dice por qué y qué esperar', async () => {
    const f = await montar()
    http.expectOne((r) => r.url === URL).flush([])
    await resolver(f)
    expect(texto(f)).toContain('Todavía no hay grupos en la plataforma.')
    expect(texto(f)).toContain('Cuando una persona organizadora cree el primero')
  })

  it('sin permiso (403): lo dice y nombra el permiso, sin error crudo', async () => {
    const f = await montar()
    http.expectOne((r) => r.url === URL).flush({ codigo: 'X', mensaje: 'detalle interno' }, { status: 403, statusText: 'Forbidden' })
    await resolver(f)
    expect(texto(f)).toContain('Tu rol no puede ver los grupos.')
    expect(texto(f)).toContain('AUDITORIA_LEER')
    expect(texto(f)).not.toContain('detalle interno')
  })

  it('error (503): accionable con reintento, sin el detalle del backend', async () => {
    const f = await montar()
    http.expectOne((r) => r.url === URL).flush({ codigo: 'X', mensaje: 'detalle interno' }, { status: 503, statusText: 'Service Unavailable' })
    await resolver(f)
    expect(texto(f)).toContain('No se pudo cargar la lista de grupos.')
    expect(texto(f)).not.toContain('detalle interno')
    const boton = Array.from((f.nativeElement as HTMLElement).querySelectorAll('button')).find((b) => b.textContent?.includes('Volver a intentar'))
    expect(boton).toBeTruthy()
  })
})
