import { ChangeDetectionStrategy, Component, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { Tono } from '@aportaya/ui/tono/tono'
import { crearListadoPorCursor } from '../../operacion/comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../../operacion/comun/listado-por-cursor-vista'
import { pedidorDeAsistidas, type RecuperacionAsistida } from '../dominio/recuperacion-asistida'
import { RevisionDeAsistida } from './revision-de-asistida'

const ESTADOS: Record<string, string> = {
  EN_REVISION: 'Falta verificar la identidad', VERIFICADA: 'Falta aprobar', APROBADA: 'Aprobada, en espera', EMITIDA: 'Código enviado', COMPLETADA: 'Recuperada', RECHAZADA: 'Rechazada', FRENADA: 'La frenó la dueña', VENCIDA: 'Vencida',
}
const TONOS: Record<string, Tono> = { EN_REVISION: 'aviso', VERIFICADA: 'aviso', APROBADA: 'info', EMITIDA: 'info', COMPLETADA: 'ok', RECHAZADA: 'error', FRENADA: 'error', VENCIDA: 'neutro' }
const COLUMNAS: Columna<RecuperacionAsistida>[] = [{ clave: 'nombres', titulo: 'Cuenta de' }, { clave: 'estado', titulo: 'Estado' }, { clave: 'enviadaEn', titulo: 'Pedido' }, { clave: 'esperaHasta', titulo: 'Espera hasta' }]
const nombreDe = (r: RecuperacionAsistida) => `${r.nombres} ${r.apellidos}`
const EXPORTABLES: ColumnaExportable<RecuperacionAsistida>[] = [
  { clave: 'nombres', titulo: 'Cuenta de', valor: nombreDe }, { clave: 'estado', titulo: 'Estado', valor: (r) => ESTADOS[r.estado] ?? r.estado },
  { clave: 'enviadaEn', titulo: 'Pedido' }, { clave: 'esperaHasta', titulo: 'Espera hasta', valor: (r) => r.esperaHasta ?? '' },
]

/**
 * CU-09 §4b · la bandeja de quien perdió el teléfono o el correo. Una persona verifica la identidad y otra aprueba. Las fotos se
 * piden recién al abrir un pedido.
 */
@Component({
  selector: 'ap-pantalla-de-recuperaciones-asistidas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, CabeceraDePagina, ChipEstado, Fecha, Icono, ListadoPorCursorVista, RevisionDeAsistida],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Seguridad" titulo="Recuperar cuentas de personas" descripcion="Personas que cambiaron de teléfono o perdieron su correo. Una persona compara las fotos y verifica; otra aprueba. La dueña de la cuenta recibe el aviso y puede frenarlo." />
      @if (hecho(); as r) { <ap-alerta tono="ok" [titulo]="nombreDe(r) + ': ' + ESTADOS[r.estado]">@if (r.esperaHasta) { La espera termina <ap-fecha [iso]="r.esperaHasta" />. }</ap-alerta> }
      @if (elegida(); as e) {
        <ap-revision-de-asistida [pedido]="e" (decidida)="alDecidir($event)" (cerrar)="elegida.set(null)" />
      } @else {
        <ap-listado-por-cursor titulo="Pedidos" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" ayudaDeBusqueda="Busca por nombre dentro de la página cargada." textoVacio="No hay pedidos con este filtro." explicacionVacio="Cuando alguien use «Recuperar con ayuda» en la app, su pedido aparece acá. Probá con otro estado para ver los demás." textoDenegado="Esta bandeja es de quien verifica o aprueba recuperaciones de personas." nombreDeRegistros="pedidos" nombreDeRegistro="pedido">
          <ng-template #celda let-r let-columna="columna">
            @switch (columna.clave) {
              @case ('nombres') { {{ nombreDe(r) }} }
              @case ('estado') { <ap-chip-estado [tono]="TONOS[r.estado] ?? 'neutro'">{{ ESTADOS[r.estado] }}</ap-chip-estado> }
              @case ('enviadaEn') { <ap-fecha [iso]="r.enviadaEn" /> }
              @default { @if (r.esperaHasta) { <ap-fecha [iso]="r.esperaHasta" /> } @else { — } }
            }
          </ng-template>
          <ng-template #acciones let-r>
            <ap-acciones-de-fila [fila]="'pedido de ' + nombreDe(r)">
              <button type="button" apAccionDeFila [attr.aria-label]="'Revisar el pedido de ' + nombreDe(r)" (click)="abrir(r)"><ap-icono nombre="verificado" tamano="s4" /><span>Revisar</span></button>
            </ap-acciones-de-fila>
          </ng-template>
        </ap-listado-por-cursor>
      }
    </section>
  `,
  styles: `.pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }`,
})
export class PantallaDeRecuperacionesAsistidas {
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly ESTADOS = ESTADOS
  protected readonly TONOS = TONOS
  protected readonly nombreDe = nombreDe
  protected readonly identidad = (r: RecuperacionAsistida) => r.id
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeAsistidas(),
    camposDeBusqueda: [nombreDe],
    filtrosDeServidor: [{ nombre: 'estado', etiqueta: 'Estado', opciones: Object.keys(ESTADOS).map((valor) => ({ valor, texto: ESTADOS[valor] ?? valor })), textoTodos: 'Todos los estados' }],
    filtrosIniciales: {},
  })
  protected readonly elegida = signal<RecuperacionAsistida | null>(null)
  protected readonly hecho = signal<RecuperacionAsistida | null>(null)

  protected abrir(r: RecuperacionAsistida): void {
    this.hecho.set(null)
    this.elegida.set(r)
  }

  protected alDecidir(r: RecuperacionAsistida): void {
    this.elegida.set(null)
    this.hecho.set(r)
    this.l.recargar()
  }
}
