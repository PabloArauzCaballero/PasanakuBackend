import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { puedeUsarseEnUnAnuncio } from '../dominio/cu112-moderacion'
import { accionesDeAnuncios, errorDeAnuncio, type Imagen } from '../dominio/cu183-anuncios'
import { SubirImagen } from './subir-imagen'
import { textosAnuncios as t } from './textos-de-anuncios'

/** Las imágenes de un anunciante: se elige una aprobada o se sube otra. Las que esperan revisión se ven, pero no se eligen. */
@Component({
  selector: 'ap-elegir-imagen',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, GrupoRadio, SubirImagen],
  template: `
    @if (!anuncianteId()) { <p>Primero elegí el anunciante.</p> }
    @else {
      @if (falla(); as f) {
        <ap-alerta tono="error">No pudimos traer las imágenes. {{ f.mensaje }}</ap-alerta>
        <ap-boton icono="recarga" tamano="sm" (pulsado)="cargar(anuncianteId())">Volver a intentar</ap-boton>
      } @else if (cargando()) { <p role="status">Trayendo las imágenes…</p> }
      @else {
        @if (listas().length) { <ap-grupo-radio variante="tarjetas" etiqueta="Imagen aprobada" [opciones]="listas()" [(elegido)]="elegida" /> }
        @else { <ap-alerta tono="info">Este anunciante todavía no tiene ninguna imagen aprobada. Subí una y volvé cuando la hayan revisado.</ap-alerta> }
        @if (otras().length) {
          <ul aria-label="Imágenes que no se pueden usar">
            @for (i of otras(); track i.piezaCreativaId) {
              <li><span>{{ i.titulo }}</span><ap-chip-estado [tono]="t.tonosDeRevision[i.estadoModeracion]">{{ t.revision[i.estadoModeracion] }}</ap-chip-estado>@if (i.motivo) { <small>{{ i.motivo }}</small> }</li>
            }
          </ul>
        }
      }
      @if (sinPreferida() && !elegida()) { <ap-alerta tono="aviso">{{ t.copiaSinImagen }}</ap-alerta> }
      @if (recien()) { <ap-alerta tono="ok">La imagen se subió. Cuando otra persona la apruebe, va a aparecer para elegir.</ap-alerta> }
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
      <ap-boton icono="subir" (pulsado)="abierto.set(true)">Subir una imagen</ap-boton>
      <ap-subir-imagen [anuncianteId]="anuncianteId()" [(abierto)]="abierto" (subida)="alSubir($event)" />
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; justify-items: start; }
    ap-grupo-radio, ap-alerta, ul { width: 100%; }
    p { margin: 0; color: var(--text-2); }
    .error { color: var(--err-texto); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s1) var(--s2); color: var(--text-2); overflow-wrap: anywhere; }
  `,
})
export class ElegirImagen {
  private readonly acciones = accionesDeAnuncios()
  protected readonly t = t
  readonly anuncianteId = input.required<string>()
  readonly error = input<string>()
  readonly elegida = model<string | null>(null)
  /** La del anuncio que se duplica: se elige sola si todavía se puede usar. */
  readonly preferida = input('')
  protected readonly sinPreferida = signal(false)
  /** La imagen elegida entera, para la vista previa. */
  readonly imagen = output<Imagen | null>()
  protected readonly abierto = signal(false)
  protected readonly recien = signal(false)
  protected readonly cargando = signal(false)
  protected readonly falla = signal<ErrorTraducido | null>(null)
  private readonly imagenes = signal<Imagen[]>([])
  protected readonly listas = computed(() => this.imagenes().filter(puedeUsarseEnUnAnuncio).map((i) => ({ valor: i.piezaCreativaId, texto: i.titulo, detalle: i.texto ?? undefined })))
  protected readonly otras = computed(() => this.imagenes().filter((i) => !puedeUsarseEnUnAnuncio(i)))

  constructor() {
    effect(() => {
      const id = this.anuncianteId()
      untracked(() => {
        this.elegida.set(null)
        this.recien.set(false)
        this.sinPreferida.set(false)
        void this.cargar(id)
      })
    })
    effect(() => this.imagen.emit(this.imagenes().find((i) => i.piezaCreativaId === this.elegida()) ?? null))
  }

  protected async cargar(id: string): Promise<void> {
    this.imagenes.set([])
    this.falla.set(null)
    if (!id) return
    this.cargando.set(true)
    try {
      const imagenes = await this.acciones.imagenes(id)
      if (id === this.anuncianteId()) {
        this.imagenes.set(imagenes)
        const p = this.preferida()
        const sirve = this.listas().some((i) => i.valor === p)
        if (p && sirve) this.elegida.set(p)
        this.sinPreferida.set(!!p && !sirve)
      }
    } catch (e) {
      if (id === this.anuncianteId()) this.falla.set(errorDeAnuncio(e))
    } finally {
      if (id === this.anuncianteId()) this.cargando.set(false)
    }
  }

  protected alSubir(i: Imagen): void {
    this.imagenes.update((todas) => [i, ...todas.filter((x) => x.piezaCreativaId !== i.piezaCreativaId)])
    this.recien.set(true)
  }
}
