import { DOCUMENT, ElementRef, Injector, afterNextRender, inject } from '@angular/core'

/**
 * WCAG 2.4.3: moves the focus, and with it the scroll, to what just appeared inside this component. Call it in a field initializer.
 * With `soloSiSePerdio` it leaves the focus alone if the person already moved to another control while waiting.
 */
export function crearEnfoque(): (selector: string, soloSiSePerdio?: boolean) => void {
  const anfitrion = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement
  const injector = inject(Injector)
  const documento = inject(DOCUMENT)
  return (selector, soloSiSePerdio = false) =>
    void afterNextRender(
      () => {
        const actual = documento.activeElement
        const perdido = !actual || actual === documento.body || actual.closest('[data-pide-foco]') !== null
        if (!soloSiSePerdio || perdido) anfitrion.querySelector<HTMLElement>(selector)?.focus()
      },
      { injector },
    )
}
