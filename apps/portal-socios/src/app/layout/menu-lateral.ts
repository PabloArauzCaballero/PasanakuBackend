import { ChangeDetectionStrategy, Component, computed, inject, output } from '@angular/core'
import { RouterLink, RouterLinkActive } from '@angular/router'
import { Icono } from '@aportaya/ui/icono/icono'
import { MENU } from '../nucleo/menu'
import { SocioActivo } from '../nucleo/socio-activo'

/**
 * La navegación del portal: grupos FIJOS (nada se pliega), cada pantalla con su ícono y sin «Inicio». Se dibuja en la
 * barra lateral (escritorio) y en el cajón (celular). Lo que el rol no permite no se ofrece; la guarda de cada ruta y el
 * servidor lo exigen igual. La entrada activa se marca con superficie, peso y una barra, no solo con color (95.4.6).
 */
@Component({
  selector: 'ap-menu-lateral',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, RouterLinkActive, Icono],
  host: { role: 'navigation', 'aria-label': 'Secciones del portal' },
  template: `
    @for (g of grupos(); track g.titulo) {
      <section class="grupo" [attr.aria-labelledby]="'grupo-' + $index">
        <h2 class="rotulo" [id]="'grupo-' + $index">{{ g.titulo }}</h2>
        <ul>
          @for (e of g.entradas; track e.ruta) {
            <li>
              <a [routerLink]="e.ruta" routerLinkActive="activo" ariaCurrentWhenActive="page" (click)="navegado.emit()">
                <ap-icono [nombre]="e.icono" tamano="s5" /><span>{{ e.texto }}</span>
              </a>
            </li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); align-content: start; gap: var(--s4); color: var(--white); }
    .grupo { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s1); }
    .rotulo { margin: 0; padding: 0 var(--s3); font: var(--t-eyebrow); letter-spacing: var(--t-eyebrow-track); text-transform: uppercase; color: color-mix(in srgb, var(--white) 64%, transparent); }
    ul { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s1); }
    a { display: flex; align-items: center; gap: var(--s3); min-height: var(--area-tactil); padding: var(--s2) var(--s3); border-radius: var(--r-md); font: var(--t-cuerpo); color: color-mix(in srgb, var(--white) 80%, transparent); text-decoration: none; transition: background-color var(--mov-micro) ease-out, color var(--mov-micro) ease-out; }
    a:hover { background: color-mix(in srgb, var(--white) 8%, transparent); color: var(--white); }
    a.activo { background: color-mix(in srgb, var(--white) 10%, transparent); color: var(--white); font-weight: 600; box-shadow: inset var(--borde-foco) 0 0 0 var(--g300); }
    a.activo ap-icono { color: var(--g300); }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    a > span { min-width: 0; overflow-wrap: anywhere; }
    @media (prefers-reduced-motion: reduce) { a { transition: none; } }
  `,
})
export class MenuLateral {
  private readonly socio = inject(SocioActivo)
  readonly navegado = output<void>()
  /** Solo los grupos con alguna entrada que el rol puede abrir. */
  readonly grupos = computed(() =>
    MENU.map((g) => ({ ...g, entradas: g.entradas.filter((e) => this.socio.puede(e.vista)) })).filter((g) => g.entradas.length > 0),
  )
}
