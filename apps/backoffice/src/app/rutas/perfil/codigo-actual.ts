import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { pareceCodigoDeRespaldo } from '../ingreso/dominio/pasos-de-ingreso'

/**
 * Presentational step-up of the rotation: the code of the authenticator in use today. Validates the six digits
 * locally, shows the server error bound to the field and blocks double submission while `enviando`.
 */
@Component({
  selector: 'ap-codigo-actual',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, CampoOTP],
  template: `
    <form (submit)="$event.preventDefault(); enviar()" novalidate>
      <p class="texto">{{ texto() }}</p>
      @if (conRespaldo()) {
        <ap-campo etiqueta="Código de respaldo" autocompletar="off" marcador="XXXX-XXXX-XXXX-XXXX-XXXX-XXXX" ayuda="Se gasta al usarlo." [(valor)]="codigo" [error]="errorDelCampo()" />
      } @else {
        <ap-campo-otp etiqueta="Código de 6 dígitos de tu autenticador actual" [(valor)]="codigo" [error]="errorDelCampo()" />
      }
      @if (admiteRespaldo()) {
        <ap-boton variante="enlace" [deshabilitado]="enviando()" (pulsado)="alternar()">{{ conRespaldo() ? 'Usar el código de mi aplicación' : 'Usar un código de respaldo' }}</ap-boton>
      }
      <ap-boton variante="primario" tipo="submit" icono="llave" [cargando]="enviando()" [deshabilitado]="enviando()">{{ accion() }}</ap-boton>
    </form>
  `,
  styles: `
    form { display: grid; gap: var(--s3); }
    .texto { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class CodigoActual {
  readonly enviando = input(false)
  readonly error = input<string | undefined>(undefined)
  readonly texto = input('Para cambiarlo, primero confirmá que sos vos con el código que muestra hoy tu aplicación de autenticación.')
  readonly accion = input('Cambiar de autenticador')
  /** CU-195: cambiar de autenticador admite un código de respaldo; pedir códigos nuevos, no. */
  readonly admiteRespaldo = input(false)
  readonly continuar = output<string>()
  protected readonly conRespaldo = signal(false)

  protected readonly codigo = signal('')
  private readonly local = signal<string | undefined>(undefined)
  protected readonly errorDelCampo = computed(() => this.local() ?? this.error())

  protected enviar(): void {
    if (this.enviando()) return
    const completo = this.conRespaldo() ? pareceCodigoDeRespaldo(this.codigo()) : /^\d{6}$/.test(this.codigo())
    if (!completo) {
      this.local.set(this.conRespaldo() ? 'Ese código está incompleto: tiene 24 letras y números.' : 'El código tiene 6 dígitos: completalo para seguir.')
      return
    }
    this.local.set(undefined)
    this.continuar.emit(this.codigo().trim())
  }

  protected alternar(): void {
    this.conRespaldo.update((v) => !v)
    this.local.set(undefined)
    this.codigo.set('')
  }

  limpiar(): void {
    this.codigo.set('')
  }
}
