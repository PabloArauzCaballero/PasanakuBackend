import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import type { CambioDeProveedor } from 'clientes/angular/notificaciones/model/cambioDeProveedor'
import { Campo } from '@aportaya/ui/campo/campo'
import { DialogoDeActo } from '../compartido/dialogo-de-acto'
import type { AtaduraSinMonto } from '../dominio/paso-de-seguridad-v2'
import { accionesDeCambio } from './dominio/cambios-de-proveedor'
import { recursoDelPedido } from './dominio/recurso-del-pedido'
import { efectoDe, NOMBRE_DE_ACCION, type AccionDeProveedor, type ProveedorConOperacion } from './dominio/operacion-de-proveedor'

/**
 * E6 · Pedir un cambio sobre un proveedor de mensajería: motivo y segundo factor los pone `ap-dialogo-de-acto`; acá va lo
 * propio (la prioridad nueva) y el efecto dicho en claro. No aplica nada: queda esperando a otra persona.
 */
@Component({
  selector: 'ap-dialogo-proponer-cambio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, DialogoDeActo],
  template: `
    <ap-dialogo-de-acto [atadura]="atadura()" [titulo]="titulo()" textoDeConfirmar="Pedir el cambio" [destructivo]="accion() === 'APAGAR'" [efecto]="efecto()" [maximoDeMotivo]="300" [valido]="valido()" [accion]="enviar" [abierto]="true" (abiertoChange)="!$event && cerrar.emit()" (completado)="alCompletar($event)">
      @if (accion() === 'PRIORIDAD') {
        <ap-campo etiqueta="Prioridad nueva" tipo="number" modoDeEntrada="numeric" [(valor)]="prioridad" [ayuda]="'Ahora es ' + proveedor().prioridad + '. Un entero entre 1 y 100.'" [error]="errorDePrioridad()" />
      }
    </ap-dialogo-de-acto>
  `,
})
export class DialogoProponerCambio {
  readonly proveedor = input.required<ProveedorConOperacion>()
  readonly accion = input.required<AccionDeProveedor>()
  /** Todos los proveedores: para decir si alguien más lleva el mismo canal. */
  readonly todos = input<readonly ProveedorConOperacion[]>([])
  readonly cerrar = output<void>()
  readonly propuesto = output<CambioDeProveedor>()
  private readonly cambios = accionesDeCambio()
  protected readonly prioridad = signal('')

  protected readonly titulo = computed(() => `${NOMBRE_DE_ACCION[this.accion()]}: ${this.proveedor().nombre}`)
  protected readonly efecto = computed(() => efectoDe(this.accion(), this.proveedor(), this.todos()))
  protected readonly errorDePrioridad = computed(() => {
    const v = this.prioridad().trim()
    if (v === '') return undefined
    if (!/^\d+$/.test(v) || +v < 1 || +v > 100) return 'Tiene que ser un entero entre 1 y 100.'
    return +v === this.proveedor().prioridad ? 'Es la prioridad que ya tiene.' : undefined
  })
  protected readonly valido = computed(() => this.accion() !== 'PRIORIDAD' || (this.prioridad().trim() !== '' && !this.errorDePrioridad()))
  /** El segundo factor firma ESTE pedido: proveedor, acción y prioridad. Sin una prioridad válida todavía no hay qué firmar. */
  protected readonly atadura = computed<AtaduraSinMonto>(() => {
    const acto = 'CAMBIAR_PROVEEDOR_DE_MENSAJERIA'
    if (!this.valido()) return { acto }
    return { acto, recurso: recursoDelPedido(this.proveedor().id, this.accion(), this.accion() === 'PRIORIDAD' ? Number(this.prioridad()) : undefined) }
  })
  protected readonly enviar = (evidenciaMfa: string, motivo: string) =>
    this.cambios.proponer(this.proveedor().id, { accion: this.accion(), ...(this.accion() === 'PRIORIDAD' ? { prioridad: Number(this.prioridad()) } : {}), motivo, evidenciaMfa })
  protected alCompletar(cambio: unknown): void {
    this.propuesto.emit(cambio as CambioDeProveedor)
  }
}
