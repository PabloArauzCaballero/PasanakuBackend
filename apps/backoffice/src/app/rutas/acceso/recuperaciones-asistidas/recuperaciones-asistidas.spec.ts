import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { Sesion } from '../../../nucleo/sesion'
import type { RecuperacionAsistida } from '../dominio/recuperacion-asistida'
import { RevisionDeAsistida } from './revision-de-asistida'

/** CU-09 §4b **[contra HTTP simulado, datos SINTÉTICOS]**: qué puede firmar cada persona y a dónde va la firma. */
const GW = 'http://gw/api/v1'
const ID = '5e1f0000-aaaa-4bbb-8ccc-0000000000a1'
const EVIDENCIA = 'v2.'.padEnd(40, 'r')
const VENCE = '2999-01-01T00:00:00Z'
const MOTIVO = 'Las fotos coinciden con su expediente'
const PEDIDO = { id: ID, usuarioId: 'u-1', nombres: 'Ana', apellidos: 'Prueba', estado: 'EN_REVISION', enviadaEn: '2026-12-25T10:00:00Z', correoNuevoDeOtraCuenta: false, perdioAutenticador: false, vecesFrenada: 0, otrosPedidosVivos: 0 } as RecuperacionAsistida
const VERIFICAR = 'RECUPERACION_PERSONA_VERIFICAR'
const APROBAR = 'RECUPERACION_PERSONA_APROBAR'

describe('RevisionDeAsistida', () => {
  let http: HttpTestingController
  beforeEach(() => {
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:foto'), revokeObjectURL: vi.fn() }))
    TestBed.configureTestingModule({
      providers: [provideZonelessChangeDetection(), provideRouter([]), provideHttpClient(withInterceptors([erroresInterceptor])), provideHttpClientTesting(), { provide: GATEWAY, useValue: GW }],
    })
    http = TestBed.inject(HttpTestingController)
  })
  afterEach(() => {
    http.verify()
    vi.unstubAllGlobals()
  })

  function crear(cambios: Partial<Omit<RecuperacionAsistida, 'estado'>> & { estado?: string }, permisos: string[], fotos = true) {
    TestBed.inject(Sesion).abrir('token', permisos, 'SOPORTE', 'yo')
    const f = TestBed.createComponent(RevisionDeAsistida)
    const emitidas: RecuperacionAsistida[] = []
    f.componentInstance.decidida.subscribe((r) => emitidas.push(r))
    f.componentRef.setInput('pedido', { ...PEDIDO, ...cambios } as RecuperacionAsistida)
    f.detectChanges()
    if (fotos) for (const c of ['ANVERSO', 'REVERSO', 'SELFIE']) http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/fotos/${c}`).flush(new Blob(['x']))
    f.detectChanges()
    const el = f.nativeElement as HTMLElement
    const boton = (texto: string) => Array.from(el.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)
    const pulsar = (texto: string) => {
      boton(texto)!.click()
      f.detectChanges()
    }
    const escribir = (selector: string, valor: string) => {
      const i = el.querySelector(selector) as HTMLInputElement
      i.value = valor
      i.dispatchEvent(new Event('input'))
      f.detectChanges()
    }
    return { f, el, emitidas, boton, pulsar, escribir }
  }

  for (const [estado, permiso, ruta, acto, abrir, confirmar] of [
    ['EN_REVISION', VERIFICAR, 'verificacion', 'VERIFICAR_RECUPERACION_DE_PERSONA', 'Verificar identidad', 'Es la misma persona'],
    ['VERIFICADA', APROBAR, 'aprobacion', 'APROBAR_RECUPERACION_DE_PERSONA', 'Aprobar', 'Aprobar'],
  ] as const) {
    it(`correcto: ${ruta} se firma atada a ese pedido`, () => {
      const v = crear({ estado, verificadaPor: 'otra' }, [permiso])
      expect(v.el.querySelectorAll('img')).toHaveLength(3)
      v.pulsar(abrir)
      const d = http.expectOne(`${GW}/sesiones/desafios`)
      expect(d.request.body).toEqual({ proposito: 'ADMIN', audiencia: 'aportaya-identidad', acto, recurso: ID })
      d.flush({ desafioId: 'd1', expiraEn: VENCE, tipoDeFactor: 'TOTP' })
      v.escribir('textarea', MOTIVO)
      v.escribir('ap-campo-otp input', '481516')
      const dialogo = Array.from(v.el.querySelectorAll('ap-dialogo button')).filter((b) => b.textContent?.trim() === confirmar)
      ;(dialogo.at(-1) as HTMLButtonElement).click()
      http.expectOne(`${GW}/sesiones/desafios/d1/verificacion`).flush({ evidencia: EVIDENCIA, expiraEn: VENCE, jti: 'j' })
      const r = http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/${ruta}`)
      expect(r.request.body).toEqual({ motivo: MOTIVO, evidenciaMfa: EVIDENCIA })
      r.flush({ ...PEDIDO, estado: 'APROBADA' })
      expect(v.emitidas).toHaveLength(1)
    })
  }

  it('límite: quien verificó no ve «Aprobar» y se le dice por qué', () => {
    const v = crear({ estado: 'VERIFICADA', verificadaPor: 'yo' }, [VERIFICAR, APROBAR])
    expect(v.boton('Aprobar')).toBeUndefined()
    expect(v.el.textContent).toContain('La aprobación la da otra persona')
    expect(v.boton('Rechazar')).toBeDefined()
  })

  it('límite: quien firma ve que la dueña ya frenó uno, que hay otro pedido y que perdió el autenticador', () => {
    const { el } = crear({ vecesFrenada: 1, otrosPedidosVivos: 2, perdioAutenticador: true }, [VERIFICAR])
    for (const t of ['pudo ser la dueña o quien tenga su teléfono', 'Quedan otros 2 sin terminar', 'También perdió su aplicación de códigos']) expect(el.textContent).toContain(t)
  })

  it('límite: frenado dos veces, pide verla en vivo, dice a dónde escribirle y la firma lo declara', () => {
    const { el } = crear({ vecesFrenada: 1, enVivoDesde: '2026-12-25T10:00:00Z', fueraDePlazo: true, correoDeContacto: 'persona@ejemplo.test' }, [VERIFICAR])
    for (const t of ['Pasó el plazo de siete días', 'hay que verla en vivo', 'persona@ejemplo.test', 'queda en pausa']) expect(el.textContent).toContain(t)
    expect(el.textContent).not.toContain('Ya se frenó un pedido por esta cuenta')
  })

  it('límite: tras un rechazo en vivo avisa que la vía quedó cerrada, y solo quien aprueba la reabre', () => {
    const cerrada = { estado: 'RECHAZADA', enVivoDesde: '2026-12-25T10:00:00Z', viaCerrada: true, fueraDePlazo: true }
    const { el } = crear(cerrada, [APROBAR])
    expect(el.textContent).toContain('Esta cuenta no acepta pedidos nuevos')
    expect(el.textContent).toContain('Volver a aceptar pedidos')
    expect(el.textContent).not.toContain('Pasó el plazo')
  })

  it('límite: quien solo verifica no la reabre', () => {
    const { el } = crear({ estado: 'RECHAZADA', enVivoDesde: '2026-12-25T10:00:00Z', viaCerrada: true }, [VERIFICAR])
    expect(el.textContent).not.toContain('Volver a aceptar pedidos')
  })

  it('límite: con un solo permiso no se ofrece la otra firma', () => {
    expect(crear({}, [APROBAR]).boton('Verificar identidad')).toBeUndefined()
  })

  it('límite: el correo nuevo de otra cuenta solo deja rechazar', () => {
    const v = crear({ correoNuevoDeOtraCuenta: true }, [VERIFICAR])
    expect(v.boton('Verificar identidad')).toBeUndefined()
    v.pulsar('Rechazar')
    http.expectNone(`${GW}/sesiones/desafios`)
    v.escribir('textarea', MOTIVO)
    v.pulsar('Rechazar pedido')
    const r = http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/rechazo`)
    expect(r.request.body).toEqual({ motivo: MOTIVO })
    r.flush(PEDIDO)
  })

  it('inválido: una foto que no llega se dice y se puede volver a pedir; ya cerrado no hay firmas', () => {
    const v = crear({ estado: 'COMPLETADA' }, [VERIFICAR, APROBAR], false)
    http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/fotos/ANVERSO`).error(new ProgressEvent('error'))
    http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/fotos/REVERSO`).flush(new Blob(['x']))
    http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/fotos/SELFIE`).flush(new Blob(['x']))
    v.f.detectChanges()
    v.pulsar('No se pudo cargar. Probar de nuevo')
    http.expectOne(`${GW}/recuperaciones-asistidas/${ID}/fotos/ANVERSO`).flush(new Blob(['x']))
    v.f.detectChanges()
    expect(v.el.querySelectorAll('img')).toHaveLength(3)
    expect(v.boton('Rechazar')).toBeUndefined()
  })
})
