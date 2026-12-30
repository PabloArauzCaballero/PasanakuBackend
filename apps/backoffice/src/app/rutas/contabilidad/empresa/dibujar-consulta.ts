import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import type { Consulta } from './consulta'

/** Los cuatro estados de una lectura: cargando, error con reintento, vacío que orienta y el contenido proyectado. */
@Component({
  selector: 'ap-dibujar-consulta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Esqueleto, EstadoDeError, EstadoVacio],
  template: `
    @switch (consulta().tipo) {
      @case ('cargando') { <ap-esqueleto [lineas]="6" [etiqueta]="'Cargando ' + nombre()" /> }
      @case ('error') { <ap-estado-de-error [titulo]="'No se pudo cargar ' + nombre()" [mensaje]="mensaje()" [trazaId]="trazaId()" (reintentar)="reintentar.emit()" /> }
      @case ('lista') {
        @if (vacia()) { <ap-estado-vacio [titulo]="tituloVacio()" [explicacion]="explicacionVacio()" /> }
        @else { <ng-content /> }
      }
    }
  `,
})
export class DibujarConsulta {
  readonly consulta = input.required<Consulta<unknown>>()
  readonly nombre = input.required<string>()
  readonly vacia = input(false)
  readonly tituloVacio = input('Todavía no hay registros.')
  readonly explicacionVacio = input<string>()
  readonly reintentar = output<void>()

  protected mensaje(): string {
    const c = this.consulta()
    return c.tipo === 'error' ? c.mensaje : ''
  }

  protected trazaId(): string | undefined {
    const c = this.consulta()
    return c.tipo === 'error' ? c.trazaId : undefined
  }
}
