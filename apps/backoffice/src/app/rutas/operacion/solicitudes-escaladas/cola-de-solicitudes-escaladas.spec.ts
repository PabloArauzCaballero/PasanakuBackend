import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed } from '@angular/core/testing'
import { beforeEach, describe, expect, it } from 'vitest'
import { moduloOperacionExplicacion } from '../../../nucleo/explicaciones/explicaciones-operacion'
import { Sesion } from '../../../nucleo/sesion'
import type { SolicitudDeAdmision } from '../../admisiones/dominio/cu68-admision'
import { asentar, boton, configurar, filasDe, GW, responder, texto } from '../comun/bandeja.apoyo'
import { ColaDeSolicitudesEscaladas } from './cola-de-solicitudes-escaladas'

const URL = `${GW}/grupos/solicitudes-escaladas`
/** Datos sintéticos. */
const escalada = (n: number): SolicitudDeAdmision => ({
  solicitudId: `9f1c2b7e-3a54-4d0e-8a61-${String(n).padStart(12, '0')}`,
  usuarioId: `usuario-${n}`,
  postulante: `Persona ${n}`,
  grupoId: 'grupo-1',
  grupoCodigo: 'PSK-0042',
  cuposSolicitados: 1,
  estado: 'PENDIENTE',
  fechaSolicitud: '2026-09-10T10:00:00Z',
  escaladaEn: '2026-09-12T10:00:00Z',
})
/** Sin `whenStable`: con el pedido en vuelo la pantalla no se estabiliza hasta que responda. */
const abrir = (...permisos: string[]) => {
  TestBed.inject(Sesion).abrir('t', permisos, 'r')
  const f = TestBed.createComponent(ColaDeSolicitudesEscaladas)
  f.detectChanges()
  return f
}
const enlaces = (f: { nativeElement: unknown }) => (f.nativeElement as HTMLElement).querySelectorAll('a[href^="/admisiones/"]').length

/** D7 · la cola real. Antes la pantalla decía que el servidor no la publicaba, y sí la publica. */
describe('ColaDeSolicitudesEscaladas · la cola del servidor (D7)', () => {
  let http: HttpTestingController
  beforeEach(() => (http = configurar()))

  it('aceptado: pide la cola y muestra cada solicitud escalada en el orden del servidor', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER', 'SOLICITUD_INGRESO_RESOLVER')
    await responder(f, http.expectOne(URL), [escalada(2), escalada(1)])
    expect(filasDe<SolicitudDeAdmision>(f)?.map((s) => s.postulante)).toEqual(['Persona 2', 'Persona 1'])
    expect(texto(f)).toContain('PSK-0042')
    expect(texto(f)).toContain('Escalada')
    expect(texto(f)).not.toContain('Todavía no hay una cola')
    http.verify()
  })

  it('aceptado: con acceso a Admisiones cada fila abre su expediente', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER', 'SOLICITUD_INGRESO_RESOLVER')
    await responder(f, http.expectOne(URL), [escalada(1)])
    expect(enlaces(f)).toBeGreaterThan(0)
    expect(texto(f)).not.toContain('aceptar o rechazar es de quien tiene acceso a Admisiones')
  })

  it('límite: sin acceso a Admisiones ve la cola, sin enlaces que lo reboten, y sabe a quién le toca', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER')
    await responder(f, http.expectOne(URL), [escalada(1)])
    expect(texto(f)).toContain('Persona 1')
    expect(enlaces(f)).toBe(0)
    expect(texto(f)).not.toContain('Ver expediente')
    expect(texto(f)).toContain('aceptar o rechazar es de quien tiene acceso a Admisiones')
  })

  it('límite: con más filas que la página, muestra las primeras y pasa a la siguiente', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER')
    await responder(f, http.expectOne(URL), Array.from({ length: 21 }, (_, i) => escalada(i)))
    expect(filasDe(f)).toHaveLength(20)
    f.componentInstance['pagina'].set(2)
    await asentar(f)
    expect(filasDe<SolicitudDeAdmision>(f)?.map((s) => s.postulante)).toEqual(['Persona 20'])
  })

  it('cargando: mientras no responde se ve la carga, no una cola vacía', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER')
    expect((f.nativeElement as HTMLElement).querySelector('ap-esqueleto')).not.toBeNull()
    expect(texto(f)).not.toContain('No hay solicitudes escaladas')
    await responder(f, http.expectOne(URL), [])
  })

  it('vacío: dice por qué no hay ninguna', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER')
    await responder(f, http.expectOne(URL), [])
    expect(texto(f)).toContain('No hay solicitudes escaladas')
    expect(texto(f)).toContain('48 horas sin respuesta')
  })

  it('error: no lo hace pasar por cola vacía y reintentar vuelve a pedirla', async () => {
    const f = abrir('SOLICITUD_INGRESO_VER')
    await responder(f, http.expectOne(URL), { codigo: 'AP-ERROR' }, 500)
    expect(texto(f)).not.toContain('No hay solicitudes escaladas')
    boton(f, 'Volver a intentar')!.click()
    f.detectChanges()
    await responder(f, http.expectOne(URL), [escalada(1)])
    expect(texto(f)).toContain('Persona 1')
  })

  it('la explicación de la vista cuenta la regla de las 48 horas, no un puntaje de riesgo', () => {
    const e = JSON.stringify(moduloOperacionExplicacion.vistas['/operacion/solicitudes-escaladas'])
    expect(e).toContain('48 horas')
    expect(e).not.toContain('scoring')
  })
})
