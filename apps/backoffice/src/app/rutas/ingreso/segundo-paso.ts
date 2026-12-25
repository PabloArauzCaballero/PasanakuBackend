import { ChangeDetectionStrategy, Component, computed, input, model, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import type { ModoDeSegundoPaso } from './dominio/pasos-de-ingreso'

/**
 * CU-04 · Los campos del segundo paso del ingreso, según lo que pidió el servidor. Presentacional: los valores y los
 * errores son de la pantalla. El código de respaldo (CU-195) solo se ofrece donde va el del autenticador.
 */
@Component({
  selector: 'ap-segundo-paso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, CampoOTP],
  template: `
    @if (modo() === 'triple') {
      <p>Código del correo</p>
      <ap-campo-otp etiqueta="Código del correo" [(valor)]="codigoCorreo" [error]="errorCorreo()" />
      @if (!conRespaldo()) { <p>Código del autenticador</p> }
    }
    @if (conRespaldo()) {
      <ap-campo etiqueta="Código de respaldo" autocompletar="off" marcador="XXXX-XXXX-XXXX-XXXX-XXXX-XXXX" ayuda="Uno de los que guardaste al activar tu autenticador. Cada uno sirve una sola vez." [(valor)]="codigo" [error]="errorCodigo()" />
    } @else {
      <ap-campo-otp [etiqueta]="llevaTotp() ? 'Código del autenticador' : 'Código del correo'" [(valor)]="codigo" [error]="errorCodigo()" (completado)="completado.emit()" />
    }
    @if (llevaTotp()) {
      <ap-boton variante="enlace" [deshabilitado]="enviando()" (pulsado)="alternar.emit()">{{ conRespaldo() ? 'Usar el código de mi aplicación' : 'Usar un código de respaldo' }}</ap-boton>
    }
    @if (modo() !== 'totp') {
      <ap-boton variante="enlace" [deshabilitado]="enviando()" (pulsado)="reenviar.emit()">Enviar otro código por correo</ap-boton>
    }
  `,
  styles: `:host { display: grid; gap: var(--s4); min-width: 0; } p { margin: 0; }`,
})
export class SegundoPaso {
  readonly modo = input.required<ModoDeSegundoPaso>()
  readonly conRespaldo = input(false)
  readonly enviando = input(false)
  readonly errorCodigo = input<string>()
  readonly errorCorreo = input<string>()
  readonly codigo = model('')
  readonly codigoCorreo = model('')
  readonly completado = output<void>()
  readonly alternar = output<void>()
  readonly reenviar = output<void>()
  protected readonly llevaTotp = computed(() => this.modo() === 'totp' || this.modo() === 'triple')
}
