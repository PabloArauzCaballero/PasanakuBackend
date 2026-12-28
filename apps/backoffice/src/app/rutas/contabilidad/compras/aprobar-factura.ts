import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Icono } from '@aportaya/ui/icono/icono'
import { formatearMonto } from '@aportaya/ui/monto/formatear'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { crearAprobacionDeFactura, motivoParaNoAprobar, type FacturaDeProveedor } from '../dominio/cu103-facturas'
import { APROBAR_COMPRA_GRANDE } from '../dominio/cu211-tope'
import { textosContabilidad } from '../textos'

/**
 * CU-103 · Aprobar una factura que espera: la primera persona o, desde el tope, la segunda (R-CTB-55). Sin el permiso de ese
 * paso dice qué falta; el servidor compara a las personas.
 */
@Component({
  selector: 'ap-aprobar-factura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, DialogoDeConfirmacion, Icono],
  template: `
    @if (motivo(); as porQueNo) {
      <span class="motivo">{{ porQueNo }}</span>
    } @else {
      <ap-acciones-de-fila [fila]="'Factura ' + factura().numeroFactura">
        <button type="button" apAccionDeFila [disabled]="enviando()" [attr.aria-label]="'Aprobar la factura ' + factura().numeroFactura + (segunda() ? ', segunda aprobación' : '')" (click)="abierto.set(true)"><ap-icono nombre="aprobar" tamano="s4" /><span>Aprobar</span></button>
      </ap-acciones-de-fila>
      @if (segunda()) { <span class="motivo">Es la segunda aprobación: otra persona ya dio la primera.</span> }
    }
    @if (factura().compraPartida; as suma) { <span class="motivo">Este proveedor factura {{ importe(suma) }} en siete días. Juntas llegan al tope: al aprobarla va a pedir la segunda aprobación. Revisá si es una sola compra.</span> }
    @if (abierto()) {
      <ap-dialogo-de-confirmacion [titulo]="'Aprobar la factura ' + factura().numeroFactura" [descripcion]="t.confirmarAprobacion(factura().terceroRazonSocial, importe(factura().monto))" textoDeConfirmar="Aprobar la factura" [cargando]="enviando()" [(abierto)]="abierto" (confirmar)="aprobar()" (cancelar)="abierto.set(false)" />
    }
  `,
  styles: `.motivo { display: block; min-width: 6.5rem; max-width: 11rem; margin-top: var(--s1); color: var(--text-2); white-space: normal; font: var(--t-cuerpo-chico); }`,
})
export class AprobarFactura {
  protected readonly t = textosContabilidad.compras
  readonly factura = input.required<FacturaDeProveedor>()
  /** Solo tras el 2xx del servidor. Cierto si todavía falta la segunda aprobación. */
  readonly aprobada = output<boolean>()
  readonly fallo = output<ErrorTraducido>()
  private readonly sesion = inject(Sesion)
  protected readonly segunda = computed(() => !!this.factura().esperaSegundaAprobacion)
  protected readonly motivo = computed(() => {
    const f = this.factura()
    const propio = motivoParaNoAprobar(f)
    if (this.segunda()) return this.sesion.puede(APROBAR_COMPRA_GRANDE) ? propio : f.anulacionPendiente ? propio : 'Por su importe le falta la segunda aprobación, de otra persona.'
    return this.sesion.puede('CONTABILIDAD_ERP_CUENTAS_POR_PAGAR') ? propio : 'La factura todavía no está aprobada: se paga después de aprobarla.'
  })
  protected readonly importe = formatearMonto
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  private readonly enviar = crearAprobacionDeFactura()

  protected aprobar(): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.enviar(this.factura()).subscribe({
      next: (salida) => {
        this.cerrar()
        this.aprobada.emit(!!salida?.esperaSegundaAprobacion)
      },
      error: (e: ErrorTraducido) => {
        this.cerrar()
        this.fallo.emit(e)
      },
    })
  }

  private cerrar(): void {
    this.enviando.set(false)
    this.abierto.set(false)
  }
}
