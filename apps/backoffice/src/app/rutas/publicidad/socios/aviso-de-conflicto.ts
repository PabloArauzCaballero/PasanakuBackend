import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { textosSocios } from './textos'

const t = textosSocios.conflicto

/**
 * E7 · «Otra persona cambió esto»: no gana el último en silencio. Primero ofrece traer lo último; ya traído, dice qué cambió
 * y con qué valor, y quien edita decide si guarda igual. Lo escrito nunca se pierde.
 */
@Component({
  selector: 'ap-aviso-de-conflicto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton],
  template: `
    <div role="alert">
      <ap-alerta tono="aviso" [titulo]="t.titulo">
        {{ t.explicacion }}
        @if (alDia()) {
          @if (cambios().length) {
            <strong class="linea">{{ t.cambiaron }}</strong>
            <ul>@for (c of cambios(); track c.campo) { <li><strong>{{ c.campo }}</strong>: {{ t.ahoraDice(c.valor) }}</li> }</ul>
          }
          <span class="linea">{{ t.nada }}</span>
        }
      </ap-alerta>
    </div>
    @if (!alDia()) { <ap-boton icono="descargar" (pulsado)="traer.emit()">{{ t.traer }}</ap-boton> }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); justify-items: start; }
    div { width: 100%; }
    .linea { display: block; margin-top: var(--s2); }
    ul { margin: var(--s1) 0 0; padding-inline-start: var(--s5); overflow-wrap: anywhere; }
  `,
})
export class AvisoDeConflicto {
  readonly cambios = input<{ campo: string; valor: string }[]>([])
  readonly alDia = input(false)
  readonly traer = output<void>()
  protected readonly t = t
}
