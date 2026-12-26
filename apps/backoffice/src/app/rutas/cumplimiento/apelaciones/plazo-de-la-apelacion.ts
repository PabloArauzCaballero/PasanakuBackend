import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { diasHasta } from './dominio/apelaciones'
import { textosApelaciones } from './textos'

const T = textosApelaciones.lista

/** El plazo para responder: la fecha y, con palabras, cuánto queda o que ya venció (regla 95.4.6: no solo color). */
@Component({
  selector: 'ap-plazo-de-la-apelacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado],
  template: `{{ fecha() }} @if (dias() === null) { <ap-chip-estado tono="error">{{ vencida }}</ap-chip-estado> } @else { · {{ quedan() }} }`,
})
export class PlazoDeLaApelacion {
  readonly plazo = input.required<string>()
  protected readonly vencida = T.vencida
  protected readonly fecha = computed(() => formatearFecha(this.plazo(), false))
  protected readonly dias = computed(() => diasHasta(this.plazo(), Date.now()))
  protected readonly quedan = computed(() => T.quedan(this.dias() ?? 0))
}
