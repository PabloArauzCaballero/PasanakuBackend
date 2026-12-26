import { ChangeDetectionStrategy, Component, DestroyRef, effect, inject, input, signal, untracked } from '@angular/core'
import { pedirImagenDeAnuncio } from '../dominio/cu183-anuncios'

/** La imagen de un anuncio, pedida con la sesión. Reserva su lugar para que nada salte cuando llega. */
@Component({
  selector: 'ap-imagen-de-anuncio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (url(); as u) { <img [src]="u" [alt]="descripcion()" width="1200" height="600" /> }
    @else if (fallo()) { <p role="status">No pudimos abrir la imagen. <button type="button" (click)="traer(pieza())">Volver a intentar</button></p> }
    @else if (pieza()) { <p role="status">Abriendo la imagen…</p> }
    @else { <p>La imagen va acá.</p> }
  `,
  styles: `
    :host { display: grid; place-items: center; aspect-ratio: 2 / 1; width: 100%; overflow: hidden; border-radius: var(--r-md); background: var(--surface-2); color: var(--text-2); font: var(--t-cuerpo-chico); }
    img { width: 100%; height: 100%; object-fit: cover; }
    p { margin: 0; padding: var(--s3); text-align: center; }
    button { min-height: var(--area-tactil); border: 0; background: none; color: var(--brand-texto); font: inherit; font-weight: 600; text-decoration: underline; cursor: pointer; }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class ImagenDeAnuncioVista {
  readonly pieza = input.required<string>()
  readonly descripcion = input('')
  private readonly pedir = pedirImagenDeAnuncio()
  protected readonly url = signal<string | null>(null)
  protected readonly fallo = signal(false)
  private vigente = ''

  constructor() {
    // `traer` lee y escribe `url`: sin `untracked`, el efecto dependería de lo que él mismo cambia y pediría sin parar.
    effect(() => {
      const pieza = this.pieza()
      untracked(() => void this.traer(pieza))
    })
    inject(DestroyRef).onDestroy(() => this.soltar())
  }

  protected async traer(pieza: string): Promise<void> {
    this.vigente = pieza
    this.soltar()
    this.fallo.set(false)
    if (!pieza) return
    try {
      const bytes = await this.pedir(pieza)
      if (this.vigente === pieza) this.url.set(URL.createObjectURL(bytes))
    } catch {
      if (this.vigente === pieza) this.fallo.set(true)
    }
  }

  private soltar(): void {
    const anterior = this.url()
    if (anterior) URL.revokeObjectURL(anterior)
    this.url.set(null)
  }
}
