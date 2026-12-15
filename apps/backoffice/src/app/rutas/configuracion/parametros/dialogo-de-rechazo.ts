import { ChangeDetectionStrategy, Component, input, model, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import type { VersionDeParametro } from '../dominio/cu132-parametros'
import { textosCuatroOjos } from './textos-cuatro-ojos'

/**
 * L10 · El rechazo con motivo. Hereda del diálogo de la casa el foco atrapado, `Escape` y la vuelta del foco
 * (regla 95.4.2). El motivo vive acá mientras el diálogo está abierto: un fallo de red no lo borra (regla 95.3.3).
 */
@Component({
  selector: 'ap-dialogo-de-rechazo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo],
  template: `
    <ap-dialogo [titulo]="t.titulo" [textoDeConfirmar]="t.confirmar" [destructivo]="true" [cargando]="cargando()" [confirmarDeshabilitado]="cargando()" [(abierto)]="abierto" (confirmar)="confirmar.emit(motivo())" (cancelar)="cancelar.emit()">
      <div class="cuerpo">
        <p>{{ t.descripcion(version().codigo, version().valor, version().moneda ?? null) }}</p>
        @if (errorGeneral()) { <ap-alerta tono="error" role="alert">{{ errorGeneral() }}</ap-alerta> }
        <ap-area-de-texto [etiqueta]="t.etiqueta" [ayuda]="t.ayuda" [maximo]="500" [error]="errorDeCampo()" [deshabilitado]="cargando()" [(valor)]="motivo" />
      </div>
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; gap: var(--s3); }
    p { margin: 0; overflow-wrap: anywhere; }
  `,
})
export class DialogoDeRechazo {
  protected readonly t = textosCuatroOjos.rechazoDialogo
  readonly version = input.required<VersionDeParametro>()
  readonly cargando = input(false)
  readonly errorDeCampo = input('')
  readonly errorGeneral = input('')
  readonly abierto = model(false)
  readonly confirmar = output<string>()
  readonly cancelar = output<void>()
  protected readonly motivo = signal('')
}
