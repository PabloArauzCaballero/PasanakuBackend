import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { FichaDelExpediente } from './ficha-del-expediente'
import { MarcoDelExpediente } from './marco-del-expediente'
import { PanelDeAnulacion } from './panel-de-anulacion'
import { textosAnulacion } from './textos-anulacion'

/** R-GAR-32 · el expediente leído y, debajo, su anulación: no se decide sin leer (regla 91.4). */
@Component({
  selector: 'ap-pantalla-de-anulacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [FichaDelExpediente, MarcoDelExpediente, PanelDeAnulacion],
  template: `
    <ap-marco-del-expediente #marco [expedienteId]="expedienteId()" lista="/cumplimiento/descargos/anulaciones" [proposito]="t.proposito" [textos]="t">
      <ng-template let-expediente>
        <ap-ficha-del-expediente [expediente]="expediente" />
        <ap-panel-de-anulacion [expedienteId]="expedienteId()" [monto]="expediente.montoInvolucrado" (decidido)="marco.decidido($event)" />
      </ng-template>
    </ap-marco-del-expediente>
  `,
})
export class PantallaDeAnulacion {
  readonly expedienteId = input.required<string>()
  protected readonly t = textosAnulacion
}
