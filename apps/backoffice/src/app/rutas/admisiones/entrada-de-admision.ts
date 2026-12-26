import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { toSignal } from '@angular/core/rxjs-interop'
import { ActivatedRoute, Router } from '@angular/router'
import { BarraDeFiltros, type Selector } from '@aportaya/ui/barra-de-filtros/barra-de-filtros'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import { ExplicadorDeVista } from '../../nucleo/explicador-de-vista'
import { solicitudesDeAdmision, solicitudesEscaladas, type SolicitudDeAdmision } from './dominio/cu68-admision'
import { TablaDeAdmisiones } from './tabla-de-admisiones'
import { textosAdmisiones } from './textos'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const FILAS_POR_PAGINA = [10, 20, 50]

/**
 * Bandeja de solicitudes de admisión humana a grupos (CU-68).
 * Exhibe la lista paginada del servidor con filtros por estado y buscador textual,
 * sincronizando el estado con los parámetros de la URL, y preserva la acción rápida
 * de apertura directa por UUID.
 */
@Component({
  selector: 'ap-entrada-de-admision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BarraDeFiltros, Boton, CabeceraDePagina, Campo, EstadoDePantalla, EstadoVacio, Paginacion, TablaDeAdmisiones],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [titulo]="t.bandejaTitulo" [descripcion]="t.bandejaProposito" />

      <section class="tarjeta-directa" aria-labelledby="titulo-abrir-directo">
        <div class="cabecera-directa">
          <h2 id="titulo-abrir-directo" class="titulo-directo">{{ t.buscarTitulo }}</h2>
          <p class="descripcion-directa">{{ t.buscarProposito }}</p>
        </div>
        <form class="formulario-directo" (submit)="$event.preventDefault(); abrir()" novalidate>
          <div class="campo-directo">
            <ap-campo [etiqueta]="t.buscarEtiqueta" [ayuda]="t.buscarAyuda" [error]="error()" [(valor)]="id" />
          </div>
          <div class="accion-directa">
            <ap-boton variante="primario" tipo="submit" icono="buscar">{{ t.buscarAccion }}</ap-boton>
          </div>
        </form>
      </section>

      <ap-barra-de-filtros
        [etiquetaDeBusqueda]="t.busqueda"
        [ayudaDeBusqueda]="t.ayudaBusqueda"
        [busqueda]="busqueda()"
        [selectores]="selectores()"
        [textoLimpiar]="t.limpiarFiltros"
        (busquedaChange)="buscar($event)"
        (selectorChange)="filtrar($event.nombre, $event.valor)"
        (limpiar)="limpiarTodo()"
      />

      <ap-estado-de-pantalla
        [recurso]="recursoActivo()"
        [vacio]="esVacio"
        [mensajeVacio]="enEscaladas() ? t.vacioEscaladasTitulo : t.vacioTitulo"
        explicacionVacio="No hay solicitudes en esta cola. Cuando alguien pida entrar a un grupo aparece acá; podés cambiar de pestaña para revisar las escaladas."
        [etiquetaDeCarga]="t.cargando"
        (reintentar)="recursoActivo().reload()"
      >
        @if (encontradas().length === 0) {
          <ap-estado-vacio
            motivo="porFiltro"
            [titulo]="enEscaladas() ? t.vacioEscaladasTitulo : t.vacioFiltroTitulo"
            [explicacion]="enEscaladas() ? t.vacioEscaladasExplicacion : t.vacioFiltroExplicacion"
            (actuar)="limpiarTodo()"
          />
        } @else {
          <ap-tabla-de-admisiones [filas]="filasPaginadas()" [total]="encontradas().length" />
          <ap-paginacion
            etiqueta="Paginación de solicitudes de ingreso"
            [pagina]="paginaActual()"
            (paginaChange)="filtrar('pagina', '' + $event)"
            [totalDeFilas]="encontradas().length"
            [porPagina]="porPagina()"
            (porPaginaChange)="filtrar('filas', '' + $event)"
            [opcionesPorPagina]="opcionesDeFilas"
            [nombreDeRegistros]="t.registros"
          />
        }
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    .pantalla { display: flex; flex-direction: column; gap: var(--s4); }
    .tarjeta-directa { padding: var(--s4); background: var(--surface); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); display: flex; flex-direction: column; gap: var(--s3); box-shadow: var(--sombra-1); }
    .titulo-directo { margin: 0; font-size: 1.1rem; font-weight: 600; color: var(--text); }
    .descripcion-directa { margin: var(--s1) 0 0; font-size: 0.875rem; color: var(--text-2); }
    .formulario-directo { display: flex; align-items: flex-start; gap: var(--s3); flex-wrap: wrap; }
    .campo-directo { flex: 1 1 20rem; min-width: min(20rem, 100%); }
    .accion-directa { padding-top: 1.625rem; }
  `,
})
export class EntradaDeAdmision {
  protected readonly t = textosAdmisiones
  protected readonly opcionesDeFilas = FILAS_POR_PAGINA

  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)
  private readonly consulta = toSignal(this.ruta.queryParamMap)

  readonly id = signal('')
  readonly error = signal('')

  constructor() {
    inject(ExplicadorDeVista).fijar(textosAdmisiones.bandejaProposito)
  }

  /** Busca por el nombre del postulante: vive en memoria y se pierde al salir. Nunca en la dirección (regla 90.2.2). */
  protected readonly busqueda = signal('')

  protected readonly filtros = computed(() => {
    const q = this.consulta()
    return { estado: q?.get('estado') ?? '' }
  })

  protected readonly paginaActual = computed(() => Number(this.consulta()?.get('pagina') ?? 1) || 1)
  protected readonly porPagina = computed(() => {
    const n = Number(this.consulta()?.get('filas') ?? 20)
    return FILAS_POR_PAGINA.includes(n) ? n : 20
  })

  protected readonly recurso = solicitudesDeAdmision()
  /** D7: con el filtro «Escalada» la lista sale de `GET /grupos/solicitudes-escaladas`, no de filtrar la general. */
  protected readonly enEscaladas = computed(() => this.filtros().estado.trim().toUpperCase() === 'ESCALADA')
  private readonly recursoEscaladas = solicitudesEscaladas(this.enEscaladas)
  protected readonly recursoActivo = computed(() => (this.enEscaladas() ? this.recursoEscaladas : this.recurso))
  protected readonly esVacio = (items: SolicitudDeAdmision[]) => !items || items.length === 0

  protected readonly encontradas = computed<SolicitudDeAdmision[]>(() => {
    const activo = this.recursoActivo()
    const items = activo.hasValue() ? (activo.value() ?? []) : []
    const f = this.filtros()
    const termino = this.busqueda().trim().toLowerCase()
    // «Escalada» no es un estado de la base: ya vino filtrada del servidor, no se vuelve a comparar contra `estado`.
    const filtroEstado = this.enEscaladas() ? '' : f.estado.trim().toUpperCase()

    return items.filter((item) => {
      const coincideEstado = !filtroEstado || item.estado.toUpperCase() === filtroEstado
      if (!coincideEstado) return false
      if (!termino) return true
      return (
        item.postulante.toLowerCase().includes(termino) ||
        item.grupoCodigo.toLowerCase().includes(termino) ||
        item.solicitudId.toLowerCase().includes(termino) ||
        (item.mensaje && item.mensaje.toLowerCase().includes(termino))
      )
    })
  })

  protected readonly filasPaginadas = computed<SolicitudDeAdmision[]>(() => {
    const inicio = (this.paginaActual() - 1) * this.porPagina()
    return this.encontradas().slice(inicio, inicio + this.porPagina())
  })

  protected readonly selectores = computed<Selector[]>(() => [
    {
      nombre: 'estado', etiqueta: this.t.filtrarEstado, valor: this.filtros().estado, textoTodos: this.t.estadoTodos,
      opciones: [
        { valor: 'PENDIENTE', texto: this.t.estadoPendiente }, { valor: 'ACEPTADA', texto: this.t.estadoAceptada },
        { valor: 'RECHAZADA', texto: this.t.estadoRechazada }, { valor: 'ESCALADA', texto: this.t.estadoEscalada },
      ],
    },
  ])

  protected filtrar(clave: string, valor: string): void {
    const cambios: Record<string, string | null> = { [clave]: valor || null }
    if (clave !== 'pagina') cambios['pagina'] = null
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: cambios, queryParamsHandling: 'merge' })
  }

  protected buscar(texto: string): void {
    this.busqueda.set(texto)
    this.filtrar('pagina', '')
  }

  protected limpiarTodo(): void {
    this.busqueda.set('')
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { estado: null, pagina: null }, queryParamsHandling: 'merge' })
  }

  protected abrir(): void {
    const valor = this.id().trim()
    if (!valor || !UUID.test(valor)) {
      this.error.set(this.t.buscarError)
      return
    }
    this.error.set('')
    void this.router.navigate(['/admisiones', valor])
  }
}
