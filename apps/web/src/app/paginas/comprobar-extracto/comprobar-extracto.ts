import { ChangeDetectionStrategy, Component } from '@angular/core'
import { CabeceraDePagina } from '../../layout/cabecera-de-pagina'
import { ComprobadorDeExtracto } from '../../verificadores/comprobador-de-extracto'

/** CU-15 — a donde lleva el QR de un extracto. Estática: el código lo lee el navegador y no llega al servidor de páginas. */
@Component({
  selector: 'ap-comprobar-extracto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'pagina' },
  imports: [CabeceraDePagina, ComprobadorDeExtracto],
  template: `
    <main id="contenido">
      <ap-cabecera-de-pagina etiqueta="Verificación pública" titulo="Comprobar un extracto" />
      <div class="contenedor contenedor--angosto cuerpo-pagina">
        <p class="texto-guia">¿Te dieron un extracto de AportaYa? Comprobá acá que lo emitimos nosotros. No hace falta tener cuenta, y no te decimos de quién es ni cuánto tiene.</p>
        @defer (hydrate on immediate) {
          <ap-comprobador-de-extracto />
        } @placeholder {
          <p role="status">Cargando…</p>
        }
      </div>
    </main>
  `,
})
export class ComprobarExtracto {}
