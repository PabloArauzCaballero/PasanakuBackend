import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Icono } from '@aportaya/ui/icono/icono'
import { NOMBRE_DE_PLANTILLA } from '../nucleo/roles'
import { SocioActivo } from '../nucleo/socio-activo'

/** Quien representa a más de un negocio elige con cuál trabajar antes de ver nada (`listarMisSocios`). */
@Component({
  selector: 'ap-eleccion-de-socio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, Icono],
  template: `
    <ap-cabecera-de-pagina titulo="¿Con qué negocio vas a trabajar?" descripcion="Representás a más de un negocio. Podés cambiar cuando quieras desde la parte de arriba." />
    <ul>
      @for (s of socio.lista(); track s.socioId) {
        <li>
          <button type="button" (click)="socio.elegir(s.socioId)">
            <ap-icono nombre="tarjeta" tamano="s6" />
            <span class="textos"><strong>{{ s.razonSocial }}</strong><small>Tu rol: {{ roles[s.plantilla ?? s.rol] }}</small></span>
            <ap-icono nombre="chevronDerecha" tamano="s5" />
          </button>
        </li>
      }
    </ul>
  `,
  styles: `
    :host { display: grid; gap: var(--s4); }
    ul { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fill, minmax(min(100%, calc(var(--s7) * 7)), 1fr)); }
    button { display: flex; align-items: center; gap: var(--s3); width: 100%; min-height: calc(var(--s7) * 2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); color: var(--text); text-align: left; font: inherit; cursor: pointer; transition: border-color var(--mov-micro) ease-out, transform var(--mov-micro) var(--curva-llega); }
    button:hover { border-color: var(--verde-solido); transform: translateY(calc(var(--s1) * -0.5)); }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .textos { display: grid; flex: 1; min-width: 0; }
    strong { font: var(--t-cuerpo-fuerte); overflow-wrap: anywhere; }
    small { font: var(--t-cuerpo-chico); color: var(--text-2); }
    @media (prefers-reduced-motion: reduce) { button { transition: none; } button:hover { transform: none; } }
  `,
})
export class EleccionDeSocio {
  protected readonly socio = inject(SocioActivo)
  protected readonly roles = NOMBRE_DE_PLANTILLA
}
