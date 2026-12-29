import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { crearResolucionDeCuenta, textosDeCuentas, type CuentaDeProveedor } from '../dominio/cu102-cuentas'
import { crearFormulario } from './formulario'

/** CU-102 · Confirmar la cuenta de un proveedor: quien confirma la reescribe entera y el servicio la compara. */
@Component({
  selector: 'ap-confirmar-cuenta-de-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="'Confirmar la cuenta ' + cuenta().numeroEnmascarado" textoDeConfirmar="Confirmar la cuenta" [cargando]="f.enviando()" [abierto]="true" [hayCambiosSinGuardar]="numero().trim() !== ''" (abiertoChange)="cerrar($event)" (confirmar)="enviar()" (cancelar)="cerrar(false)">
      <p>{{ t.antesDeConfirmar }}</p>
      <ap-error-de-envio [error]="f.errorDeEnvio()" />
      <ap-campo etiqueta="Número de cuenta completo" [valor]="numero()" (valorChange)="escribir($event)" [error]="f.errores()['numero']" ayuda="Escribilo como te lo dio el proveedor. No lo copies de la pantalla." />
    </ap-dialogo>
  `,
  styles: `p { margin: 0 0 var(--s3); }`,
})
export class ConfirmarCuentaDeProveedor {
  protected readonly t = textosDeCuentas
  readonly terceroId = input.required<string>()
  readonly cuenta = input.required<CuentaDeProveedor>()
  /** Solo tras el 2xx del servidor. */
  readonly confirmada = output<void>()
  readonly cerrado = output<void>()
  protected readonly numero = signal('')
  /** Los espacios y guiones no son parte del número, como al proponerlo. */
  private readonly digitos = computed(() => this.numero().replace(/[\s-]/g, ''))
  private readonly resolver = crearResolucionDeCuenta()
  protected readonly f = crearFormulario(() => (/^\d{6,20}$/.test(this.digitos()) ? {} : { numero: 'El número de cuenta lleva entre 6 y 20 números.' }))

  protected escribir(valor: string): void {
    this.numero.set(valor)
    this.f.corregido('numero')
  }

  protected cerrar(abierto: boolean): void {
    if (!abierto && !this.f.enviando()) this.cerrado.emit()
  }

  protected enviar(): void {
    this.f.enviar(
      () => this.resolver(this.terceroId(), this.cuenta().cuentaId, 'CONFIRMADA', this.digitos()),
      () => this.confirmada.emit(),
    )
  }
}
