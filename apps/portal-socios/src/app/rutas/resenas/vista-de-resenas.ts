import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import type { PaginaDeResenas } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { SelectorSegmentado, type Segmento } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { crearMasPorCursor } from '../../nucleo/mas-por-cursor'
import type { Plano } from '../../nucleo/plano'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { decimal } from '../analitica/dominio/analitica'
import { LIMITE_DE_LISTA } from '../comun/estados'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { VerMas } from '../comun/ver-mas'
import { TarjetaDeResena, type Resena } from './tarjeta-de-resena'

type Pagina = Plano<PaginaDeResenas>
const FILTROS: Segmento[] = [{ valor: '', texto: 'Todas' }, { valor: 'si', texto: 'Sin responder' }]

/**
 * CU-150 · las reseñas del negocio con su respuesta. Las ven los tres roles; responden Administración y Atención
 * (VENTAS → 403 AP-CU150-02 en el servidor; acá ni siquiera se le ofrece el botón, y se le dice por qué).
 */
@Component({
  selector: 'ap-vista-de-resenas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, EstadoDePantalla, SelectorSegmentado, TarjetaDeResena, VerMas, ErrorDeLectura],
  template: `
    <ap-cabecera-de-pagina eyebrow="Clientes" titulo="Reseñas" descripcion="Lo que tus clientes cuentan después de comprar, y lo que les respondés. Son de todo el negocio, no de una sucursal." />
    <div class="barra">
      <ap-selector-segmentado etiqueta="Mostrar reseñas" [segmentos]="filtros" [(elegido)]="sinResponder" />
      @if (resumen(); as r) { <p class="resumen"><strong>{{ decimal(r.promedio) }} de 5</strong> en {{ r.cantidad }} {{ r.cantidad === 1 ? 'reseña' : 'reseñas' }}</p> }
    </div>
    @if (!puedeResponder()) { <ap-alerta tono="info">Con el rol Ventas podés leer las reseñas. Las responden Administración y Atención.</ap-alerta> }
    @if (aviso(); as a) { <ap-alerta tono="ok">{{ a }}</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="resenas" [vacio]="sinItems" [motivoVacio]="sinResponder() ? 'porFiltro' : 'sinDatos'" [mensajeVacio]="mensajeVacio()" etiquetaDeCarga="Cargando las reseñas" (reintentar)="resenas.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="resenas.reload()" /></ng-template>
      <ul class="lista">
        @for (r of items(); track r.resenaId) { <li><ap-tarjeta-de-resena [resena]="r" [puedeResponder]="puedeResponder()" (respondida)="alResponder($event)" /></li> }
      </ul>
      <ap-ver-mas texto="Ver más reseñas" [hayMas]="mas.hayMas()" [cargando]="mas.cargando()" [error]="mas.error()" (pedir)="mas.cargar()" />
    </ap-estado-de-pantalla>
  `,
  styles: `
    :host { display: grid; gap: var(--s4); }
    ap-selector-segmentado { max-width: 100%; overflow-x: auto; }
    .barra { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s3); }
    .resumen { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .resumen strong { color: var(--text); }
    .lista { display: grid; gap: var(--s4); margin: 0; padding: 0; list-style: none; }
  `,
})
export class VistaDeResenas {
  private readonly url = crearUrlDelSocio()
  private readonly socio = inject(SocioActivo)
  protected readonly filtros = FILTROS
  protected readonly sinResponder = signal('')
  readonly resenas = httpResource<Pagina>(() => this.url('/resenas', { sinResponder: this.sinResponder() === 'si', limite: LIMITE_DE_LISTA }))
  protected readonly mas = crearMasPorCursor<Resena>(this.resenas, (cursor) => this.url('/resenas', { sinResponder: this.sinResponder() === 'si', limite: LIMITE_DE_LISTA, cursor }))
  protected readonly items = this.mas.items
  protected readonly resumen = computed(() => (this.resenas.hasValue() && this.resenas.value().resumen.cantidad ? this.resenas.value().resumen : null))
  protected readonly puedeResponder = computed(() => this.socio.tiene('RESENAS_RESPONDER'))
  protected readonly aviso = signal<string | null>(null)
  protected readonly sinItems = (p: Pagina): boolean => p.items.length === 0
  protected readonly decimal = decimal
  protected readonly mensajeVacio = computed(() =>
    this.sinResponder()
      ? 'No te queda ninguna reseña por responder. ¡Al día!'
      : 'Todavía no tenés reseñas. Aparecen cuando un cliente confirma la entrega y califica su compra.',
  )

  protected alResponder(r: Resena): void {
    this.aviso.set(`Publicamos tu respuesta a ${r.autor}.`)
    this.resenas.reload()
  }
}
