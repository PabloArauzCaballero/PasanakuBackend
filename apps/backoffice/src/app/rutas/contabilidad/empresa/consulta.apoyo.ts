import type { HttpTestingController } from '@angular/common/http/testing'
import type { Type } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { esperar, GW } from '../listado/listado.apoyo'

/** Monta una pantalla de `empresa/` contra el doble del gateway (regla 65). */
export async function montarConsulta<T>(componente: Type<T>): Promise<ComponentFixture<T>> {
  const fixture = TestBed.createComponent(componente)
  fixture.detectChanges()
  await esperar(fixture)
  return fixture
}

/** Responde el único pedido pendiente a esa ruta, sin mirar los parámetros. */
export async function responder(fixture: ComponentFixture<unknown>, http: HttpTestingController, ruta: string, cuerpo: object, status?: number): Promise<void> {
  http.expectOne((r) => r.url === `${GW}${ruta}`).flush(cuerpo, status ? { status, statusText: 'x' } : {})
  await esperar(fixture)
  await esperar(fixture)
}
