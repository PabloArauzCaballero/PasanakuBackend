import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Paginacion } from '@aportaya/ui/paginacion/paginacion'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { solicitudesEscaladas, type SolicitudDeAdmision } from '../../admisiones/dominio/cu68-admision'
import { TablaDeAdmisiones } from '../../admisiones/tabla-de-admisiones'
import { textosOperacion } from '../textos'

const FILAS_POR_PAGINA = [10, 20, 50]

/**
 * D7 · solicitudes de ingreso que el organizador no respondió en 48 horas (`GET /grupos/solicitudes-escaladas`, permiso
 * `SOLICITUD_INGRESO_VER`), en el orden del servidor: la que lleva más tiempo escalada, primero.
 *
 * Es la misma cola que Admisiones muestra con el filtro «Escalada». Vive también acá porque operación y soporte pueden
 * verla y **no** entran a Admisiones (`ver:admisiones`): mandarlos allá los rebotaría. A ellos no se les ofrece abrir
 * el expediente; se les dice quién lo resuelve.
 */
@Component({
  selector: 'ap-cola-de-solicitudes-escaladas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, EstadoDePantalla, Paginacion, TablaDeAdmisiones],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (!puedeAdmisiones()) {
        <ap-alerta tono="info">{{ t.sinAdmisiones }}</ap-alerta>
      }
      <ap-estado-de-pantalla
        [recurso]="cola"
        [vacio]="esVacio"
        [mensajeVacio]="t.vacio"
        [explicacionVacio]="t.vacioExplicacion"
        [etiquetaDeCarga]="t.cargando"
        (reintentar)="cola.reload()"
      >
        <ap-tabla-de-admisiones [titulo]="t.titulo" [filas]="visibles()" [total]="filas().length" [conExpediente]="puedeAdmisiones()" />
        <ap-paginacion
          etiqueta="Paginación de solicitudes escaladas"
          [(pagina)]="pagina"
          [totalDeFilas]="filas().length"
          [(porPagina)]="porPagina"
          [opcionesPorPagina]="opcionesDeFilas"
          [nombreDeRegistros]="t.registros"
        />
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
  `,
})
export class ColaDeSolicitudesEscaladas {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  private readonly sesion = inject(Sesion)
  protected readonly t = textosOperacion.solicitudesEscaladas
  protected readonly opcionesDeFilas = FILAS_POR_PAGINA
  /** La interfaz no autoriza: solo evita ofrecer un enlace que `ver:admisiones` rebotaría. */
  protected readonly puedeAdmisiones = computed(() => this.sesion.puede('ver:admisiones'))
  protected readonly cola = solicitudesEscaladas(signal(true))
  protected readonly esVacio = (filas: SolicitudDeAdmision[]) => filas.length === 0
  protected readonly filas = computed(() => (this.cola.hasValue() ? (this.cola.value() ?? []) : []))
  protected readonly pagina = signal(1)
  protected readonly porPagina = signal(20)
  protected readonly visibles = computed(() => {
    const inicio = (this.pagina() - 1) * this.porPagina()
    return this.filas().slice(inicio, inicio + this.porPagina())
  })
}
