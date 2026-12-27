import { ChangeDetectionStrategy, Component, computed, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { aCadenaDelContrato, CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { crearNuevaOrden, vacios } from '../dominio/cu102-altas'
import { textosContabilidad } from '../textos'
import { ElegirGasto } from './elegir-gasto'
import { ElegirProveedor } from './elegir-proveedor'
import { crearFormulario } from './formulario'

/** CU-102 · Nueva orden de compra. Nace en borrador: la aprueba otra persona. */
@Component({
  selector: 'ap-nueva-orden',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, CampoMonto, Dialogo, ElegirGasto, ElegirProveedor, ErrorDeEnvio],
  template: `
    <ap-dialogo titulo="Nueva orden de compra" textoDeConfirmar="Crear la orden" [cargando]="f.enviando()" [abierto]="true" [hayCambiosSinGuardar]="sucio()" (abiertoChange)="cerrar($event)" (confirmar)="enviar()" (cancelar)="cerrar(false)">
      <p>{{ t.explicacionOrden }}</p>
      <ap-error-de-envio [error]="f.errorDeEnvio()" />
      <div class="campos">
        <ap-elegir-proveedor [valor]="proveedor()" (valorChange)="proveedor.set($event); f.corregido('proveedor')" [error]="f.errores()['proveedor']" />
        <ap-campo etiqueta="Número de la orden" [valor]="numero()" (valorChange)="numero.set($event); f.corregido('numero')" [error]="f.errores()['numero']" />
        <ap-area-de-texto etiqueta="Qué se compra" [(valor)]="descripcion" [error]="f.errores()['descripcion']" [maximo]="300" />
        <ap-campo-monto etiqueta="Monto total" [valor]="monto()" (valorChange)="monto.set($event); f.corregido('monto')" [error]="f.errores()['monto']" />
        <ap-elegir-gasto [(centro)]="centro" />
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); margin-top: var(--s3); }`,
})
export class NuevaOrden {
  protected readonly t = textosContabilidad.altas
  /** El número de la orden creada, solo tras el 2xx del servidor. */
  readonly creada = output<string>()
  readonly cerrada = output<void>()
  protected readonly proveedor = signal('')
  protected readonly numero = signal('')
  protected readonly descripcion = signal('')
  protected readonly monto = signal('')
  protected readonly centro = signal('')
  private readonly montoDelContrato = computed(() => aCadenaDelContrato(this.monto()))
  protected readonly sucio = computed(() => [this.proveedor(), this.numero(), this.descripcion(), this.monto(), this.centro()].some((v) => v.trim() !== ''))
  private readonly crear = crearNuevaOrden()
  protected readonly f = crearFormulario(() => ({
    ...vacios(
      { proveedor: this.proveedor(), numero: this.numero(), descripcion: this.descripcion() },
      { proveedor: 'Elegí a quién se le compra.', numero: 'Escribí el número de la orden.', descripcion: 'Escribí qué se compra.' },
    ),
    ...(this.numero().trim().length > 30 ? { numero: 'El número va en hasta 30 caracteres.' } : {}),
    ...(!this.montoDelContrato() || /^[0.]+$/.test(this.montoDelContrato()!) ? { monto: 'Escribí un monto mayor que cero, como 1.240,00.' } : {}),
  }))

  protected cerrar(abierto: boolean): void {
    if (!abierto && !this.f.enviando()) this.cerrada.emit()
  }

  protected enviar(): void {
    const numero = this.numero().trim()
    this.f.enviar(
      () => this.crear({ terceroComercialId: this.proveedor(), ...(this.centro() ? { centroCostoId: this.centro() } : {}), numero, descripcion: this.descripcion().trim(), monto: this.montoDelContrato()! }),
      () => this.creada.emit(numero),
    )
  }
}
