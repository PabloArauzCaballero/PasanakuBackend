import { ChangeDetectionStrategy, Component, DestroyRef, inject, input, signal, type OnInit } from '@angular/core'
import { CARAS, crearPedirFotoAsistida, type CaraAsistida } from '../dominio/recuperacion-asistida'

const NOMBRES: Record<CaraAsistida, string> = { ANVERSO: 'Carnet, adelante', REVERSO: 'Carnet, atrás', SELFIE: 'Su cara' }

/**
 * Las tres fotos del pedido, juntas: verificar es comparar la cara con el documento. Se piden al abrir ESE pedido y nunca al
 * listar, porque cada lectura queda registrada; el `blob:` se suelta al salir.
 */
@Component({
  selector: 'ap-fotos-de-asistida',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="tira">
      @for (cara of CARAS; track cara) {
        <figure>
          <figcaption>{{ NOMBRES[cara] }}</figcaption>
          @if (url()[cara]; as u) { <img [src]="u" [alt]="'Foto de ' + persona() + ': ' + NOMBRES[cara]" /> }
          @else if (fallo()[cara]) { <button type="button" class="hueco" (click)="pedir(cara)">No se pudo cargar. Probar de nuevo</button> }
          @else { <p class="hueco" role="status">Cargando la foto…</p> }
        </figure>
      }
    </div>
  `,
  styles: `
    .tira { display: grid; grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr)); gap: var(--s3); }
    figure { margin: 0; display: flex; flex-direction: column; gap: var(--s1); }
    figcaption { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .hueco { width: 100%; min-height: var(--s9, 4rem); margin: 0; padding: var(--s4); text-align: center; color: var(--text-2); font: var(--t-cuerpo-chico); background: none; border: var(--borde-fino) dashed var(--border); border-radius: var(--r-md); }
    button.hueco { cursor: pointer; color: var(--aviso-texto); }
    button.hueco:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    img { width: 100%; border-radius: var(--r-md); border: var(--borde-fino) solid var(--border); }
  `,
})
export class FotosDeAsistida implements OnInit {
  readonly id = input.required<string>()
  readonly persona = input.required<string>()
  protected readonly CARAS = CARAS
  protected readonly NOMBRES = NOMBRES
  protected readonly url = signal<Partial<Record<CaraAsistida, string>>>({})
  protected readonly fallo = signal<Partial<Record<CaraAsistida, boolean>>>({})
  private readonly pedirFoto = crearPedirFotoAsistida()
  private cerrada = false

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.cerrada = true
      for (const u of Object.values(this.url())) URL.revokeObjectURL(u)
    })
  }

  ngOnInit(): void {
    CARAS.forEach((cara) => this.pedir(cara))
  }

  protected pedir(cara: CaraAsistida): void {
    this.fallo.update((f) => ({ ...f, [cara]: false }))
    this.pedirFoto(this.id(), cara).subscribe({
      next: (foto) => {
        if (!this.cerrada) this.url.update((u) => ({ ...u, [cara]: URL.createObjectURL(foto) }))
      },
      error: () => this.fallo.update((f) => ({ ...f, [cara]: true })),
    })
  }
}
