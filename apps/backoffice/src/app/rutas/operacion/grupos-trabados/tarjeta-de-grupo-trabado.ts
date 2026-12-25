import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { GrupoTrabado } from './dominio/grupos-trabados'
import { textosGruposTrabados } from './textos'
import { VistaPreviaDeLaDisolucion } from './vista-previa-de-disolucion'

/** Un grupo y sus expedientes abiertos. Los enlaces aparecen solo para quien puede abrirlos; el servidor vuelve a decidir. */
@Component({
  selector: 'ap-tarjeta-de-grupo-trabado',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, ChipEstado, Fecha, Monto, RouterLink, VistaPreviaDeLaDisolucion],
  template: `
    <header>
      <h2>{{ nombre() }}</h2>
      <p class="nota">{{ t.dias(peor()) }} · {{ t.personas(grupo().atrasos.length) }}</p>
    </header>
    <ul>
      @for (a of grupo().atrasos; track a.expedienteId) {
        <li>
          <div class="que">
            <strong>{{ a.codigo }}</strong>
            <span class="nota">{{ t.dias(a.diasDeAtraso) }} · <ap-monto [monto]="a.monto.monto" [moneda]="a.monto.moneda" /></span>
            @if (a.situacion === 'EN_PLAZO_DE_DESCARGO' && a.limiteDeDescargo) { <span class="nota">{{ t.limite }} <ap-fecha [iso]="a.limiteDeDescargo" /></span> }
          </div>
          <div class="chips">
            <ap-chip-estado [tono]="a.situacion === 'FIRME' ? 'error' : 'info'">{{ t.situacion[a.situacion] }}</ap-chip-estado>
            @if (a.frenaLaEntrega) { <ap-chip-estado tono="aviso">{{ t.frena }}</ap-chip-estado> }
            @if (a.reemplazo; as r) { <ap-chip-estado tono="neutro">{{ t.reemplazo[r.estado] }}</ap-chip-estado> }
          </div>
          @if (puedeVerExpediente()) { <a [routerLink]="['/cumplimiento/descargos', a.expedienteId]">{{ t.verExpediente(a.codigo) }}</a> }
        </li>
      }
    </ul>
    @if (puedeVerCifras()) {
      <ap-boton tamano="sm" (pulsado)="abierta.set(!abierta())">{{ abierta() ? t.ocultarPrevia : t.verPrevia }}</ap-boton>
      @if (abierta()) { <ap-vista-previa-de-disolucion [grupoId]="grupo().grupoId" /> }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font: var(--t-titulo-3); overflow-wrap: anywhere; }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s4); padding: var(--s3) 0; border-top: var(--borde-fino) solid var(--border); }
    .que { display: grid; flex: 1 1 14rem; min-width: 0; }
    .chips { display: flex; flex-wrap: wrap; gap: var(--s1) var(--s2); }
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); font: var(--t-cuerpo-fuerte); }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    ap-boton { justify-self: start; }
  `,
})
export class TarjetaDeGrupoTrabado {
  readonly grupo = input.required<GrupoTrabado>()
  readonly nombre = input.required<string>()
  readonly puedeVerExpediente = input(false)
  readonly puedeVerCifras = input(false)
  protected readonly t = textosGruposTrabados
  protected readonly abierta = signal(false)
  protected readonly peor = computed(() => Math.max(...this.grupo().atrasos.map((a) => a.diasDeAtraso)))
}
