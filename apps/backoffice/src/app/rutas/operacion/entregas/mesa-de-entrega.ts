import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { RouterLink } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { textosEntregas } from './textos'

/**
 * Entregas (`/operacion/entregas`). D35: el pozo se mide, se autoriza y se ordena solo (saga `entrega-automatica`), así que
 * esta pantalla ya no opera: explica el camino y manda a la bandeja de desembolsos, donde se sigue cada orden. Presentacional
 * puro: no trae datos, no escribe nada; los tres endpoints manuales (`pozo-completo`, `refondeo`, `autorizacion`) responden 410.
 */
@Component({
  selector: 'ap-mesa-de-entrega',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <p class="intro">{{ t.intro }}</p>
      <div class="tarjeta">
        <h2>{{ t.pasosTitulo }}</h2>
        <ol class="pasos">
          @for (paso of t.pasos; track paso.titulo) {
            <li>
              <strong>{{ paso.titulo }}</strong>
              <span>{{ paso.texto }}</span>
            </li>
          }
        </ol>
      </div>
      <div class="tarjeta">
        <h2>{{ t.queSePuedeHacer }}</h2>
        <p>{{ t.seguimiento }}</p>
        <a class="accion" routerLink="/operacion/desembolsos">{{ t.irADesembolsos }}</a>
      </div>
    </section>
  `,
  styles: `
    .pantalla { display: flex; flex-direction: column; gap: var(--s5); min-width: 0; }
    .intro { margin: 0; color: var(--text-2); }
    .tarjeta { display: flex; flex-direction: column; gap: var(--s4); min-width: 0; padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    .tarjeta h2 { margin: 0; font-size: var(--t-lg); }
    .tarjeta p { margin: 0; }
    .pasos { list-style: decimal; display: flex; flex-direction: column; gap: var(--s3); margin: 0; padding-left: var(--s5); }
    .pasos li { display: flex; flex-direction: column; gap: var(--s1); }
    .pasos li span { color: var(--text-2); }
    .accion { align-self: flex-start; min-height: var(--area-tactil); display: inline-flex; align-items: center; padding: 0 var(--s4); border-radius: var(--r-md); border: var(--borde-fino) solid var(--border); color: var(--text); text-decoration: none; font-weight: 600; }
    .accion:hover { background: var(--surface-2, var(--surface)); }
    .accion:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class MesaDeEntrega {
  protected readonly t = textosEntregas

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
}
