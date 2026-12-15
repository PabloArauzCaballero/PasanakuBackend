import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { FIN, type AristaDeFlujo, type FlujoInfo } from './dominio/tipos'

const PREFIJO: Record<AristaDeFlujo['tipo'], string> = { exito: 'Si sale bien', condicion: 'Si', error: 'Error' }

/** The same graph as an ordered list: the text alternative for screen readers and the compact reading on a phone. */
@Component({
  selector: 'ap-lista-de-pasos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  template: `
    <ol class="pasos">
      @for (p of pasos(); track p.nodo.id) {
        <li class="paso">
          <p class="cabeza">
            <code class="id">{{ p.nodo.id }}</code>
            <span class="quien">{{ p.nodo.actor }} · {{ p.nodo.servicio }}</span>
          </p>
          @if (p.nodo.operacionId) {
            <a class="que" [routerLink]="['/sistemas/operaciones', p.nodo.operacionId]">{{ p.nodo.operacion }}</a>
          } @else {
            <span class="que">{{ p.nodo.componente }} ({{ p.nodo.disparador }})</span>
          }
          <p class="pre">{{ p.nodo.precondicion }}</p>
          <ul class="salidas">
            @for (a of p.salidas; track $index) {
              <li>{{ prefijo(a) }} {{ a.tipo === 'condicion' ? a.etiqueta : a.tipo === 'error' ? a.etiqueta + (a.http ? ' (HTTP ' + a.http + ')' : '') : '' }} → <strong>{{ destino(a.a) }}</strong></li>
            }
          </ul>
        </li>
      }
    </ol>
  `,
  styles: `
    :host { display: block; }
    .pasos { display: flex; flex-direction: column; gap: var(--s3); margin: 0; padding-left: var(--s4); }
    .paso { display: flex; flex-direction: column; gap: var(--s1); }
    .cabeza { display: flex; flex-wrap: wrap; gap: var(--s2); margin: 0; align-items: baseline; }
    .id { font-family: var(--mono); font-weight: 600; color: var(--text); }
    .quien { font: var(--t-etiqueta); color: var(--text-3); }
    .que { font-family: var(--mono); color: var(--brand-texto); overflow-wrap: anywhere; }
    .pre { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .salidas { margin: 0; padding-left: var(--s4); font: var(--t-cuerpo-chico); color: var(--text); }
  `,
})
export class ListaDePasos {
  readonly flujo = input.required<FlujoInfo>()

  protected readonly pasos = computed(() => {
    const f = this.flujo()
    return f.nodos.map((nodo) => ({ nodo, salidas: f.aristas.filter((a) => a.de === nodo.id) }))
  })

  protected prefijo(a: AristaDeFlujo): string {
    return PREFIJO[a.tipo]
  }

  protected destino(id: string): string {
    return id === FIN ? 'fin del flujo' : id
  }
}
