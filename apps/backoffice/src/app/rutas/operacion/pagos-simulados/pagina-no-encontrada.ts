import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { textosPagosSimulados } from './textos'

/**
 * R18-01 · EJEC-18c · lo que ve quien pega `/operacion/pagos-simulados` donde el servidor NO tiene el simulador
 * (producción): una página «no encontrada» neutra, sin rótulo de prueba ni mención del simulador, con salida al tablero.
 */
@Component({
  selector: 'ap-pagina-no-encontrada',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, EstadoVacio],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [titulo]="t.titulo" />
      <ap-estado-vacio [titulo]="t.titulo" [explicacion]="t.explicacion" [accionPropia]="t.volver" icono="sinResultados" (actuar)="volver()" />
    </section>
  `,
  styles: `.pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }`,
})
export class PaginaNoEncontrada {
  protected readonly t = textosPagosSimulados.noEncontrada
  private readonly router = inject(Router)
  protected volver(): void {
    void this.router.navigateByUrl('/tablero')
  }
}
