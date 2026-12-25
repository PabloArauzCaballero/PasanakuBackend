import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, Router } from '@angular/router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { GATEWAY, GW } from '../../nucleo/gateway'
import type { SolicitudDeAdmision } from './dominio/cu68-admision'
import { EntradaDeAdmision } from './entrada-de-admision'

const SOLICITUDES_FIXTURE: SolicitudDeAdmision[] = [
  {
    solicitudId: '9f1c2b7e-3a54-4d0e-8a61-5b7d2c9e4f10',
    usuarioId: 'usr-1',
    postulante: 'Marcelo Rojas',
    grupoId: 'grp-1',
    grupoCodigo: 'PSK-0042',
    cuposSolicitados: 2,
    estado: 'PENDIENTE',
    fechaSolicitud: '2026-09-10T10:00:00-04:00',
  },
]

describe('EntradaDeAdmision · escaladas', () => {
  let http: HttpTestingController
  let router: Router

  beforeEach(() => {
    TestBed.resetTestingModule()
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([{ path: 'admisiones', component: EntradaDeAdmision }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: GATEWAY, useValue: GW },
      ],
    })
    http = TestBed.inject(HttpTestingController)
    router = TestBed.inject(Router)
  })

  afterEach(() => http.verify())

  describe('D7 · filtro «Escalada» (sin respuesta del organizador a las 48 h)', () => {
    const ESCALADA: SolicitudDeAdmision = { ...SOLICITUDES_FIXTURE[0]!, escaladaEn: '2026-09-12T10:00:00Z' }

    it('con el filtro pide GET /grupos/solicitudes-escaladas, muestra la fila como «Escalada» y no vuelve a filtrar por estado', async () => {
      await router.navigate(['/admisiones'], { queryParams: { estado: 'ESCALADA' } })
      const fixture = TestBed.createComponent(EntradaDeAdmision)
      fixture.detectChanges()

      http.expectOne(`${GW}/grupos/solicitudes`).flush(SOLICITUDES_FIXTURE)
      http.expectOne(`${GW}/grupos/solicitudes-escaladas`).flush([ESCALADA])
      await fixture.whenStable()
      fixture.detectChanges()

      const comp = fixture.componentInstance
      expect(comp['encontradas']()).toHaveLength(1)
      const texto = (fixture.nativeElement as HTMLElement).textContent ?? ''
      expect(texto).toContain('Marcelo Rojas')
      expect(texto).toContain('Escalada')
    })

    it('cargando: mientras la consulta de escaladas no responde se ve el estado de carga, no una lista vacía', async () => {
      await router.navigate(['/admisiones'], { queryParams: { estado: 'ESCALADA' } })
      const fixture = TestBed.createComponent(EntradaDeAdmision)
      fixture.detectChanges()
      http.expectOne(`${GW}/grupos/solicitudes`).flush(SOLICITUDES_FIXTURE)
      const pendiente = http.expectOne(`${GW}/grupos/solicitudes-escaladas`)
      fixture.detectChanges()
      const el = fixture.nativeElement as HTMLElement
      expect(el.querySelector('ap-esqueleto')).not.toBeNull()
      expect(el.textContent ?? '').not.toContain('No hay solicitudes escaladas')
      pendiente.flush([])
    })

    it('sin el filtro no consulta las escaladas (la bandeja general no paga una segunda llamada)', async () => {
      const fixture = TestBed.createComponent(EntradaDeAdmision)
      fixture.detectChanges()
      http.expectOne(`${GW}/grupos/solicitudes`).flush(SOLICITUDES_FIXTURE)
      await fixture.whenStable()
      http.expectNone(`${GW}/grupos/solicitudes-escaladas`)
    })

    it('vacío: dice por qué no hay escaladas y qué esperar, no un vacío mudo', async () => {
      await router.navigate(['/admisiones'], { queryParams: { estado: 'ESCALADA' } })
      const fixture = TestBed.createComponent(EntradaDeAdmision)
      fixture.detectChanges()
      http.expectOne(`${GW}/grupos/solicitudes`).flush(SOLICITUDES_FIXTURE)
      http.expectOne(`${GW}/grupos/solicitudes-escaladas`).flush([])
      await fixture.whenStable()
      fixture.detectChanges()
      const texto = (fixture.nativeElement as HTMLElement).textContent ?? ''
      expect(texto).toContain('No hay solicitudes escaladas')
    })

    it('error del servidor (500): no lanza al pintar y ofrece reintentar', async () => {
      await router.navigate(['/admisiones'], { queryParams: { estado: 'ESCALADA' } })
      const fixture = TestBed.createComponent(EntradaDeAdmision)
      fixture.detectChanges()
      http.expectOne(`${GW}/grupos/solicitudes`).flush(SOLICITUDES_FIXTURE)
      http.expectOne(`${GW}/grupos/solicitudes-escaladas`).flush({ codigo: 'AP-ERROR' }, { status: 500, statusText: 'Internal Server Error' })
      await fixture.whenStable()
      fixture.detectChanges()
      const texto = (fixture.nativeElement as HTMLElement).textContent ?? ''
      expect(texto).toContain('Volver a intentar')
    })
  })
})
