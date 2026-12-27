import { afterNextRender, ChangeDetectionStrategy, Component, ElementRef, inject, Injector, signal } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { CuentaPorVerificar } from './dominio/cuentas-por-verificar'
import { ListaDeCuentasPorVerificar } from './lista-de-cuentas-por-verificar'
import { PantallaDeCuentaDestino } from './pantalla-de-cuenta-destino'
import { textosCuentasPorVerificar } from './textos'

/**
 * CU-18 · Cumplimiento › Cuentas destino: la cola y, al elegir una, el formulario de la decisión (P-25). Antes la persona
 * tenía que conseguir el identificador de la cuenta por fuera. Al volver, la lista se pide de nuevo: la decidida ya no está.
 * En los dos pasos el botón que se apretó desaparece: el foco va al título de lo que se abrió (regla 95).
 */
@Component({
  selector: 'ap-pantalla-de-cuentas-por-verificar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, ListaDeCuentasPorVerificar, PantallaDeCuentaDestino],
  template: `
    @if (elegida(); as cuenta) {
      <ap-pantalla-de-cuenta-destino [cuenta]="cuenta" (volver)="mostrar(null)" />
    } @else {
      <section class="pantalla">
        <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="t.bajada" />
        <ap-lista-de-cuentas-por-verificar (decidir)="mostrar($event)" />
      </section>
    }
  `,
  styleUrl: './pantalla-de-cuenta-destino.css',
})
export class PantallaDeCuentasPorVerificar {
  protected readonly t = textosCuentasPorVerificar
  protected readonly elegida = signal<CuentaPorVerificar | null>(null)
  private readonly anfitrion: HTMLElement = inject(ElementRef).nativeElement
  private readonly injector = inject(Injector)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.bajada)
  }

  protected mostrar(cuenta: CuentaPorVerificar | null): void {
    this.elegida.set(cuenta)
    afterNextRender(
      () => {
        const titulo = this.anfitrion.querySelector('h1')
        titulo?.setAttribute('tabindex', '-1')
        titulo?.focus()
      },
      { injector: this.injector },
    )
  }
}
