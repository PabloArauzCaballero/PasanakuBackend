import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'

/**
 * Presentational step-up of the rotation: the code of the authenticator in use today. Validates the six digits
 * locally, shows the server error bound to the field and blocks double submission while `enviando`.
 */
@Component({
  selector: 'ap-codigo-actual',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CampoOTP],
  template: `
    <form (submit)="$event.preventDefault(); enviar()" novalidate>
      <p class="texto">{{ texto() }}</p>
      <ap-campo-otp etiqueta="Código de 6 dígitos de tu autenticador actual" [(valor)]="codigo" [error]="errorDelCampo()" />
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
  readonly continuar = output<string>()

  protected readonly codigo = signal('')
  private readonly local = signal<string | undefined>(undefined)
  protected readonly errorDelCampo = computed(() => this.local() ?? this.error())

  protected enviar(): void {
    if (this.enviando()) return
    if (!/^\d{6}$/.test(this.codigo())) {
      this.local.set('El código tiene 6 dígitos: completalo para seguir.')
      return
    }
    this.local.set(undefined)
    this.continuar.emit(this.codigo())
  }

  limpiar(): void {
    this.codigo.set('')
  }
}
