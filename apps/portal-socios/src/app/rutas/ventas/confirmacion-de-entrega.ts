import { ChangeDetectionStrategy, Component, effect, input, model, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { Monto } from '@aportaya/ui/monto/monto'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import { leerCodigo, type Venta } from './dominio/entrega'

export type EntregaConfirmada = { venta: Venta; pagada: boolean }
const POR_CODIGO: Partial<Record<string, 'codigo'>> = { 'AP-CU167-02': 'codigo', 'AP-CU167-03': 'codigo', 'AP-CU167-04': 'codigo' }

/**
 * CU-167 · confirmar una entrega con el código que muestra quien compró; recién ahí el negocio cobra. El campo admite los
 * dígitos o lo que escribe un lector de QR. Un reintento sin respuesta usa la misma `Idempotency-Key`: no paga dos veces.
 * Si núcleo no responde (503 AP-CU139-09) la entrega YA quedó confirmada y el servidor completa el pago solo.
 */
@Component({
  selector: 'ap-confirmacion-de-entrega',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Campo, Dialogo, Monto],
  template: `
    <ap-dialogo titulo="Confirmar la entrega" textoDeConfirmar="Confirmar entrega" [cargando]="enviando()" [(abierto)]="abierto" (confirmar)="confirmar()">
      @if (venta(); as v) {
        <form novalidate (submit)="$event.preventDefault(); confirmar()">
          <p class="que"><span class="titulo">{{ v.titulo }}</span> <ap-monto [monto]="v.monto.monto" [moneda]="v.monto.moneda" /></p>
          @if (v.sucursal) { <p class="nota">Retira en {{ v.sucursal }}.</p> }
          <p class="nota">Dale el producto al cliente y pedile el código que le muestra su app en «Mis compras». Es de un solo uso y vence a los 10 minutos.</p>
          <ap-campo etiqueta="Código de entrega" modoDeEntrada="numeric" autocompletar="off" marcador="0000 0000" ayuda="8 dígitos. También podés leer el QR con un lector." [(valor)]="codigo" [error]="errorDelCampo()" (valorChange)="tocar()" />
          @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
        </form>
      }
    </ap-dialogo>
  `,
  styles: `
    form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    p { margin: 0; }
    .que { display: flex; flex-wrap: wrap; justify-content: space-between; gap: var(--s2); }
    .titulo { font: var(--t-cuerpo-fuerte); color: var(--text); overflow-wrap: anywhere; min-width: 0; }
    .nota { color: var(--text-2); }
  `,
})
export class ConfirmacionDeEntrega {
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  readonly venta = input<Venta | null>(null)
  readonly abierto = model(false)
  readonly confirmada = output<EntregaConfirmada>()
  protected readonly codigo = signal('')
  protected readonly enviando = signal(false)
  protected readonly falta = signal<string | undefined>(undefined)
  protected readonly error = signal<ErrorDeFormulario<'codigo'> | null>(null)

  constructor() {
    effect(() => {
      if (!this.abierto()) return
      this.codigo.set('')
      this.falta.set(undefined)
      this.error.set(null)
    })
  }

  protected errorDelCampo(): string | undefined {
    const e = this.error()
    return this.falta() ?? (e?.campo ? e.mensaje : undefined)
  }

  protected tocar(): void {
    this.falta.set(undefined)
    if (this.error()?.campo) this.error.set(null)
  }

  protected confirmar(): void {
    const v = this.venta()
    if (!v || this.enviando()) return
    const leido = leerCodigo(this.codigo(), v.compraId)
    if ('falta' in leido) return this.falta.set(leido.falta)
    this.enviando.set(true)
    this.error.set(null)
    this.api.confirmarEntrega(v.compraId, leido.codigo, this.clave.valor(v.compraId)).subscribe({
      next: (venta) => this.terminar({ venta, pagada: venta.estado === 'PAGADA' }),
      error: (e: ErrorTraducido) => {
        if (e.codigo === 'AP-CU139-09') return this.terminar({ venta: v, pagada: false })
        this.clave.cerrar(e)
        this.enviando.set(false)
        const restantes = e.detalle?.['intentosRestantes']
        const conIntentos = typeof restantes === 'number' ? { ...e, mensaje: `${e.mensaje} ${restantes === 1 ? 'Queda 1 intento.' : `Quedan ${restantes} intentos.`}` } : e
        this.error.set(errorDeFormulario(conIntentos, POR_CODIGO))
      },
    })
  }

  private terminar(r: EntregaConfirmada): void {
    this.clave.cerrar()
    this.enviando.set(false)
    this.abierto.set(false)
    this.confirmada.emit(r)
  }
}
