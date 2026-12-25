import { toSignal } from '@angular/core/rxjs-interop'
import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core'
import { ActivatedRoute, Router } from '@angular/router'
import { ChipsDeFiltro, Filtro } from '@aportaya/ui/chips-de-filtro/chips-de-filtro'

/**
 * Chips de filtro con **el estado en la `querystring`**: `?filtro=a,b`. Nunca un dato sensible en la URL: solo
 * claves de filtro, así que es compartible y sobrevive a recargar la página. No tiene buscador a propósito: lo que
 * una persona escribe puede ser un nombre, un teléfono o un documento (regla 90.2.2).
 *
 * Cambiar un filtro vuelve la tabla a la página 1: seguir en la página 6 de un filtro que
 * ya no aplica muestra una lista que no es la que el operador pidió.
 */
@Component({
  selector: 'ap-barra-de-filtros',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipsDeFiltro],
  template: `
    <div class="barra">
      @if (definiciones().length > 0) {
        <ap-chips-de-filtro [etiqueta]="etiqueta()" [filtros]="definiciones()" [elegidos]="elegidos()" (elegidosChange)="cambiarElegidos($event)" />
      }
    </div>
  `,
  styles: `
    .barra { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); }
  `,
})
export class BarraDeFiltros {
  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)
  private readonly queryParamMap = toSignal(this.ruta.queryParamMap, { requireSync: false })

  readonly etiqueta = input('Filtrar')
  readonly definiciones = input.required<Filtro[]>()

  readonly elegidos = computed(() => this.queryParamMap()?.get('filtro')?.split(',').filter(Boolean) ?? [])

  cambiarElegidos(nuevos: string[]): void {
    this.navegar({ filtro: nuevos.length ? nuevos.join(',') : null, pagina: null })
  }

  private navegar(cambios: Record<string, string | null>): void {
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: cambios, queryParamsHandling: 'merge' })
  }
}
