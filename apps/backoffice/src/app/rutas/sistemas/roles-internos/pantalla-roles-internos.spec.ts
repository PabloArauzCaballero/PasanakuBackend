import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import type { RolCatalogo } from 'clientes/angular/identidad'
import { GATEWAY } from '../../../nucleo/gateway'
import { GW_DE_PRUEBA, probarListadoHttp } from '../compartido/pruebas-http.apoyo'
import { estabilizar, pulsar, texto } from '../compartido/pruebas.apoyo'
import { PantallaRolesInternos } from './pantalla-roles-internos'

const ROLES_EJEMPLO: RolCatalogo[] = [
  {
    id: 'r-1',
    codigo: 'RISK_ANALYST',
    nombre: 'Analista de Riesgo',
    ambito: 'PLATAFORMA',
    departamento: 'RIESGOS',
    descripcion: 'Monitoreo de score y alertas de morosidad',
    esSistema: true,
    permisos: ['ALERTAS_RIESGO_LEER', 'SCORE_CONSULTAR'],
  },
  {
    id: 'r-2',
    codigo: 'OPERATIONS_MANAGER',
    nombre: 'Gerente de Operaciones',
    ambito: 'PLATAFORMA',
    departamento: 'OPERACIONES',
    descripcion: 'Supervisión de conciliación y cierres diarios',
    esSistema: true,
    permisos: ['CIERRES_DIARIOS_GESTIONAR'],
  },
]

describe('PantallaRolesInternos', () => {
  let http: HttpTestingController

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: 'http://gw/api/v1' },
      ],
    })
    http = TestBed.inject(HttpTestingController)
  })

  afterEach(() => http.verify())

  it('renderiza la lista de roles por departamento', async () => {
    const fixture = TestBed.createComponent(PantallaRolesInternos)
    fixture.detectChanges()

    http.expectOne('http://gw/api/v1/roles?asignablesAPersonalInterno=true').flush(ROLES_EJEMPLO)
    http.expectOne('http://gw/api/v1/roles/solicitudes').flush([])
    await fixture.whenStable()
    fixture.detectChanges()

    const texto = (fixture.nativeElement as HTMLElement).textContent ?? ''
    expect(texto).toContain('RISK_ANALYST')
    expect(texto).toContain('Analista de Riesgo')
    expect(texto).toContain('OPERATIONS_MANAGER')
    expect(texto).toContain('Gerente de Operaciones')
  })
})

describe('PantallaRolesInternos · listado del kit en los tres niveles', () => {
  probarListadoHttp<RolCatalogo>({
    componente: PantallaRolesInternos,
    url: `${GW_DE_PRUEBA}/roles?asignablesAPersonalInterno=true`,
    filas: (n) => Array.from({ length: n }, (_, i) => ({ id: `r-${i + 1}`, codigo: i === 3 ? 'TREASURY_LEAD' : `ROL_${i + 1}`, nombre: `Rol ${i + 1}`, ambito: 'INTERNO', departamento: i % 5 === 0 ? 'AUDITORIA' : 'OPERACIONES', descripcion: 'Rol sintético', esSistema: i % 2 === 0, permisos: ['ALERTAS_RIESGO_LEER'] })),
    respuestasExtra: { [`${GW_DE_PRUEBA}/roles/solicitudes`]: [] },
    textoVacio: 'No hay roles internos configurados.',
    busqueda: { termino: 'treasury', esperadas: 1 },
    filtro: { etiqueta: 'Departamento', valor: 'AUDITORIA', esperadas: 5 },
  })

  it('Ver permisos abre el cajón con los permisos del rol; en los roles de sistema no hay Editar', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW_DE_PRUEBA }] })
    const http = TestBed.inject(HttpTestingController)
    const f = TestBed.createComponent(PantallaRolesInternos)
    f.detectChanges()
    http.expectOne(`${GW_DE_PRUEBA}/roles?asignablesAPersonalInterno=true`).flush(ROLES_EJEMPLO)
    http.expectOne(`${GW_DE_PRUEBA}/roles/solicitudes`).flush([])
    const el = await estabilizar(f)
    // Los roles de sistema solo se ven: «Editar rol» aparece únicamente en los personalizados.
    expect(Array.from(el.querySelectorAll('tbody button')).map((b) => texto(b))).toEqual(['Ver permisos', 'Ver permisos'])
    pulsar(el.querySelector('tbody tr')!, 'Ver permisos')
    await estabilizar(f)
    expect(texto(el.querySelector('ap-cajon-lateral'))).toContain(ROLES_EJEMPLO[0]!.permisos[0]!)
  })

  const PEDIDO = { id: 'sol-1', tipo: 'ASIGNAR', rolId: 'r-1', codigo: 'TESORERIA', nombre: 'Tesorería y conciliación', permisos: ['ENTREGA_EJECUTAR', 'TABLERO_VER'], permisosDeRiesgo: ['ENTREGA_EJECUTAR'], motivo: 'Cobertura de licencia', propuestaPor: 'usr-9', propuestaPorNombre: 'Persona Que Pide', propuestaEn: '2026-12-25T10:00:00Z', venceEn: '2099-01-01T10:00:00Z', usuarioId: 'usr-1', vigenteHasta: null, recibirian: [{ usuarioId: 'usr-1', nombre: 'Persona Sintética' }] } as const

  async function panelCon(pedido: object) {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW_DE_PRUEBA }] })
    const http = TestBed.inject(HttpTestingController)
    const f = TestBed.createComponent(PantallaRolesInternos)
    f.detectChanges()
    http.expectOne(`${GW_DE_PRUEBA}/roles?asignablesAPersonalInterno=true`).flush(ROLES_EJEMPLO)
    http.expectOne(`${GW_DE_PRUEBA}/roles/solicitudes`).flush([pedido])
    return (await estabilizar(f)).querySelector('ap-panel-de-solicitudes-de-rol')!
  }

  it('una asignación pendiente dice quién la pide, quién recibiría el rol, qué permisos son de riesgo y que no vence', async () => {
    const panel = await panelCon(PEDIDO)
    expect(texto(panel)).toContain('Dar el rol · Tesorería y conciliación')
    expect(texto(panel)).toContain('Lo pide Persona Que Pide')
    expect(texto(panel)).toContain('Permisos de riesgo alto: ENTREGA_EJECUTAR')
    expect(texto(panel)).toContain('Sin fecha de fin')
    expect(panel.querySelector('a')!.textContent).toBe('Persona Sintética')
    expect(panel.querySelector('a')!.getAttribute('href')).toBe('/sistemas/usuarios-internos/usr-1')
  })

  it('el plazo se lee en hora de Bolivia, también cuando en UTC ya es el día siguiente', async () => {
    const panel = await panelCon({ ...PEDIDO, vigenteHasta: '2027-01-16T03:59:59Z' })
    expect(texto(panel)).toContain('Hasta el 15/01/2027')
  })

  it('un cambio de rol nombra a todas las personas que recibirían el permiso', async () => {
    const panel = await panelCon({ ...PEDIDO, tipo: 'EDITAR', usuarioId: null, recibirian: [{ usuarioId: 'usr-1', nombre: 'Persona Uno' }, { usuarioId: 'usr-2', nombre: 'Persona Dos' }] })
    expect(texto(panel)).toMatch(/Lo reciben: +Persona Uno *, +Persona Dos/)
  })

  it('un pedido vencido lo dice y no ofrece aprobarlo', async () => {
    const panel = await panelCon({ ...PEDIDO, venceEn: '2020-01-02T03:00:00Z' })
    expect(texto(panel)).toContain('Venció el 01/01/2020')
    expect(Array.from(panel.querySelectorAll('button')).map((b) => b.textContent!.trim())).toEqual(['Rechazar'])
  })

  const QUITA = { ...PEDIDO, tipo: 'REVOCAR', codigo: 'SUPER_ADMIN', nombre: 'Superusuario', permisosDeRiesgo: [], recibirian: [], afectado: { usuarioId: 'usr-1', nombre: 'Persona Sintética' }, sinOtroSuperusuario: false }
  const botones = (panel: Element) => Array.from(panel.querySelectorAll('li button')).map((b) => b.textContent!.trim())

  it('quitar a un superusuario dice quién pierde el rol y qué pasa al aprobar', async () => {
    const panel = await panelCon(QUITA)
    expect(texto(panel)).toContain('Quitar el rol · Superusuario')
    expect(texto(panel)).toContain('Lo pierde: Persona Sintética')
    expect(texto(panel)).not.toContain('Lo recibe')
    pulsar(panel, 'Aprobar')
    TestBed.tick()
    expect(texto(panel.querySelector('dialog[open]'))).toContain('deja de ser superusuario ahora')
  })

  it('revisar una suspensión ofrece confirmarla o devolver la cuenta, no vence y avisa si no queda nadie', async () => {
    const panel = await panelCon({ ...QUITA, tipo: 'REVISAR', venceEn: '2020-01-02T03:00:00Z', sinOtroSuperusuario: true })
    expect(texto(panel)).toContain('Revisar una suspensión')
    expect(texto(panel)).toContain('Se suspendió a: Persona Sintética')
    expect(texto(panel)).toContain('La hizo Persona Que Pide')
    expect(texto(panel)).toContain('No queda ningún superusuario que pueda entrar')
    expect(texto(panel)).not.toContain('Venció')
    expect(botones(panel)).toEqual(['Confirmar suspensión', 'No correspondía'])
    pulsar(panel, 'No correspondía')
    TestBed.tick()
    expect(texto(panel.querySelector('dialog[open]'))).toContain('vuelve a estar activa, pero sin roles')
  })
})
