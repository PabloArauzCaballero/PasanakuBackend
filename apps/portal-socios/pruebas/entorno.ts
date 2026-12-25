import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting, type TestRequest } from '@angular/common/http/testing'
import { computed, type Provider, provideZonelessChangeDetection, signal } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter, type Routes } from '@angular/router'
import { GATEWAY, GW } from '../src/app/nucleo/gateway'
import { INTERCEPTORES } from '../src/app/nucleo/interceptores'
import { permite, type Permiso, type Rol, type Vista } from '../src/app/nucleo/roles'
import { Sesion } from '../src/app/nucleo/sesion'
import { SocioActivo } from '../src/app/nucleo/socio-activo'
import { SOCIO_A } from './doble/comunes'
import { PERMISOS_DE } from './doble/permisos'

/**
 * El entorno de una prueba de componente: zoneless, la cadena de interceptores REAL del portal y el backend de prueba
 * de Angular (`HttpTestingController`) que sirve el doble declarado (`pruebas/doble/`). Sesión abierta salvo que se pida.
 */
export function configurar(opciones: { providers?: Provider[]; rutas?: Routes; sinSesion?: boolean } = {}): HttpTestingController {
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideHttpClient(withInterceptors(INTERCEPTORES)),
      provideHttpClientTesting(),
      provideRouter(opciones.rutas ?? []),
      { provide: GATEWAY, useValue: GW },
      ...(opciones.providers ?? []),
    ],
  })
  if (!opciones.sinSesion) TestBed.inject(Sesion).abrir('token-de-prueba')
  return TestBed.inject(HttpTestingController)
}

/** Un `SocioActivo` fijo: el socio A con los permisos de ese rol, o los que se pidan. Las vistas solo leen estas señales. */
export function socioFijo(rol: Rol, retirosHabilitados = true, aMedida?: { permisos: Permiso[]; todas?: boolean }): Provider {
  const permisos = signal<ReadonlySet<Permiso>>(new Set(aMedida?.permisos ?? PERMISOS_DE[rol]))
  const todas = aMedida?.todas ?? true
  const plantilla = aMedida ? 'A_MEDIDA' : rol
  const habilitados = signal(retirosHabilitados)
  return {
    provide: SocioActivo,
    useValue: {
      elegidoId: signal<string | null>(SOCIO_A),
      permisos,
      plantilla: signal(plantilla),
      todasLasSucursales: signal(todas),
      tiene: (p: Permiso) => permisos().has(p),
      socio: computed(() => ({ socioId: SOCIO_A, razonSocial: 'Tienda Sintética Uno', estado: 'ACTIVO', rol, plantilla, permisos: [...permisos()], todasLasSucursales: todas })),
      lista: computed(() => []),
      retirosHabilitados: habilitados,
      puede: (v: Vista) => permite(v, permisos()) && (v !== 'retirar' || habilitados()),
    },
  }
}

/** La petición pendiente cuya URL empieza con `GW + ruta` (con o sin query). */
export function pedido(ctrl: HttpTestingController, metodo: string, ruta: string): TestRequest {
  return ctrl.expectOne((r) => r.method === metodo && r.url.split('?')[0] === `${GW}${ruta}`, `${metodo} ${ruta}`)
}

/** Un error del contrato: el estado HTTP y el cuerpo `{ codigo, mensaje, trazaId }`. */
export function fallar(req: TestRequest, estado: number, cuerpo: Parameters<TestRequest['flush']>[0]): void {
  req.flush(cuerpo, { status: estado, statusText: 'Error' })
}

/** Deja correr los efectos, los recursos y la detección de cambios (zoneless). */
export async function estabilizar(): Promise<void> {
  await new Promise((r) => setTimeout(r, 0))
  TestBed.tick()
  await new Promise((r) => setTimeout(r, 0))
  TestBed.tick()
}
