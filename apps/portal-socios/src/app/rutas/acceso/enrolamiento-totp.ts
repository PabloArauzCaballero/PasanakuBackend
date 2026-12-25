import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CodigoCopiable } from '@aportaya/ui/codigo-copiable/codigo-copiable'
import { CodigoQR } from '@aportaya/ui/codigo-qr/codigo-qr'
import type { SalidaInicioEnrolamientoTotp } from './dominio/acceso'

/**
 * Paso «autenticador» de la invitación: genera el QR (y la clave para ingresarla a mano). Compuesto en el portal desde
 * átomos de `@aportaya/ui`, con el mismo patrón que `acceso/invitacion` del backoffice (brecha: extraerlo a la ui).
 */
@Component({
  selector: 'ap-enrolamiento-totp',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CodigoCopiable, CodigoQR],
  template: `
    <fieldset>
      <legend>1 · Activá tu aplicación de autenticación</legend>
      @if (!factor()) {
        <p class="texto">Vas a necesitar una aplicación de autenticación (Google Authenticator, Microsoft Authenticator o similar) en tu teléfono.</p>
        <ap-boton variante="secundario" icono="candado" [cargando]="cargando()" (pulsado)="iniciar.emit()">Generar mi código QR</ap-boton>
      } @else {
        <ol class="pasos">
          <li>Abrí tu aplicación y elegí «Escanear código QR».</li>
          <li>Escaneá este código. Si no podés, ingresá la clave de abajo a mano.</li>
        </ol>
        <div class="qr"><ap-codigo-qr [contenido]="factor()!.uriOtpauth" etiqueta="Código QR para registrar tu aplicación de autenticación" /></div>
        <div class="semilla"><span class="rotulo">Clave para ingresar a mano</span><ap-codigo-copiable [valor]="factor()!.semilla" nombre="la clave del autenticador" /></div>
        <ap-alerta tono="aviso">Esta clave se muestra una sola vez. Si la perdés antes de terminar, generá un código nuevo.</ap-alerta>
      }
    </fieldset>
  `,
  styles: `
    fieldset { --boton-texto-ajuste: normal; display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; margin: 0; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface-2); }
    /* Flotada deja de dibujarse sobre el borde: en el teléfono ocupa dos renglones y lo pisaba. */
    legend { float: left; width: 100%; padding: 0; font-weight: 600; color: var(--text); }
    .texto, .pasos { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .pasos { padding-left: var(--s5); display: grid; gap: var(--s1); }
    .qr { display: flex; justify-content: center; }
    .semilla { display: grid; gap: var(--s1); min-width: 0; overflow-wrap: anywhere; }
    .rotulo { font: var(--t-etiqueta); color: var(--text-2); }
  `,
})
export class EnrolamientoTotp {
  readonly factor = input<SalidaInicioEnrolamientoTotp | null>(null)
  readonly cargando = input(false)
  readonly iniciar = output<void>()
}
