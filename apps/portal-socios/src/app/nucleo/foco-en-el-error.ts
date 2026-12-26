import { ElementRef, Injector, afterNextRender, inject } from '@angular/core'

/**
 * Un error que queda fuera de la vista no avisa: después de pintar, el foco va al primer campo señalado o, si el error es
 * de todo el formulario, a su alerta (`data-error-general`, con `tabindex="-1"`). El navegador la trae a la vista y el
 * lector de pantalla la lee. Se llama en un inicializador de campo y devuelve la función que se usa al fallar.
 */
export function llevarAlError(): () => void {
  const anfitrion = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement
  const injector = inject(Injector)
  return () => void afterNextRender(() => anfitrion.querySelector<HTMLElement>('[aria-invalid="true"], [data-error-general]')?.focus(), { injector })
}
