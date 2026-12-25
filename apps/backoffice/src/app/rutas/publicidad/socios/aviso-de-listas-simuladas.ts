import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import type { ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

/** CU-143 · Cartel que acompaña al resultado del control en listas cuando se hizo contra registros inventados (TEST). */
@Component({
  selector: 'ap-aviso-de-listas-simuladas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta],
  template: `
    @if (expediente().listasSimuladas) { <ap-alerta tono="aviso" [titulo]="t.titulo">{{ t.detalle }}</ap-alerta> }
  `,
  styles: `:host { display: block; width: 100%; } :host:empty { display: none; }`,
})
export class AvisoDeListasSimuladas {
  readonly expediente = input.required<Pick<ExpedienteDeSocio, 'listasSimuladas'>>()
  protected readonly t = textosSocios.listasSimuladas
}
