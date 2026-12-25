import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import type { PaginaDeSugerencias } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Estrellas } from '@aportaya/ui/estrellas/estrellas'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { SelectorSegmentado, type Segmento } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { crearMasPorCursor } from '../../nucleo/mas-por-cursor'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import type { ErrorTraducido } from '../../nucleo/errores'
import type { Plano } from '../../nucleo/plano'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { LIMITE_DE_LISTA } from '../comun/estados'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { VerMas } from '../comun/ver-mas'

type Pagina = Plano<PaginaDeSugerencias>
type Sugerencia = Pagina['items'][number]
const FILTROS: Segmento[] = [{ valor: 'RECIBIDA', texto: 'Sin leer' }, { valor: 'LEIDA', texto: 'Leídas' }, { valor: '', texto: 'Todas' }]
const TIPO: Readonly<Record<string, string>> = { PRODUCTO: 'Pide un producto', MEJORA: 'Propone una mejora', OTRO: 'Otra idea' }

/**
 * CU-150 · la bandeja de sugerencias de los clientes. Abrirla no las marca leídas (el contrato lo hace explícito):
 * la persona elige «Marcar como leída». Esa operación es idempotente en el servidor; igual se bloquea mientras viaja.
 */
@Component({
  selector: 'ap-vista-de-sugerencias',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, EstadoDePantalla, Estrellas, Fecha, SelectorSegmentado, VerMas, ErrorDeLectura],
  template: `
    <ap-cabecera-de-pagina eyebrow="Clientes" titulo="Sugerencias" descripcion="Ideas que tus clientes te dejan: productos que buscan y mejoras que proponen." />
    <ap-selector-segmentado etiqueta="Mostrar sugerencias" [segmentos]="filtros" [(elegido)]="estado" />
    @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="sugerencias" [vacio]="sinItems" [motivoVacio]="estado() ? 'porFiltro' : 'sinDatos'" [mensajeVacio]="mensajeVacio()" etiquetaDeCarga="Cargando las sugerencias" (reintentar)="sugerencias.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="sugerencias.reload()" /></ng-template>
      <ul class="lista">
        @for (s of items(); track s.sugerenciaId) {
          <li>
            <article [class.nueva]="s.estado === 'RECIBIDA'" [attr.aria-labelledby]="'sug-' + s.sugerenciaId">
              <header>
                <div>
                  <h3 [id]="'sug-' + s.sugerenciaId">{{ tipo(s.tipo) }}</h3>
                  <p class="meta">{{ s.autor }} · <ap-fecha [iso]="s.creadaEn" /></p>
                </div>
                @if (s.estado === 'RECIBIDA') { <ap-chip-estado tono="info" icono="campana">Sin leer</ap-chip-estado> }
                @else { <ap-chip-estado tono="apagado" icono="ojo">Leída</ap-chip-estado> }
              </header>
              <ap-estrellas [valor]="s.estrellas" etiqueta="Cómo calificó al negocio" />
              <p class="texto">{{ s.texto }}</p>
              @if (s.textoFiltrado) { <p class="meta">Ocultamos parte del texto por las normas de la tienda.</p> }
              @if (gestiona() && s.estado === 'RECIBIDA') {
                <ap-boton tamano="sm" variante="secundario" icono="aprobar" [cargando]="marcando() === s.sugerenciaId" [deshabilitado]="!!marcando()" (pulsado)="marcar(s)">Marcar como leída</ap-boton>
              }
            </article>
          </li>
        }
      </ul>
      <ap-ver-mas texto="Ver más sugerencias" [hayMas]="mas.hayMas()" [cargando]="mas.cargando()" [error]="mas.error()" (pedir)="mas.cargar()" />
    </ap-estado-de-pantalla>
  `,
  styles: `
    :host { display: grid; gap: var(--s4); }
    ap-selector-segmentado { max-width: 100%; overflow-x: auto; }
    .lista { --columna-minima-lista: 20rem; display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, var(--columna-minima-lista)), 1fr)); gap: var(--s4); margin: 0; padding: 0; list-style: none; }
    article { display: grid; gap: var(--s3); height: 100%; box-sizing: border-box; align-content: start; padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    article.nueva { border-left: var(--s1) solid var(--info); }
    header { display: flex; justify-content: space-between; align-items: flex-start; gap: var(--s3); }
    h3 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .meta { margin: 0; font: var(--t-ayuda); color: var(--text-3); }
    .texto { margin: 0; color: var(--text); white-space: pre-line; }
    ap-boton { justify-self: start; }
  `,
})
export class VistaDeSugerencias {
  private readonly url = crearUrlDelSocio()
  private readonly api = crearApiDelSocio()
  private readonly socio = inject(SocioActivo)
  protected readonly gestiona = computed(() => this.socio.tiene('SUGERENCIAS_GESTIONAR'))
  protected readonly filtros = FILTROS
  protected readonly estado = signal('RECIBIDA')
  readonly sugerencias = httpResource<Pagina>(() => this.url('/sugerencias', { estado: this.estado(), limite: LIMITE_DE_LISTA }))
  protected readonly mas = crearMasPorCursor<Sugerencia>(this.sugerencias, (cursor) => this.url('/sugerencias', { estado: this.estado(), limite: LIMITE_DE_LISTA, cursor }))
  protected readonly items = this.mas.items
  protected readonly marcando = signal<string | null>(null)
  protected readonly error = signal<string | null>(null)
  protected readonly sinItems = (p: Pagina): boolean => p.items.length === 0
  protected readonly tipo = (t: string): string => TIPO[t] ?? 'Sugerencia'
  protected readonly mensajeVacio = computed(() =>
    this.estado() === 'RECIBIDA'
      ? 'No tenés sugerencias sin leer. Cuando un cliente te deje una idea, aparece acá primero.'
      : this.estado() === 'LEIDA'
        ? 'Todavía no marcaste ninguna como leída.'
        : 'Todavía no recibiste sugerencias. Tus clientes pueden dejarte ideas desde la página de tu negocio en la tienda.',
  )

  protected marcar(s: Sugerencia): void {
    if (this.marcando()) return
    this.marcando.set(s.sugerenciaId)
    this.error.set(null)
    this.api.marcarLeida(s.sugerenciaId).subscribe({
      next: () => {
        this.marcando.set(null)
        this.sugerencias.reload()
      },
      error: (e: ErrorTraducido) => {
        this.marcando.set(null)
        this.error.set(e.mensaje)
      },
    })
  }
}
