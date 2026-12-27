import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, input, model, signal } from '@angular/core'
import type { Observable } from 'rxjs'
import type { ListaDeFotos } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import type { Plano } from '../../nucleo/plano'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { CampoDeArchivo } from '../comun/campo-de-archivo'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { MODERACION, rotuloDe } from '../comun/estados'
import { errorDeImagen, type Producto } from './dominio/productos'
import { MiniaturaPrivada } from './miniatura-privada'

type Lista = Plano<ListaDeFotos>
type Foto = Lista['items'][number]
const TOPE = 10

/**
 * CU-147 · las fotos de un producto: la portada (se cambia al editar el producto) y hasta nueve más. Cada una pasa por
 * moderación sin sacar el producto de la venta. Se ordenan con botones, que funcionan igual con teclado y con el dedo.
 */
@Component({
  selector: 'ap-fotos-de-producto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CajonLateral, Campo, CampoDeArchivo, ChipEstado, ErrorDeLectura, EstadoDePantalla, MiniaturaPrivada],
  template: `
    <ap-cajon-lateral [titulo]="'Fotos de ' + (producto()?.titulo ?? '')" [(abierto)]="abierto">
      @if (abierto()) {
        <div class="cuerpo">
          @if (aviso(); as a) { <ap-alerta [tono]="a.tono">{{ a.texto }}</ap-alerta> }
          <ap-estado-de-pantalla [recurso]="fotos" [vacio]="sinItems" mensajeVacio="Este producto todavía no tiene fotos." etiquetaDeCarga="Cargando las fotos" (reintentar)="fotos.reload()">
            <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="fotos.reload()" /></ng-template>
            <ol>
              @for (f of items(); track f.fotoId; let i = $index) {
                <li>
                  <ap-miniatura-privada class="mini" [publicacionId]="producto()!.publicacionId" [fotoId]="f.fotoId" [alt]="f.textoAlternativo || nombre(i)" />
                  <div class="datos">
                    <span class="nombre">{{ nombre(i) }}</span>
                    @if (f.textoAlternativo) { <span class="sub">{{ f.textoAlternativo }}</span> }
                    <ap-chip-estado [tono]="moderacion(f).tono" [icono]="moderacion(f).icono">{{ moderacion(f).texto }}</ap-chip-estado>
                    @if (f.motivoRechazo) { <span class="sub">Motivo: {{ f.motivoRechazo }}</span> }
                    @if (!f.portada) {
                      <span class="acciones">
                        <ap-boton tamano="sm" variante="fantasma" [deshabilitado]="ocupado() || i <= 1" (pulsado)="mover(i, -1)">Subir<span class="oculto"> {{ nombre(i) }}</span></ap-boton>
                        <ap-boton tamano="sm" variante="fantasma" [deshabilitado]="ocupado() || i === items().length - 1" (pulsado)="mover(i, 1)">Bajar<span class="oculto"> {{ nombre(i) }}</span></ap-boton>
                        <ap-boton tamano="sm" variante="fantasma" icono="eliminar" [deshabilitado]="ocupado()" (pulsado)="quitar(f)">Quitar<span class="oculto"> {{ nombre(i) }}</span></ap-boton>
                      </span>
                    } @else { <span class="sub">Es la que se ve en la lista. Se cambia desde «Editar».</span> }
                  </div>
                </li>
              }
            </ol>
          </ap-estado-de-pantalla>
          @if (fotos.hasValue() && items().length < tope) {
            <form novalidate (submit)="$event.preventDefault(); agregar()">
              @for (v of [vuelta()]; track v) { <ap-campo-de-archivo etiqueta="Sumar una foto" aceptar="image/jpeg,image/png,image/webp" icono="imagen" [error]="errorDeArchivo()" ayuda="JPEG, PNG o WebP de hasta 5 MB." (elegido)="elegir($event)" /> }
              <ap-campo etiqueta="Qué muestra" [(valor)]="texto" ayuda="Para quien no puede verla: «De costado», «Con su caja». Opcional." />
              <ap-boton variante="primario" icono="subir" tipo="submit" [cargando]="ocupado()" (pulsado)="agregar()">Subir foto</ap-boton>
            </form>
          } @else if (items().length >= tope) { <p class="sub">Llegaste al máximo de {{ tope }} fotos. Quitá una para sumar otra.</p> }
        </div>
      }
      <ap-boton acciones variante="secundario" (pulsado)="abierto.set(false)">Listo</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    .cuerpo, form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    form { justify-items: stretch; padding-top: var(--s4); border-top: var(--borde-fino) solid var(--border); }
    ol { display: grid; gap: var(--s4); margin: 0; padding: 0; list-style: none; }
    li { display: flex; gap: var(--s3); min-width: 0; }
    .mini { flex: none; width: calc(var(--s7) * 2); align-self: start; }
    .datos { display: grid; justify-items: start; gap: var(--s1); min-width: 0; }
    .nombre { font: var(--t-cuerpo-fuerte); color: var(--text); }
    .sub { margin: 0; font: var(--t-ayuda); color: var(--text-3); overflow-wrap: anywhere; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s1); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class FotosDeProducto {
  private readonly url = crearUrlDelSocio()
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  readonly producto = input<Producto | null>(null)
  readonly abierto = model(false)
  readonly fotos = httpResource<Lista>(() => {
    const p = this.producto()
    return this.abierto() && p ? this.url(`/productos/${encodeURIComponent(p.publicacionId)}/fotos`) : undefined
  })
  protected readonly tope = TOPE
  protected readonly items = computed<Foto[]>(() => (this.fotos.hasValue() ? this.fotos.value().items : []))
  protected readonly sinItems = (l: Lista): boolean => l.items.length === 0
  protected readonly moderacion = (f: Foto) => rotuloDe(MODERACION, f.estadoModeracion)
  protected readonly nombre = (i: number): string => (i === 0 ? 'Portada' : `Foto ${i + 1}`)
  protected readonly ocupado = signal(false)
  protected readonly aviso = signal<{ tono: 'ok' | 'error'; texto: string } | null>(null)
  protected readonly texto = signal('')
  protected readonly errorDeArchivo = signal<string | undefined>(undefined)
  /** Cambia tras cada subida: crea de nuevo el campo de archivo, que no se puede vaciar de otra forma. */
  protected readonly vuelta = signal(0)
  private archivo: File | null = null

  protected elegir(archivo: File | null): void {
    this.archivo = archivo
    this.errorDeArchivo.set(archivo ? errorDeImagen(archivo) : undefined)
  }

  protected agregar(): void {
    const p = this.producto()
    if (!p || this.ocupado()) return
    if (!this.archivo) return this.errorDeArchivo.set('Elegí la foto que querés sumar.')
    if (errorDeImagen(this.archivo)) return
    this.enviar(this.api.agregarFoto(p.publicacionId, this.archivo, this.texto().trim(), this.clave.valor(`foto ${p.publicacionId}`)), 'Subimos la foto. Se ve en la tienda cuando moderación la apruebe; el producto sigue a la venta.', () => {
      this.texto.set('')
      this.archivo = null
      this.vuelta.update((v) => v + 1)
    })
  }

  protected mover(i: number, paso: -1 | 1): void {
    const p = this.producto()
    const ids = this.items().filter((f) => !f.portada).map((f) => f.fotoId)
    const [desde, hasta] = [i - 1, i - 1 + paso]
    if (!p || this.ocupado() || !ids[desde] || !ids[hasta]) return
    ;[ids[desde], ids[hasta]] = [ids[hasta]!, ids[desde]!]
    this.enviar(this.api.ordenarFotos(p.publicacionId, ids, this.clave.valor(`orden ${p.publicacionId}`)), 'Cambiamos el orden de las fotos.')
  }

  protected quitar(f: Foto): void {
    const p = this.producto()
    if (p && !this.ocupado()) this.enviar(this.api.quitarFoto(p.publicacionId, f.fotoId), 'Quitamos la foto.')
  }

  private enviar(op: Observable<unknown>, exito: string, alSalirBien?: () => void): void {
    this.ocupado.set(true)
    this.aviso.set(null)
    op.subscribe({
      next: () => {
        this.clave.cerrar()
        this.ocupado.set(false)
        this.aviso.set({ tono: 'ok', texto: exito })
        alSalirBien?.()
        this.fotos.reload()
      },
      error: (e: ErrorTraducido) => {
        this.clave.cerrar(e)
        this.ocupado.set(false)
        const mensaje = e.estado === 413 ? 'La imagen pesa más de 5 MB. Elegí una más liviana.' : e.mensaje
        if (e.codigo === 'AP-CU147-05' || e.estado === 413) return this.errorDeArchivo.set(mensaje)
        this.aviso.set({ tono: 'error', texto: mensaje })
        if (e.estado === 409) this.fotos.reload()
      },
    })
  }
}
