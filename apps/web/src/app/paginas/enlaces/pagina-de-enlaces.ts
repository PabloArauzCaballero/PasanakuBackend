import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core'
import { Meta } from '@angular/platform-browser'
import { BloquesDePagina } from '../../verificadores/bloques-de-pagina'

/** CU-186 — `/p/:codigo`. Se dibuja en el navegador (así la vista se cuenta con quien mira) y no se indexa. */
@Component({
  selector: 'ap-pagina-de-enlaces',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'pagina' },
  imports: [BloquesDePagina],
  template: `
    <main id="contenido">
      <div class="contenedor contenedor--angosto cuerpo-pagina">
        <h1 class="texto-guia">Enlaces de AportaYa</h1>
        <ap-bloques-de-pagina [codigo]="codigo()" />
      </div>
    </main>
  `,
})
export class PaginaDeEnlaces {
  readonly codigo = input.required<string>()

  constructor() {
    inject(Meta).updateTag({ name: 'robots', content: 'noindex, nofollow' })
  }
}
