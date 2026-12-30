import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { aCadenaDelContrato, CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Monto } from '@aportaya/ui/monto/monto'
import { crearPagoDeFactura, pagoExcedeElSaldo, type FacturaDeProveedor, type FormaDePago } from '../dominio/cu103-facturas'
import { textosContabilidad } from '../textos'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'

/**
 * `FichaFactura` de CU-103: el paso de Tesorería. Confirma el pago con el número de la
 * factura delante, porque el pago es append-only —corregirlo exige un movimiento
 * inverso, no un `UPDATE`— y porque `Dialogo` es el patrón de doble confirmación del
 * backoffice.
 *
 * El monto no puede exceder el saldo pendiente (`AP-CU103-04`): la ficha lo bloquea
 * antes de pedirlo. El importe se escribe con `CampoMonto` y se muestra con `Monto`:
 * este archivo no formatea dinero.
 */
@Component({
  selector: 'ap-ficha-de-factura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, ErrorDeEnvio, Campo, CampoMonto, Dialogo, GrupoRadio, Monto],
  template: `
    <ap-dialogo
      [titulo]="t.pagar + ' · ' + factura().numeroFactura"
      [textoDeConfirmar]="t.pagar + ' de ' + factura().numeroFactura"
      [cargando]="enviando()"
      [abierto]="abierto()"
      [hayCambiosSinGuardar]="hayCambiosSinGuardar()"
      (abiertoChange)="cambiarApertura($event)"
      (confirmar)="confirmar()"
      (cancelar)="cambiarApertura(false)"
    >
      @if (factura().pagoPorReemplazar) {
        <ap-alerta tono="aviso" titulo="Este pago corrige al que se anuló">El dinero ya salió: no lo transfieras de nuevo. Cargalo con los datos correctos; puede llevar el mismo comprobante. Si querés registrar otro pago, primero corregí este.</ap-alerta>
      } @else {
        <p>{{ t.confirmarPago(factura().numeroFactura) }}</p>
      }
      <p class="saldo">
        {{ t.saldoPendiente }}:
        <ap-monto [monto]="factura().saldoPendiente.monto" [moneda]="factura().saldoPendiente.moneda" [etiqueta]="t.saldoPendiente" />
      </p>
      @if (entidadCambioConBorradorSucio()) {
        <p class="aviso-entidad" role="alert">Esta factura cambió mientras editabas. Tu borrador no se perdió, pero no se puede guardar contra los datos anteriores: cerrá y volvé a abrir para continuar.</p>
      }
      <ap-error-de-envio [error]="errorDeEnvio()" />
      <ap-campo-monto [etiqueta]="'Monto a pagar'" [(valor)]="monto" [error]="errorDeMonto()" />
      <ap-grupo-radio nombre="forma-de-pago" etiqueta="Forma de pago" [opciones]="formas" [(elegido)]="forma" />
      <ap-campo [etiqueta]="etiquetaDelComprobante()" [(valor)]="comprobante" [error]="errorDeComprobante()" ayuda="Está en el comprobante del banco. Cada número respalda un solo pago." />
    </ap-dialogo>
  `,
  styles: `
    .saldo { display: flex; align-items: center; gap: var(--s2); color: var(--text-2); }
    .aviso-entidad { color: var(--text); background: var(--surface-2); padding: var(--s3); border-radius: var(--r-md); }
  `,
})
export class FichaDeFactura {
  protected readonly t = textosContabilidad.compras
  readonly factura = input.required<FacturaDeProveedor>()
  readonly cerrada = output<void>()
  /** Solo tras el 2xx del servidor: quien aloja la ficha recarga la lista y lo dice. */
  readonly pagada = output<void>()
  protected readonly abierto = signal(true)
  protected readonly enviando = signal(false)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  protected readonly monto = signal('')
  /** Lo escrito («1.240,50») pasado a la cadena del contrato («1240.50»); `null` si no es un monto válido. */
  protected readonly montoDelContrato = computed(() => aCadenaDelContrato(this.monto()))
  protected readonly forma = signal<string>('TRANSFERENCIA')
  protected readonly formas = [
    { valor: 'TRANSFERENCIA', texto: 'Transferencia' },
    { valor: 'CHEQUE', texto: 'Cheque' },
  ]
  protected readonly comprobante = signal('')
  protected readonly etiquetaDelComprobante = computed(() => (this.forma() === 'CHEQUE' ? 'Número del cheque' : 'Número de la transferencia'))
  private readonly intentado = signal(false)
  private readonly faltaElComprobante = computed(() => !/[\p{L}\p{N}]/u.test(this.comprobante()))
  protected readonly errorDeComprobante = computed(() => {
    if (this.comprobante().trim().length > 40) return 'El número no puede tener más de 40 caracteres.'
    return this.intentado() && this.faltaElComprobante() ? 'Escribí el número: sin él, el pago no se registra.' : undefined
  })
  private readonly enviarPago = crearPagoDeFactura()
  private readonly valorInicialDeForma = 'TRANSFERENCIA'

  protected readonly errorDeMonto = computed(() => {
    const monto = this.montoDelContrato()
    if (!monto || /^[0.]+$/.test(monto)) return this.intentado() ? 'Escribí un monto mayor que cero, como 1.240,00.' : undefined
    return pagoExcedeElSaldo(this.factura(), monto) ? 'El pago no puede exceder el saldo pendiente de la factura.' : undefined
  })

  /** Ver el mismo comentario en `ficha-de-cobro.ts`: candidato mínimo sin un `dirty` propio de campo. */
  protected readonly hayCambiosSinGuardar = computed(() => this.monto() !== '' || this.comprobante() !== '' || this.forma() !== this.valorInicialDeForma)

  // Q-L1 (rama conservadora, sin decisión de producto): ídem `ficha-de-cobro.ts`.
  private readonly facturaAlAbrir = signal<FacturaDeProveedor | undefined>(undefined)
  protected readonly entidadCambioConBorradorSucio = signal(false)

  constructor() {
    effect(() => {
      const actual = this.factura()
      const inicial = this.facturaAlAbrir()
      if (inicial === undefined) {
        this.facturaAlAbrir.set(actual)
        return
      }
      if (actual.facturaProveedorId !== inicial.facturaProveedorId && this.hayCambiosSinGuardar()) {
        this.entidadCambioConBorradorSucio.set(true)
      }
    })
  }

  protected cambiarApertura(abierto: boolean): void {
    this.abierto.set(abierto)
    if (!abierto) this.cerrada.emit()
  }

  protected confirmar(): void {
    this.intentado.set(true)
    if (this.enviando() || this.entidadCambioConBorradorSucio() || this.errorDeMonto() || !this.montoDelContrato()) return
    if (this.faltaElComprobante() || this.errorDeComprobante()) return
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    this.enviarPago(this.factura().facturaProveedorId, {
      monto: this.montoDelContrato()!,
      moneda: this.factura().saldoPendiente.moneda,
      formaPago: this.forma() as FormaDePago,
      numeroComprobante: this.comprobante().trim(),
      ...(this.factura().pagoPorReemplazar ? { corrigeAlAnulado: true as const } : {}),
    }).subscribe({
      next: () => {
        this.enviando.set(false)
        this.pagada.emit()
        this.cambiarApertura(false)
      },
      error: (e: ErrorTraducido) => {
        this.errorDeEnvio.set(e)
        this.enviando.set(false)
      },
    })
  }
}
