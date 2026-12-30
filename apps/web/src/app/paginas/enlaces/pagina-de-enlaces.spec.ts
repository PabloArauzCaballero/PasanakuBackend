import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { BloquesDePaginaVista } from '@aportaya/ui/bloques-de-pagina/bloques-de-pagina'
import { describe, expect, it } from 'vitest'

/** CU-186 · lo que escribe quien arma la página se ve como texto, nunca como marcado. */
describe('página de enlaces · CU-186', () => {
  it('un <script> en un título se lee como texto y no crea ningún elemento', async () => {
    TestBed.configureTestingModule({ providers: [provideZonelessChangeDetection()] })
    const vista = TestBed.createComponent(BloquesDePaginaVista)
    vista.componentRef.setInput('bloques', [
      { tipo: 'TITULO', texto: '<script>alert(1)</script>' },
      { tipo: 'TEXTO', texto: '<img src=x onerror=alert(1)>' },
    ])
    await vista.whenStable()

    const raiz = vista.nativeElement as HTMLElement
    expect(raiz.querySelector('h2')!.textContent).toBe('<script>alert(1)</script>')
    expect(raiz.querySelector('script, img')).toBeNull()
  })
})
