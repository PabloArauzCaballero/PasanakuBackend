import { ChangeDetectionStrategy, Component, computed, input, output, signal, type OnInit } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { aCadenaDelContrato, CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Monto } from '@aportaya/ui/monto/monto'
import { crearNuevaFactura, vacios } from '../dominio/cu102-altas'
import { montoSupera, type OrdenDeCompra } from '../dominio/cu102-compras'
import { textosContabilidad } from '../textos'
import { crearBorrador } from './borrador-de-factura'
import { ElegirGasto } from './elegir-gasto'
import { crearFormulario } from './formulario'

/** CU-103 · Cargar la factura de una orden aprobada. Muestra cuánto queda por facturar; el servidor lo vuelve a comprobar. */
@Component({
  selector: 'ap-nueva-factura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, CampoMonto, Dialogo, ElegirGasto, ErrorDeEnvio, Monto],
  template: `
    <ap-dialogo [titulo]="'Cargar factura · orden ' + orden().numero" textoDeConfirmar="Cargar la factura" [cargando]="f.enviando()" [abierto]="true" [hayCambiosSinGuardar]="sucio() && !borrador.aSalvo()" (abiertoChange)="cerrar($event)" (confirmar)="enviar()" (cancelar)="cerrar(false)">
      <p>{{ t.explicacionFactura(orden().terceroRazonSocial) }}</p>
      @if (orden().porFacturar; as queda) {
        <p class="queda">Queda por facturar: <ap-monto [monto]="queda.monto" [moneda]="queda.moneda" etiqueta="Queda por facturar" /></p>
      }
      @if (borrador.recuperado()) {
        <p class="queda" role="status">{{ t.borradorRecuperado }} <ap-boton variante="fantasma" tamano="sm" (pulsado)="borrador.vaciar()">{{ t.empezarDeCero }}</ap-boton></p>
      } @else if (sucio() && borrador.aSalvo()) {
        <p>{{ t.borradorGuardado }}</p>
      }
      <ap-error-de-envio [error]="f.errorDeEnvio()" />
      <div class="campos">
        <ap-campo etiqueta="Número de la factura" [valor]="numero()" (valorChange)="numero.set($event); f.corregido('numero')" [error]="f.errores()['numero']" ayuda="Tal como figura en la factura." />
        <ap-campo etiqueta="Fecha de emisión" tipo="date" [valor]="emision()" (valorChange)="emision.set($event); f.corregido('emision')" [error]="f.errores()['emision']" />
        <ap-campo etiqueta="Fecha de vencimiento" tipo="date" [(valor)]="vencimiento" [error]="f.errores()['vencimiento']" />
        <ap-campo-monto etiqueta="Monto de la factura" [valor]="monto()" (valorChange)="monto.set($event); f.corregido('monto')" [error]="f.errores()['monto']" />
        <ap-campo-monto etiqueta="IVA que dice la factura (opcional)" [valor]="iva()" (valorChange)="iva.set($event); f.corregido('iva')" [error]="f.errores()['iva']" />
        <ap-elegir-gasto [conCuenta]="true" [centroDeLaOrden]="orden().centroCostoNombre" [(centro)]="centro" [(cuenta)]="cuenta" />
      </div>
    </ap-dialogo>
  `,
  styles: `
    .campos { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); margin-top: var(--s3); }
    .queda { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
  `,
})
export class NuevaFactura implements OnInit {
  protected readonly t = textosContabilidad.altas
  readonly orden = input.required<OrdenDeCompra>()
  /** El número de la factura cargada, solo tras el 2xx del servidor. */
  readonly cargada = output<string>()
  readonly cerrada = output<void>()
  protected readonly numero = signal('')
  protected readonly emision = signal('')
  protected readonly vencimiento = signal('')
  protected readonly monto = signal('')
  protected readonly iva = signal('')
  protected readonly centro = signal('')
  protected readonly cuenta = signal('')
  private readonly montoDelContrato = computed(() => aCadenaDelContrato(this.monto()))
  protected readonly sucio = computed(() => [this.numero(), this.emision(), this.vencimiento(), this.monto(), this.iva(), this.centro(), this.cuenta()].some((v) => v.trim() !== ''))
  private readonly ivaDelContrato = computed(() => aCadenaDelContrato(this.iva()))
  private readonly cargar = crearNuevaFactura()
  protected readonly f = crearFormulario(() => {
    const monto = this.montoDelContrato()
    const iva = this.ivaDelContrato()
    const queda = this.orden().porFacturar?.monto
    return {
      ...vacios(
        { numero: this.numero(), emision: this.emision(), vencimiento: this.vencimiento() },
        { numero: 'Escribí el número de la factura.', emision: 'Elegí la fecha de emisión.', vencimiento: 'Elegí la fecha de vencimiento.' },
      ),
      ...(this.numero().trim().length > 30 ? { numero: 'El número va en hasta 30 caracteres.' } : {}),
      ...(this.emision() && this.vencimiento() && this.vencimiento() < this.emision() ? { vencimiento: 'No puede vencer antes de la emisión.' } : {}),
      ...(!monto || /^[0.]+$/.test(monto) ? { monto: 'Escribí un monto mayor que cero, como 1.240,00.' } : queda && montoSupera(monto, queda) ? { monto: 'Supera lo que queda por facturar de la orden.' } : {}),
      ...(this.iva().trim() && (!iva || (monto && !montoSupera(monto, iva))) ? { iva: 'Copialo de la factura: es menor que el total, como 161,20.' } : {}),
    }
  })

  protected readonly borrador = crearBorrador(() => `factura:${this.orden().ordenCompraId}`, {
    numero: this.numero, emision: this.emision, vencimiento: this.vencimiento, monto: this.monto, iva: this.iva, centro: this.centro, cuenta: this.cuenta,
  })

  ngOnInit(): void {
    void this.borrador.recuperar()
  }

  protected cerrar(abierto: boolean): void {
    if (!abierto && !this.f.enviando()) this.cerrada.emit()
  }

  protected enviar(): void {
    const { terceroComercialId, ordenCompraId } = this.orden()
    const centroCostoId = this.orden().centroCostoId || this.centro()
    const cuentaGastoId = this.cuenta()
    const ivaDeclarado = this.ivaDelContrato()
    const numeroFactura = this.numero().trim()
    this.f.enviar(
      () => this.cargar({ terceroComercialId, ordenCompraId, ...(centroCostoId ? { centroCostoId } : {}), ...(cuentaGastoId ? { cuentaGastoId } : {}), ...(ivaDeclarado ? { ivaDeclarado } : {}), numeroFactura, fechaEmision: this.emision(), fechaVencimiento: this.vencimiento(), monto: this.montoDelContrato()! }),
      () => {
        void this.borrador.terminar()
        this.cargada.emit(numeroFactura)
      },
    )
  }
}
