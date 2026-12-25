import { ChangeDetectionStrategy, Component, effect, input, signal } from '@angular/core'
import { Icono } from '@aportaya/ui/icono/icono'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'

/**
 * Una foto del producto pedida con la sesión: la que moderación todavía no aprobó no tiene URL pública. Los bytes viven en
 * una URL de objeto que se libera al cambiar o destruir. Si no carga, queda el ícono: las acciones siguen disponibles.
 */
@Component({
  selector: 'ap-miniatura-privada',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono],
  template: `
    @if (url(); as u) { <img [src]="u" [alt]="alt()" (error)="url.set(null); fallo.set(true)" /> }
    @else { <span class="hueco" role="img" [attr.aria-label]="fallo() ? alt() + ' (no se pudo cargar)' : 'Cargando la foto'"><ap-icono nombre="imagen" tamano="s6" /></span> }
  `,
  styles: `
    :host { display: block; aspect-ratio: 1; overflow: hidden; border-radius: var(--r-md); background: var(--surface-2); color: var(--text-3); }
    img { width: 100%; height: 100%; object-fit: cover; }
    .hueco { display: grid; place-items: center; width: 100%; height: 100%; }
  `,
})
export class MiniaturaPrivada {
  private readonly api = crearApiDelSocio()
  readonly publicacionId = input.required<string>()
  readonly fotoId = input.required<string>()
  readonly alt = input.required<string>()
  protected readonly url = signal<string | null>(null)
  protected readonly fallo = signal(false)

  constructor() {
    effect((alLimpiar) => {
      let creada: string | null = null
      this.url.set(null)
      this.fallo.set(false)
      const pedido = this.api.verFoto(this.publicacionId(), this.fotoId()).subscribe({
        next: (datos) => {
          creada = URL.createObjectURL(datos)
          this.url.set(creada)
        },
        error: () => this.fallo.set(true),
      })
      alLimpiar(() => {
        pedido.unsubscribe()
        if (creada) URL.revokeObjectURL(creada)
      })
    })
  }
}
