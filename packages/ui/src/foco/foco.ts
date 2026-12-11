import { ElementRef, Injector, type Signal, afterNextRender, effect, inject } from '@angular/core'

/**
 * WCAG 2.4.3 (orden del foco): cuando un formulario cambia de paso, el control que tenía el foco desaparece y el foco cae
 * al `<body>`. Esto deja el foco en el primer campo del paso nuevo, después de que Angular pinte; `selector` acota dónde
 * buscar. Se llama en un inicializador de campo (necesita el contexto de inyección) con la señal que dice en qué paso va.
 * El primer valor no mueve el foco: solo los cambios.
 */
export function enfocarPrimerCampoAlCambiar(paso: Signal<unknown>, selector = 'form input'): void {
  const anfitrion = inject<ElementRef<HTMLElement>>(ElementRef)
  const injector = inject(Injector)
  let primera = true
  effect(() => {
    paso()
    if (primera) return void (primera = false)
    afterNextRender(() => anfitrion.nativeElement.querySelector<HTMLElement>(selector)?.focus(), { injector })
  })
}
