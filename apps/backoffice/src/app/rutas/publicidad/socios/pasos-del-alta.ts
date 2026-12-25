import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Paso, PasoDelAlta } from './dominio/pasos'
import { textosSocios } from './textos'

const t = textosSocios.pasos

/**
 * E7 · La navegación del alta: los siete pasos con su estado en TEXTO (no solo color) y el actual con `aria-current`. Existe
 * aparte de `ap-barra-de-pasos` porque esa solo dibuja el avance: acá se entra a cualquier paso, también a los ya hechos.
 */
@Component({
  selector: 'ap-pasos-del-alta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono],
  template: `
    <nav [attr.aria-label]="t.navegacion">
      <ol>
        @for (p of pasos(); track p.paso; let i = $index) {
          <li>
            <button type="button" [class]="p.estado" [attr.aria-current]="p.paso === actual() ? 'step' : null" (click)="elegido.emit(p.paso)">
              <span class="marca" aria-hidden="true">
                @if (p.estado === 'hecho') { <ap-icono nombre="aprobar" tamano="s4" /> }
                @else if (p.estado === 'bloqueado') { <ap-icono nombre="candado" tamano="s4" /> }
                @else if (p.estado === 'detenido') { <ap-icono nombre="cerrar" tamano="s4" /> }
                @else { {{ i + 1 }} }
              </span>
              <span class="texto"><span class="nombre">{{ t[p.paso] }}</span><small>{{ lectura(p) }}</small></span>
            </button>
          </li>
        }
      </ol>
    </nav>
  `,
  styles: `
    :host { display: block; container-type: inline-size; min-width: 0; }
    ol { display: grid; gap: var(--s1); margin: 0; padding: 0; list-style: none; }
    button { display: flex; align-items: center; gap: var(--s3); width: 100%; min-height: var(--area-tactil); padding: var(--s2) var(--s3); border: var(--borde-fino) solid transparent; border-radius: var(--r-md); background: transparent; color: var(--text); font: inherit; text-align: start; cursor: pointer; }
    button:hover { background: var(--surface-2); }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    button[aria-current] { background: var(--surface); border-color: var(--brand-texto); }
    .marca { display: inline-grid; place-items: center; flex: none; width: var(--s6); height: var(--s6); border: var(--borde-fino) solid var(--borde-control); border-radius: var(--r-pill); color: var(--text-2); font: var(--t-cuerpo-chico); font-weight: 600; }
    .hecho .marca { border-color: var(--ok-texto); color: var(--ok-texto); }
    .detenido .marca { border-color: var(--err-texto); color: var(--err-texto); }
    .texto { display: grid; min-width: 0; }
    .nombre { font-weight: 600; overflow-wrap: break-word; hyphens: auto; }
    small { color: var(--text-2); font: var(--t-cuerpo-chico); }
    /* Angosto: dos columnas para que los siete pasos entren sin empujar el contenido fuera de la primera pantalla. */
    @container (min-width: 20rem) and (max-width: 47.99rem) { ol { grid-template-columns: repeat(2, minmax(0, 1fr)); } button { padding-inline: var(--s2); gap: var(--s2); } }
    @container (min-width: 48rem) { ol { grid-template-columns: repeat(4, minmax(0, 1fr)); } }
  `,
})
export class PasosDelAlta {
  readonly pasos = input.required<PasoDelAlta[]>()
  readonly actual = input.required<Paso>()
  readonly elegido = output<Paso>()
  protected readonly t = t
  protected readonly lectura = (p: PasoDelAlta) =>
    p.estado === 'bloqueado' ? (p.paso === 'accesos' ? t.bloqueadoPorPaquete : t.bloqueado) : p.faltan ? t.faltan(p.faltan) : t[p.estado]
}
