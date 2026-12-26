import type { HttpTestingController } from '@angular/common/http/testing'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { esperar } from '../../publicidad/publicidad.apoyo'
import { configurar, contestarFicha, evento, ID, T } from '../soporte.apoyo'
import { PantallaDeTicket } from './pantalla-de-ticket'

/** Apoyo de los specs de la ficha: el backend es un doble con la forma del contrato (regla 65). */
export type F = ComponentFixture<PantallaDeTicket>
export async function abrir(permisos?: string[]): Promise<{ http: HttpTestingController; f: F }> {
  const http = configurar(permisos)
  const f = TestBed.createComponent(PantallaDeTicket)
  f.componentRef.setInput('ticketId', ID)
  await esperar(f)
  return { http, f }
}
export async function escribir(f: F, etiqueta: string, valor: string): Promise<HTMLTextAreaElement> {
  const caja = [...document.querySelectorAll('ap-area-de-texto')].find((a) => a.textContent?.includes(etiqueta))!
  const area = caja.querySelector('textarea')!
  area.value = valor
  area.dispatchEvent(new Event('input'))
  await esperar(f)
  return area
}
/** Tras un acto la ficha pide lo nuevo: primero el hilo y después el resto. */
export async function contestarRefresco(http: HttpTestingController, f: F, ...x: Parameters<typeof contestarFicha> extends [unknown, ...infer R] ? R : never): Promise<void> {
  const [t, m = [], n = [], h = [evento(1, {})]] = x
  await esperar(f)
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/mensajes`).flush({ elementos: m, hayAnteriores: false, hayPosteriores: false })
  await esperar(f)
  http.expectOne((r) => r.method === 'GET' && r.url === T).flush(t)
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/notas`).flush({ elementos: n })
  http.expectOne((r) => r.method === 'GET' && r.url === `${T}/historial`).flush({ elementos: h })
  await esperar(f)
}
