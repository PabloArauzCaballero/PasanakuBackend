import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { CuentaPorVerificar } from './dominio/cuentas-por-verificar'
import { ListaDeCuentasPorVerificar } from './lista-de-cuentas-por-verificar'
import { PantallaDeCuentaDestino } from './pantalla-de-cuenta-destino'
import { textosCuentasPorVerificar } from './textos'

/**
 * CU-18 · Cumplimiento › Cuentas destino: la cola y, al elegir una, el formulario de la decisión (P-25). Antes la persona
 * tenía que conseguir el identificador de la cuenta por fuera. Al volver, la lista se pide de nuevo: la decidida ya no está.
 */
@Component({
  selector: 'ap-pantalla-de-cuentas-por-verificar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, ListaDeCuentasPorVerificar, PantallaDeCuentaDestino],
  template: `
    @if (elegida(); as cuenta) {
      <ap-pantalla-de-cuenta-destino [cuenta]="cuenta" (volver)="elegida.set(null)" />
    } @else {
      <section class="pantalla">
        <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="t.bajada" />
        <ap-lista-de-cuentas-por-verificar (decidir)="elegida.set($event)" />
      </section>
    }
  `,
  styleUrl: './pantalla-de-cuenta-destino.css',
})
export class PantallaDeCuentasPorVerificar {
  protected readonly t = textosCuentasPorVerificar
  protected readonly elegida = signal<CuentaPorVerificar | null>(null)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.bajada)
  }
}
