import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core'
import { Router } from '@angular/router'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { textosCatalogo } from './textos'

/**
 * Lo que ven la ficha y «Configurar tabla» cuando la tabla pedida no está en el catálogo (un enlace viejo, un nombre
 * que cambió): la nombra, dice qué pudo pasar y ofrece la salida. No se ofrece reintentar: volvería a no estar.
 */
@Component({
  selector: 'ap-tabla-que-no-esta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, EstadoVacio],
  template: `
    <ap-cabecera-de-pagina [eyebrow]="t.eyebrow" [titulo]="nombre()" />
    <ap-estado-vacio [titulo]="t.noExiste.titulo" [explicacion]="t.noExiste.explicacion" [accionPropia]="t.volver" (actuar)="volver()" />
  `,
  styles: `:host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }`,
})
export class TablaQueNoEsta {
  readonly esquema = input.required<string>()
  readonly tabla = input.required<string>()
  protected readonly t = textosCatalogo.ficha
  protected readonly nombre = computed(() => `${this.esquema()}.${this.tabla()}`)
  private readonly router = inject(Router)

  protected volver(): void {
    void this.router.navigateByUrl('/tablero/catalogo-de-datos')
  }
}
