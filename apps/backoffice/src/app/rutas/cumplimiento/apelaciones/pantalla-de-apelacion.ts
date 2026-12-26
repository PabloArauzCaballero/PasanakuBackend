import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { FichaDelExpediente } from '../descargos/ficha-del-expediente'
import { FormularioDeResolucion } from '../descargos/formulario-de-resolucion'
import { MarcoDelExpediente } from '../descargos/marco-del-expediente'
import { crearTramiteDeApelacion, estaAbierta } from './dominio/apelaciones'
import { PlazoDeLaApelacion } from './plazo-de-la-apelacion'
import { textosApelaciones } from './textos'

/**
 * CU-25 · una apelación: el caso con el descargo y por qué se rechazó, lo que alega la persona y, debajo, la decisión con su
 * motivo. A quien resolvió el descargo se le dice antes de escribir que la decide otra persona (AP-CU25-09) y no se le ofrece
 * el formulario; si el servidor lo rechaza igual, el formulario lo explica. Los estados de la lectura son del marco.
 */
@Component({
  selector: 'ap-pantalla-de-apelacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, EstadoVacio, FichaDelExpediente, FormularioDeResolucion, MarcoDelExpediente, PlazoDeLaApelacion],
  styleUrl: '../descargos/descargos.css',
  template: `
    <ap-marco-del-expediente #marco [expedienteId]="expedienteId()" lista="/cumplimiento/apelaciones" [proposito]="proposito" [textos]="t">
      <ng-template let-expediente>
        <ap-ficha-del-expediente [expediente]="expediente" />
        @if (expediente.apelacion; as a) {
          <section class="tarjeta" aria-labelledby="t-apelacion">
            <h2 id="t-apelacion">{{ t.argumento }}</h2>
            <p class="texto">{{ a.argumento }}</p>
            <p class="aviso">{{ t.campos.presentada }}: {{ fecha(a.presentadaEn) }}</p>
            @if (a.resueltaEn) {
              <p class="aviso">{{ t.campos.resuelta }}: {{ fecha(a.resueltaEn) }}</p>
              <h3>{{ t.campos.motivo }}</h3>
              <p class="texto">{{ a.resolucion }}</p>
            } @else {
              <p class="aviso">{{ t.campos.plazo }}: <ap-plazo-de-la-apelacion [plazo]="a.resolverAntesDe" /></p>
            }
          </section>
          @if (!abierta(a.estado)) {
            <ap-alerta tono="info">{{ t.yaResuelta }}</ap-alerta>
          } @else if (a.impedimento) {
            <ap-alerta tono="aviso">{{ t.impedimentos[a.impedimento] }}</ap-alerta>
          } @else {
            <ap-formulario-de-resolucion [expedienteId]="expedienteId()" [tramite]="tramite" (resuelto)="marco.decidido($event)" />
          }
        } @else {
          <ap-estado-vacio [titulo]="t.sinApelacion" [explicacion]="t.explicacionSinApelacion" />
        }
      </ng-template>
    </ap-marco-del-expediente>
  `,
})
export class PantallaDeApelacion {
  readonly expedienteId = input.required<string>()
  protected readonly t = textosApelaciones.detalle
  protected readonly proposito = textosApelaciones.lista.proposito
  protected readonly tramite = crearTramiteDeApelacion()
  protected readonly abierta = estaAbierta
  protected readonly fecha = (iso: string) => formatearFecha(iso, false)
}
