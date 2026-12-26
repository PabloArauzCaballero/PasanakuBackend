import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import type { ListaDeCategorias, PaginaDeProductosDelSocio } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Monto } from '@aportaya/ui/monto/monto'
import { SelectorSegmentado, type Segmento } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearMasPorCursor } from '../../nucleo/mas-por-cursor'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { GATEWAY } from '../../nucleo/gateway'
import { SocioActivo } from '../../nucleo/socio-activo'
import type { Plano } from '../../nucleo/plano'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { ESTADO_DE_PRODUCTO, LIMITE_DE_LISTA, MODERACION, rotuloDe } from '../comun/estados'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { VerMas } from '../comun/ver-mas'
import { accionesDe, TEXTO_DE_EXITO, type AccionPosible, type Producto } from './dominio/productos'
import { FormularioDeProducto } from './formulario-de-producto'
import { FotosDeProducto } from './fotos-de-producto'

type Pagina = Plano<PaginaDeProductosDelSocio>
const FILTROS: Segmento[] = [
  { valor: '', texto: 'Todos' }, { valor: 'PUBLICADA', texto: 'Publicados' }, { valor: 'BORRADOR', texto: 'Borradores' },
  { valor: 'PAUSADA', texto: 'Pausados' }, { valor: 'RETIRADA', texto: 'Retirados' },
]

/**
 * CU-147 · el catálogo del negocio: lista por estado, alta y edición en un cajón, y publicar / pausar / reanudar /
 * retirar con la precondición en el servidor (409 si el estado cambió). Retirar es definitivo: pide confirmación.
 * Cada acción bloquea su fila mientras viaja (sin doble envío) y lleva su `Idempotency-Key`.
 */
@Component({
  selector: 'ap-vista-de-productos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, DialogoDeConfirmacion, EstadoDePantalla, FormularioDeProducto, FotosDeProducto, Icono, Monto, RouterLink, SelectorSegmentado, TablaDeDatos, VerMas, ErrorDeLectura],
  template: `
    <div class="encabezado">
      <ap-cabecera-de-pagina eyebrow="Negocio" titulo="Productos" descripcion="Lo que vendés en la tienda: precio, stock y si está a la venta." />
      @if (edita()) { <div class="botones">
        <a class="secundario" routerLink="/importar"><ap-icono nombre="subir" tamano="s5" />Importar planilla</a>
        <ap-boton variante="primario" icono="mas" (pulsado)="abrir(null)">Nuevo producto</ap-boton>
      </div> }
    </div>
    <ap-selector-segmentado etiqueta="Mostrar productos" [segmentos]="filtros" [(elegido)]="estado" />
    @if (aviso(); as a) { <ap-alerta [tono]="a.tono">{{ a.texto }}</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="productos" [vacio]="sinItems" [motivoVacio]="estado() ? 'porFiltro' : 'sinDatos'" [mensajeVacio]="mensajeVacio()" [accionVacio]="estado() || !edita() ? undefined : 'Crear tu primer producto'" (actuarEnVacio)="abrir(null)" etiquetaDeCarga="Cargando los productos" (reintentar)="productos.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="productos.reload()" /></ng-template>
      <ap-tabla-de-datos titulo="Productos del negocio" [tituloVisible]="false" [columnas]="columnas()" [filas]="filas()" [identidad]="porId" [cabecera]="true" textoRegistros="Productos">
        <ng-template #celda let-p let-c="columna">
          @switch (c.clave) {
            @case ('titulo') {
              <span class="pila"><span class="titulo">{{ p.titulo }}</span>
              <span class="sub">{{ nombreDeCategoria(p.categoria) }} · entrega en {{ p.entregaEstimadaDias }} {{ p.entregaEstimadaDias === 1 ? 'día' : 'días' }}</span></span>
            }
            @case ('estado') {
              <span class="pila"><span class="chips">
                <ap-chip-estado [tono]="estadoDe(p).tono" [icono]="estadoDe(p).icono">{{ estadoDe(p).texto }}</ap-chip-estado>
                @if (p.estadoModeracion !== 'APROBADA') { <ap-chip-estado [tono]="moderacionDe(p).tono" [icono]="moderacionDe(p).icono">{{ moderacionDe(p).texto }}</ap-chip-estado> }
              </span>
              @if (p.motivoRechazo) { <span class="sub">Motivo: {{ p.motivoRechazo }}</span> }</span>
            }
            @case ('precio') { <ap-monto [monto]="p.precio.monto" [moneda]="p.precio.moneda" /> }
            @case ('stock') { @if (p.stock === null || p.stock === undefined) { Sin límite } @else { <span class="pila">{{ p.stock }} <span class="sub">{{ p.stockReservado ?? 0 }} reservados</span></span> } }
            @case ('publicacionId') {
              <span class="acciones">
                @if (edita() && p.estado !== 'RETIRADA') { <ap-boton tamano="sm" variante="fantasma" icono="editar" [deshabilitado]="!!ocupado()" (pulsado)="abrir(p)">Editar<span class="oculto"> {{ p.titulo }}</span></ap-boton>
                  <ap-boton tamano="sm" variante="fantasma" icono="imagen" [deshabilitado]="!!ocupado()" (pulsado)="abrir(p, fotosAbiertas)">Fotos<span class="oculto"> de {{ p.titulo }}</span></ap-boton> }
                @for (a of acciones(p); track a.accion) {
                  <ap-boton tamano="sm" [variante]="a.destructiva ? 'fantasma' : 'secundario'" [icono]="a.icono" [cargando]="ocupado() === p.publicacionId + a.accion" [deshabilitado]="!!ocupado() || !!a.bloqueo" (pulsado)="pedir(p, a)">{{ a.texto }}<span class="oculto"> {{ p.titulo }}</span></ap-boton>
                  @if (a.bloqueo) { <span class="sub">{{ a.bloqueo }}</span> }
                }
              </span>
            }
          }
        </ng-template>
      </ap-tabla-de-datos>
      <ap-ver-mas texto="Ver más productos" [hayMas]="mas.hayMas()" [cargando]="mas.cargando()" [error]="mas.error()" (pedir)="mas.cargar()" />
    </ap-estado-de-pantalla>

    <ap-formulario-de-producto [producto]="elegido()" [categorias]="opcionesDeCategoria()" [(abierto)]="formularioAbierto" (guardado)="alGuardar($event)" />
    <ap-fotos-de-producto [producto]="elegido()" [(abierto)]="fotosAbiertas" />
    <ap-dialogo-de-confirmacion [titulo]="'¿Retirar «' + (aRetirar()?.titulo ?? '') + '»?'" descripcion="Deja de verse en la tienda y no se puede volver a publicar. Las compras ya hechas siguen su curso." textoDeConfirmar="Retirar producto" [destructivo]="true" [cargando]="!!ocupado()" [(abierto)]="confirmando" (confirmar)="retirarConfirmado()" />
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    ap-selector-segmentado { max-width: 100%; overflow-x: auto; }
    .encabezado { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: var(--s3); }
    .botones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .secundario { display: inline-flex; align-items: center; gap: var(--s2); min-height: var(--area-tactil); padding: 0 var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); color: var(--text); font: var(--t-boton); text-decoration: none; background: var(--surface); }
    .secundario:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .titulo { display: block; font: var(--t-cuerpo-fuerte); color: var(--text); overflow-wrap: anywhere; min-width: 0; }
    .sub { display: block; font: var(--t-ayuda); color: var(--text-3); }
    .pila { display: grid; gap: var(--s1); min-width: 0; }
    .chips, .acciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class VistaDeProductos {
  private readonly url = crearUrlDelSocio()
  private readonly api = crearApiDelSocio()
  private readonly gateway = inject(GATEWAY)
  private readonly clave = new ClaveDeOperacion()
  protected readonly filtros = FILTROS
  protected readonly estado = signal('')
  readonly productos = httpResource<Pagina>(() => this.url('/productos', { estado: this.estado(), limite: LIMITE_DE_LISTA }))
  readonly categorias = httpResource<Plano<ListaDeCategorias>>(() => `${this.gateway}/publicidad/categorias`)

  protected readonly mas = crearMasPorCursor<Producto>(this.productos, (cursor) => this.url('/productos', { estado: this.estado(), limite: LIMITE_DE_LISTA, cursor }))
  protected readonly filas = this.mas.items
  protected readonly opcionesDeCategoria = computed<Opcion[]>(() => (this.categorias.hasValue() ? this.categorias.value().items.map((c) => ({ valor: c.codigo, texto: c.nombre })) : []))
  protected readonly elegido = signal<Producto | null>(null)
  protected readonly formularioAbierto = signal(false)
  protected readonly fotosAbiertas = signal(false)
  protected readonly confirmando = signal(false)
  protected readonly aRetirar = signal<Producto | null>(null)
  /** La fila y la acción en vuelo (`publicacionId + accion`): bloquea todas las acciones hasta que responda. */
  protected readonly ocupado = signal<string | null>(null)
  protected readonly aviso = signal<{ tono: 'ok' | 'error' | 'info'; texto: string } | null>(null)

  protected readonly sinItems = (p: Pagina): boolean => p.items.length === 0
  protected readonly porId = (p: Producto): string => p.publicacionId
  private readonly socio = inject(SocioActivo)
  /** Mirar, editar y poner a la venta son permisos distintos (CU-147). */
  protected readonly edita = computed(() => this.socio.tiene('PRODUCTOS_EDITAR'))
  private readonly publica = computed(() => this.socio.tiene('PRODUCTOS_PUBLICAR'))
  protected readonly acciones = (p: Producto): readonly AccionPosible[] => (this.publica() ? accionesDe(p) : [])
  protected readonly estadoDe = (p: Producto) => rotuloDe(ESTADO_DE_PRODUCTO, p.estado)
  protected readonly moderacionDe = (p: Producto) => rotuloDe(MODERACION, p.estadoModeracion)
  protected readonly nombreDeCategoria = (codigo: string | null | undefined): string =>
    this.opcionesDeCategoria().find((o) => o.valor === codigo)?.texto ?? codigo ?? 'Sin categoría'
  protected readonly mensajeVacio = computed(() =>
    this.estado()
      ? 'No hay productos en este estado. Elegí «Todos» para ver el resto.'
      : !this.edita() ? 'Tu negocio todavía no cargó productos. Pedíselo a quien los edita.'
      : 'Todavía no cargaste productos. Creá el primero acá o importá tu catálogo desde una planilla.',
  )
  protected readonly columnas = computed<Columna<Producto>[]>(() => [
    { clave: 'titulo', titulo: 'Producto' }, { clave: 'estado', titulo: 'Estado' },
    { clave: 'precio', titulo: 'Precio', numerica: true }, { clave: 'stock', titulo: 'Stock', numerica: true },
    ...(this.edita() || this.publica() ? [{ clave: 'publicacionId', titulo: 'Acciones' } as Columna<Producto>] : []),
  ])

  protected abrir(p: Producto | null, cajon = this.formularioAbierto): void {
    this.elegido.set(p)
    this.aviso.set(null)
    cajon.set(true)
  }

  protected alGuardar(r: { producto: Producto; nuevo: boolean; aModeracion: boolean }): void {
    const sufijo = r.aModeracion ? ' Moderación lo revisa antes de que se vea en la tienda.' : ''
    this.aviso.set({ tono: 'ok', texto: `${r.nuevo ? 'Creamos' : 'Guardamos'} «${r.producto.titulo}».${sufijo}` })
    this.productos.reload()
  }

  protected pedir(p: Producto, a: AccionPosible): void {
    if (a.destructiva) {
      this.aRetirar.set(p)
      this.confirmando.set(true)
      return
    }
    this.cambiar(p, a)
  }

  protected retirarConfirmado(): void {
    const p = this.aRetirar()
    if (p) this.cambiar(p, { accion: 'RETIRAR', texto: 'Retirar', icono: 'eliminar', destructiva: true })
  }

  private cambiar(p: Producto, a: AccionPosible): void {
    if (this.ocupado()) return
    this.ocupado.set(p.publicacionId + a.accion)
    this.aviso.set(null)
    this.api.cambiarEstado(p.publicacionId, a.accion, this.clave.valor(`${a.accion} ${p.publicacionId}`)).subscribe({
      next: (nuevo) => {
        this.clave.cerrar()
        this.ocupado.set(null)
        this.confirmando.set(false)
        this.aviso.set({ tono: 'ok', texto: `«${nuevo.titulo}» ${TEXTO_DE_EXITO[a.accion]}` })
        this.productos.reload()
      },
      error: (e: ErrorTraducido) => {
        this.clave.cerrar(e)
        this.ocupado.set(null)
        this.confirmando.set(false)
        this.aviso.set({ tono: 'error', texto: e.mensaje })
        if (e.estado === 409) this.productos.reload()
      },
    })
  }
}
