import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Estrellas } from '@aportaya/ui/estrellas/estrellas'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Tarjeta } from '@aportaya/ui/tarjeta/tarjeta'
import type { Encuesta } from '../dominio/cu161-tickets'
import { textosDeSoporte } from '../textos'

/** CU-160 · Cómo calificó la persona la atención, al cerrar el ticket. */
@Component({
  selector: 'ap-encuesta-del-ticket',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Estrellas, Fecha, Tarjeta],
  template: `
    @let e = encuesta();
    <ap-tarjeta [titulo]="t.titulo">
      <div class="contenido">
        <p class="nota"><ap-estrellas [valor]="e.puntaje" [etiqueta]="t.etiqueta" /> <span>{{ t.deCinco(e.puntaje) }}</span></p>
        @if (e.comentario) { <p class="dicho">{{ e.comentario }}</p> }
        <p class="suave"><ap-fecha [iso]="e.creadaEn" /></p>
      </div>
    </ap-tarjeta>
  `,
  styles: `
    .contenido { display: grid; gap: var(--s2); }
    p { margin: 0; overflow-wrap: anywhere; }
    .nota { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .dicho { white-space: pre-line; }
    .suave { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class EncuestaDelTicket {
  protected readonly t = textosDeSoporte.encuesta
  readonly encuesta = input.required<Encuesta>()
}
