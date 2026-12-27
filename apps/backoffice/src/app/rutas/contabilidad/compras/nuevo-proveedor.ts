import { ChangeDetectionStrategy, Component, computed, output, signal } from '@angular/core'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { crearAltaDeProveedor, vacios, type SalidaDeAlta } from '../dominio/cu102-altas'
import { textosContabilidad } from '../textos'
import { crearFormulario } from './formulario'

const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** CU-102 · Dar de alta un proveedor. Un documento es un solo proveedor: si ya estaba, el servidor devuelve ese y se dice. */
@Component({
  selector: 'ap-nuevo-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo titulo="Nuevo proveedor" textoDeConfirmar="Dar de alta" [cargando]="f.enviando()" [abierto]="true" [hayCambiosSinGuardar]="sucio()" (abiertoChange)="cerrar($event)" (confirmar)="enviar()" (cancelar)="cerrar(false)">
      <p>{{ t.explicacionProveedor }}</p>
      <ap-error-de-envio [error]="f.errorDeEnvio()" />
      <ap-campo etiqueta="Nombre o razón social" [(valor)]="razonSocial" [error]="f.errores()['razonSocial']" />
      <ap-campo etiqueta="NIT o documento" [valor]="documento()" (valorChange)="documento.set($event); f.corregido('documento')" [error]="f.errores()['documento']" ayuda="Tal como figura en su factura." />
      <ap-campo etiqueta="Correo (opcional)" tipo="email" [(valor)]="correo" [error]="f.errores()['correo']" />
    </ap-dialogo>
  `,
  styles: `ap-campo { display: block; margin-top: var(--s3); }`,
})
export class NuevoProveedor {
  protected readonly t = textosContabilidad.altas
  /** Solo tras el 2xx del servidor. */
  readonly creado = output<SalidaDeAlta>()
  readonly cerrado = output<void>()
  protected readonly razonSocial = signal('')
  protected readonly documento = signal('')
  protected readonly correo = signal('')
  protected readonly sucio = computed(() => [this.razonSocial(), this.documento(), this.correo()].some((v) => v.trim() !== ''))
  private readonly alta = crearAltaDeProveedor()
  protected readonly f = crearFormulario(() => ({
    ...vacios({ razonSocial: this.razonSocial(), documento: this.documento() }, { razonSocial: 'Escribí el nombre del proveedor.', documento: 'Escribí su NIT o documento.' }),
    ...(this.razonSocial().trim().length > 150 ? { razonSocial: 'El nombre va en hasta 150 letras.' } : {}),
    ...(this.documento().trim().length > 30 ? { documento: 'El documento va en hasta 30 caracteres.' } : {}),
    ...(this.correo().trim() && !CORREO.test(this.correo().trim()) ? { correo: 'Revisá el correo: le falta algo.' } : {}),
  }))

  protected cerrar(abierto: boolean): void {
    if (!abierto && !this.f.enviando()) this.cerrado.emit()
  }

  protected enviar(): void {
    const email = this.correo().trim()
    this.f.enviar(
      () => this.alta({ razonSocial: this.razonSocial().trim(), numeroDocumento: this.documento().trim(), ...(email ? { email } : {}) }),
      (salida) => this.creado.emit(salida),
    )
  }
}
