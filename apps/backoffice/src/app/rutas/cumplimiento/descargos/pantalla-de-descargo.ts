import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { crearTramiteDeDescargo, sePuedeResolver } from './dominio/descargos'
import { FichaDelExpediente } from './ficha-del-expediente'
import { FormularioDeResolucion } from './formulario-de-resolucion'
import { MarcoDelExpediente } from './marco-del-expediente'
import { textosDescargos } from './textos'

/**
 * P-12 · el expediente de un descargo con su argumento y su evidencia, y debajo la resolución. Resolver sin leer decide a
 * ciegas (regla 91.4): el formulario solo se ofrece cuando el expediente cargó y su descargo sigue sin resolver.
 * Los estados de la lectura los resuelve `ap-marco-del-expediente`; el vacío (sin descargo) orienta a volver.
 */
@Component({
  selector: 'ap-pantalla-de-descargo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, EstadoVacio, FichaDelExpediente, FormularioDeResolucion, MarcoDelExpediente],
  template: `
    <ap-marco-del-expediente #marco [expedienteId]="expedienteId()" lista="/cumplimiento/descargos" [proposito]="proposito" [textos]="t">
      <ng-template let-expediente>
        <ap-ficha-del-expediente [expediente]="expediente" />
        @if (expediente.descargo === null) {
          <ap-estado-vacio [titulo]="t.sinDescargo" explicacion="La persona todavía no presentó su descargo. Mientras corra el plazo no se puede resolver; el plazo restante figura en el expediente." />
        } @else if (resoluble(expediente.descargo.estado)) {
          <ap-formulario-de-resolucion [expedienteId]="expedienteId()" [tramite]="tramite" (resuelto)="marco.decidido($event)" />
        } @else {
          <ap-alerta tono="info">{{ t.yaResuelto }}</ap-alerta>
        }
      </ng-template>
    </ap-marco-del-expediente>
  `,
})
export class PantallaDeDescargo {
  readonly expedienteId = input.required<string>()
  protected readonly t = textosDescargos.detalle
  protected readonly proposito = textosDescargos.lista.proposito
  protected readonly tramite = crearTramiteDeDescargo()
  protected readonly resoluble = sePuedeResolver
}
