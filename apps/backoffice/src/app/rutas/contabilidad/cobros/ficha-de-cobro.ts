import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal } from '@angular/core'
import { aCadenaDelContrato, CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Monto } from '@aportaya/ui/monto/monto'
import { cobroExcedeElSaldo, crearCobro, type CuentaPorCobrar, type FormaDeCobro } from '../dominio/cu104-cobros'
import { textosContabilidad } from '../textos'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'

/**
 * CU-104 · El paso de Tesorería sobre una cuenta por cobrar. El excedente no se acredita
 * a ninguna otra cuenta (flujo alternativo de CU-104), así que un cobro mayor al saldo se
 * bloquea acá antes de pedirlo, y el `AP-CU104-02` del backend queda de respaldo.
 */
@Component({
  selector: 'ap-ficha-de-cobro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ErrorDeEnvio, CampoMonto, Dialogo, GrupoRadio, Monto],
  template: `
    <ap-dialogo
      [titulo]="t.cobrar + ' · ' + t.origenes[cuenta().origenTipo]"
      [textoDeConfirmar]="t.cobrar + ' de ' + cuenta().terceroRazonSocial"
      [cargando]="enviando()"
      [abierto]="abierto()"
      [hayCambiosSinGuardar]="hayCambiosSinGuardar()"
      (abiertoChange)="cambiarApertura($event)"
      (confirmar)="confirmar()"
      (cancelar)="cambiarApertura(false)"
    >
      <p>{{ t.confirmarCobro(t.origenes[cuenta().origenTipo]) }}</p>
      <p class="saldo">
        {{ t.saldoPendiente }}:
        <ap-monto [monto]="cuenta().saldoPendiente.monto" [moneda]="cuenta().saldoPendiente.moneda" [etiqueta]="t.saldoPendiente" />
      </p>
      @if (entidadCambioConBorradorSucio()) {
        <p class="aviso-entidad" role="alert">Esta cuenta cambió mientras editabas. Tu borrador no se perdió, pero no se puede guardar contra los datos anteriores: cerrá y volvé a abrir para continuar.</p>
      }
      <ap-error-de-envio [error]="errorDeEnvio()" />
      <ap-campo-monto [etiqueta]="'Monto cobrado'" [(valor)]="monto" [error]="errorDeMonto()" />
      <ap-grupo-radio nombre="forma-de-cobro" etiqueta="Forma de cobro" [opciones]="formas" [(elegido)]="forma" />
    </ap-dialogo>
  `,
  styles: `
    .saldo { display: flex; align-items: center; gap: var(--s2); color: var(--text-2); }
    .aviso-entidad { color: var(--text); background: var(--surface-2); padding: var(--s3); border-radius: var(--r-md); }
  `,
})
export class FichaDeCobro {
  protected readonly t = textosContabilidad.cobros
  readonly cuenta = input.required<CuentaPorCobrar>()
  readonly cerrada = output<void>()
  /** Solo tras el 2xx del servidor: quien aloja la ficha recarga la lista y lo dice. */
  readonly cobrado = output<void>()
  protected readonly abierto = signal(true)
  protected readonly enviando = signal(false)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  protected readonly monto = signal('')
  /** Lo escrito («1.240,50») pasado a la cadena del contrato («1240.50»); `null` si no es un monto válido. */
  protected readonly montoDelContrato = computed(() => aCadenaDelContrato(this.monto()))
  protected readonly forma = signal<string>('TRANSFERENCIA')
  protected readonly formas = [
    { valor: 'TRANSFERENCIA', texto: 'Transferencia' },
    { valor: 'QR', texto: 'QR' },
    { valor: 'TARJETA', texto: 'Tarjeta' },
    { valor: 'EFECTIVO', texto: 'Efectivo' },
  ]
  private readonly enviarCobro = crearCobro()
  private readonly valorInicialDeForma = 'TRANSFERENCIA'

  private readonly intentado = signal(false)
  protected readonly errorDeMonto = computed(() => {
    const monto = this.montoDelContrato()
    if (!monto || /^[0.]+$/.test(monto)) return this.intentado() ? 'Escribí un monto mayor que cero, como 1.240,00.' : undefined
    return cobroExcedeElSaldo(this.cuenta(), monto) ? 'El cobro no puede exceder el saldo pendiente de la cuenta.' : undefined
  })

  /**
   * `Dialogo` no conoce el dominio: le pasamos ya calculado si hay algo sin guardar.
   * Sin un campo `dirty` propio en `CampoMonto`/`GrupoRadio` (no se leyeron en detalle,
   * H4.S1 §3), el candidato mínimo y honesto es comparar contra los valores iniciales.
   */
  protected readonly hayCambiosSinGuardar = computed(() => this.monto() !== '' || this.forma() !== this.valorInicialDeForma)
  protected readonly sucio = this.hayCambiosSinGuardar

  // Q-L1 (rama conservadora, sin decisión de producto): si `cuenta` cambia mientras hay un
  // borrador sucio, no se pierde en silencio ni se guarda contra la entidad vieja — se bloquea
  // el envío y se avisa, en vez de adivinar.
  private readonly cuentaAlAbrir = signal<CuentaPorCobrar | undefined>(undefined)
  protected readonly entidadCambioConBorradorSucio = signal(false)

  constructor() {
    effect(() => {
      const actual = this.cuenta()
      const inicial = this.cuentaAlAbrir()
      if (inicial === undefined) {
        this.cuentaAlAbrir.set(actual)
        return
      }
      if (actual.cuentaPorCobrarId !== inicial.cuentaPorCobrarId && this.hayCambiosSinGuardar()) {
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
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    this.enviarCobro(this.cuenta().cuentaPorCobrarId, { monto: this.montoDelContrato()!, formaCobro: this.forma() as FormaDeCobro }).subscribe({
      next: () => {
        this.enviando.set(false)
        this.cobrado.emit()
        this.cambiarApertura(false)
      },
      error: (e: ErrorTraducido) => {
        this.errorDeEnvio.set(e)
        this.enviando.set(false)
      },
    })
  }
}
