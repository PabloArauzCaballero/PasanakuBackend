import { ApplicationRef, type Type } from '@angular/core'
import { TestBed, type ComponentFixture } from '@angular/core/testing'
import { proveerDoble, type Doble } from '../src/doble/proveer-doble'
import type { Escenario } from '../src/doble/backend-doble'

/** Ayudas de DOM para las specs de componentes: buscan como lo haría una persona (por texto y rol), no por estructura. */

export async function estable(): Promise<void> {
  // Dos vueltas: la primera resuelve los httpResource; la segunda, lo que dispararon sus efectos.
  await TestBed.inject(ApplicationRef).whenStable()
  await new Promise((r) => setTimeout(r, 0))
  await TestBed.inject(ApplicationRef).whenStable()
}

export async function montar<T>(componente: Type<T>, escenario: Escenario = 'correcto'): Promise<{ fixture: ComponentFixture<T>; doble: Doble; raiz: HTMLElement }> {
  const doble = proveerDoble(escenario)
  TestBed.configureTestingModule({ providers: doble.proveedores })
  const fixture = TestBed.createComponent(componente)
  await estable()
  return { fixture, doble, raiz: fixture.nativeElement as HTMLElement }
}

export function texto(raiz: Element): string {
  return (raiz.textContent ?? '').replace(/\s+/g, ' ').trim()
}

/** El botón cuyo nombre accesible (aria-label o texto) contiene `nombre`. */
export function boton(raiz: Element, nombre: string): HTMLButtonElement {
  const todos = [...raiz.querySelectorAll('button')] as HTMLButtonElement[]
  const b = todos.find((x) => (x.getAttribute('aria-label') ?? texto(x)).includes(nombre))
  if (!b) throw new Error(`No hay botón «${nombre}». Hay: ${todos.map((x) => x.getAttribute('aria-label') ?? texto(x)).join(' | ')}`)
  return b
}

export async function pulsar(raiz: Element, nombre: string): Promise<void> {
  boton(raiz, nombre).click()
  await estable()
}

/** Escribe en el campo cuya etiqueta es `etiqueta`, como lo haría el teclado (evento `input`). */
export async function escribir(raiz: Element, etiqueta: string, valor: string): Promise<HTMLInputElement | HTMLTextAreaElement> {
  const label = [...raiz.querySelectorAll('label')].find((l) => texto(l) === etiqueta)
  const campo = label ? (raiz.querySelector(`#${label.htmlFor}`) as HTMLInputElement | HTMLTextAreaElement | null) : null
  if (!campo) throw new Error(`No hay campo con la etiqueta «${etiqueta}»`)
  campo.value = valor
  campo.dispatchEvent(new Event('input'))
  await estable()
  return campo
}

export async function elegirOpcion(raiz: Element, etiqueta: string, textoDeOpcion: string): Promise<void> {
  const label = [...raiz.querySelectorAll('label')].find((l) => texto(l) === etiqueta)
  const select = label ? (raiz.querySelector(`#${label.htmlFor}`) as HTMLSelectElement | null) : null
  const opcion = select ? [...select.options].find((o) => texto(o) === textoDeOpcion) : undefined
  if (!select || !opcion) throw new Error(`No hay opción «${textoDeOpcion}» en «${etiqueta}»`)
  select.value = opcion.value
  select.dispatchEvent(new Event('change'))
  await estable()
}

export function dialogoAbierto(raiz: Element): HTMLDialogElement | null {
  return raiz.querySelector('dialog[open]')
}
