import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { EnrolamientoTotp } from '../../acceso/invitacion/enrolamiento-totp'
import type { ErrorDelAutenticador } from './dominio/errores-de-autenticador'
import type { SalidaInicioEnrolamientoTotp } from './dominio/factor-totp'

/**
 * Presentational: the QR of a new TOTP (reusing the invitation's `ap-enrolamiento-totp`) plus the first code that
 * confirms it. Used by the mandatory enrolment after sign-in and by the rotation in «Mi perfil». The host owns the
 * network; this only paints, validates the six digits locally and blocks double submission while `enviando`.
 */
@Component({
  selector: 'ap-alta-de-autenticador',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CampoOTP, EnrolamientoTotp],
  template: `
    <ap-enrolamiento-totp [factor]="factor()" [cargando]="generando()" [error]="errorDelQr()" (iniciar)="generar.emit()" />
    @if (factor()) {
      <form class="confirmar" (submit)="$event.preventDefault(); enviar()" novalidate>
        <span class="rotulo" aria-hidden="true">Escribí el código de 6 dígitos que muestra tu aplicación</span>
        <ap-campo-otp etiqueta="Código de 6 dígitos que muestra tu aplicación" [(valor)]="codigo" [error]="errorDelCodigo()" />
        <ap-boton variante="primario" tipo="submit" icono="candado" [ancho]="true" [cargando]="enviando()" [deshabilitado]="enviando()">{{ textoConfirmar() }}</ap-boton>
      </form>
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s4); min-width: 0; }
    .confirmar { display: grid; gap: var(--s3); }
    .rotulo { font-weight: 600; color: var(--text-2); }
  `,
})
export class AltaDeAutenticador {
  readonly factor = input<SalidaInicioEnrolamientoTotp | null>(null)
  readonly generando = input(false)
  readonly enviando = input(false)
  readonly error = input<ErrorDelAutenticador | null>(null)
  readonly textoConfirmar = input('Activar mi autenticador')
  readonly generar = output<void>()
  readonly confirmar = output<string>()

  protected readonly codigo = signal('')
  private readonly local = signal<string | undefined>(undefined)
  protected readonly errorDelCodigo = computed(() => this.local() ?? (this.error()?.campo === 'codigo' ? this.error()!.mensaje : undefined))
  protected readonly errorDelQr = computed(() => {
    const e = this.error()
    return e && e.campo !== 'codigo' ? e.mensaje : undefined
  })

  protected enviar(): void {
    if (this.enviando()) return
    if (!/^\d{6}$/.test(this.codigo())) {
      this.local.set('El código tiene 6 dígitos: completalo para seguir.')
      return
    }
    this.local.set(undefined)
    this.confirmar.emit(this.codigo())
  }

  /** After a wrong code the next one is a different number: the field is emptied, the error stays visible. */
  limpiarCodigo(): void {
    this.codigo.set('')
  }
}
