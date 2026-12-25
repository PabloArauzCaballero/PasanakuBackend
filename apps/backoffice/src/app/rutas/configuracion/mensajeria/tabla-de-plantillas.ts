import { ChangeDetectionStrategy, Component, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearListadoPorCursor, opcionesDe } from '../../contabilidad/listado/listado-por-cursor'
import { TablaPorCursor } from '../../contabilidad/listado/tabla-por-cursor'
import { cargadorDePlantillas, type PlantillaEnLista } from '../dominio/cu80-cu83-mensajeria'
import { textosConfiguracion } from '../textos'
import { DialogoNuevaVersion } from './dialogo-nueva-version'
import { DialogoPlantillaNueva } from './dialogo-plantilla-nueva'
import { DialogoRevisarVersion } from './dialogo-revisar-version'
import { canalLegible, textosMensajeria } from './textos-mensajeria'

const t = textosConfiguracion.mensajeria
const tm = textosMensajeria
const APROBACION: Record<string, string> = t.estadosPlantilla
const aprobacion = (r: PlantillaEnLista) => APROBACION[r.estadoAprobacion] ?? r.estadoAprobacion
const activa = (r: PlantillaEnLista) => (r.activa ? t.activa : t.inactiva)
/** Sin `estadoRevision`: versión sembrada antes del flujo de cuatro ojos, que rige como aprobada. */
const revision = (r: PlantillaEnLista) => tm.revision[r.estadoRevision ?? 'SIN_FLUJO'] ?? { texto: String(r.estadoRevision), tono: 'neutro' as const }
const vigenteHasta = (r: PlantillaEnLista) => r.vigenteHasta ?? tm.nulos.vigenteHasta

/**
 * Diez datos no entran en 1280 px junto al menú: la tabla compartida desplaza en horizontal con «Acciones» fija, y la
 * columna que cae en el borde se ve cortada (H3.S4.M1 vio «Inactiv»). Por eso los estados que deciden qué hacer
 * (revisión, activa, aprobación) van inmediatamente después del código, enteros desde 768 px, y versión e idioma
 * comparten celda.
 * Las exportaciones conservan cada dato en su propia columna.
 */
const COLUMNAS: Columna<PlantillaEnLista>[] = [
  { clave: 'codigo', titulo: 'Código', mono: true },
  { clave: 'estadoRevision', titulo: 'Revisión' },
  { clave: 'activa', titulo: 'Activa' },
  { clave: 'estadoAprobacion', titulo: 'Aprobación del proveedor' },
  { clave: 'canal', titulo: 'Canal' },
  { clave: 'version', titulo: 'Versión e idioma' },
  { clave: 'evento', titulo: 'Evento' },
  { clave: 'vigenteDesde', titulo: 'Vigente desde' },
  { clave: 'vigenteHasta', titulo: 'Vigente hasta' },
]

const EXPORTABLES = [
  { clave: 'codigo', titulo: 'Código' },
  { clave: 'evento', titulo: 'Evento' },
  { clave: 'canal', titulo: 'Canal', valor: (r: { canal: string }) => canalLegible(r.canal) },
  { clave: 'revision', titulo: 'Revisión', valor: (r: PlantillaEnLista) => revision(r).texto },
  { clave: 'aprobacion', titulo: 'Aprobación del proveedor', valor: aprobacion },
  { clave: 'activa', titulo: 'Activa', valor: activa },
  { clave: 'version', titulo: 'Versión' },
  { clave: 'idioma', titulo: 'Idioma' },
  { clave: 'vigenteDesde', titulo: 'Vigente desde' },
  { clave: 'vigenteHasta', titulo: 'Vigente hasta', valor: vigenteHasta },
]

type Abierto = { tipo: 'nueva' } | { tipo: 'version' | 'revisar'; fila: PlantillaEnLista } | null

/**
 * CU-80 · Plantillas con revisión de cuatro ojos (L11). Una fila por versión, SIN asunto ni cuerpo (los trae solo el
 * diálogo de revisión). «Nueva plantilla» y «Nueva versión» proponen; «Revisar» aparece en las versiones PENDIENTES. La
 * UI no es barrera: escribir exige ADMIN_PLATAFORMA en el servidor y su 403 se muestra con qué hacer.
 */
@Component({
  selector: 'ap-tabla-de-plantillas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, Boton, ChipEstado, DialogoNuevaVersion, DialogoPlantillaNueva, DialogoRevisarVersion, Fecha, Icono, TablaPorCursor],
  template: `
    @if (aviso(); as a) { <div role="status"><ap-alerta tono="ok">{{ a }}</ap-alerta></div> }
    <ap-tabla-por-cursor [titulo]="t.plantillas.titulo" explicacionVacio="Todavía no hay plantillas. Proponé la primera con «Nueva plantilla»: rige cuando otra persona la aprueba." [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="versiones" [textoVacio]="t.plantillas.vacio" ayudaDeBusqueda="Busca por código, evento o idioma en la página cargada: el servidor no busca por texto.">
      <ap-boton accionesDeListado variante="primario" icono="mas" (pulsado)="abrir({ tipo: 'nueva' })">{{ tm.acciones.nuevaPlantilla }}</ap-boton>
      <ng-template #celda let-r let-columna="columna">
        @switch (columna.clave) {
          @case ('estadoRevision') { <ap-chip-estado [tono]="revision(r).tono">{{ revision(r).texto }}</ap-chip-estado> }
          @case ('estadoAprobacion') { <ap-chip-estado [tono]="r.estadoAprobacion === 'APROBADA' ? 'ok' : r.estadoAprobacion === 'RECHAZADA' ? 'error' : 'neutro'">{{ aprobacion(r) }}</ap-chip-estado> }
          @case ('activa') { {{ activa(r) }} }
          @case ('vigenteDesde') { <ap-fecha [iso]="r.vigenteDesde" /> }
          @case ('vigenteHasta') { @if (r.vigenteHasta) { <ap-fecha [iso]="r.vigenteHasta" /> } @else { {{ tm.nulos.vigenteHasta }} } }
          @case ('canal') { {{ canal(r.canal) }} }
          @case ('version') { <span class="sin-corte">v{{ r.version }} · {{ r.idioma }}</span> }
          @default { {{ r[columna.clave] ?? tm.nulos.porDefecto }} }
        }
      </ng-template>
      <ng-template #acciones let-r>
        <ap-acciones-de-fila [fila]="r.codigo + ' versión ' + r.version">
          @if (r.estadoRevision === 'PENDIENTE') {
            <button type="button" apAccionDeFila [attr.aria-label]="tm.acciones.revisar + ' ' + r.codigo + ' versión ' + r.version" (click)="abrir({ tipo: 'revisar', fila: r })"><ap-icono nombre="ojo" tamano="s4" /><span>{{ tm.acciones.revisar }}</span></button>
          }
          <button type="button" apAccionDeFila [attr.aria-label]="tm.acciones.nuevaVersion + ' de ' + r.codigo" (click)="abrir({ tipo: 'version', fila: r })"><ap-icono nombre="editar" tamano="s4" /><span>{{ tm.acciones.nuevaVersion }}</span></button>
        </ap-acciones-de-fila>
      </ng-template>
    </ap-tabla-por-cursor>
    @if (abierto(); as a) {
      @switch (a.tipo) {
        @case ('nueva') { <ap-dialogo-plantilla-nueva (cerrar)="abierto.set(null)" (propuesta)="terminar(tm.avisos.propuesta($event.codigo, $event.version))" /> }
        @case ('version') { <ap-dialogo-nueva-version [fila]="$any(a).fila" (cerrar)="abierto.set(null)" (propuesta)="terminar(tm.avisos.propuesta($event.codigo, $event.version))" /> }
        @case ('revisar') { <ap-dialogo-revisar-version [fila]="$any(a).fila" (cerrar)="abierto.set(null)" (revisada)="terminar(($event.aprobada ? tm.avisos.aprobada : tm.avisos.rechazada)($event.codigo, $event.version))" /> }
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    .sin-corte { white-space: nowrap; }
  `,
})
export class TablaDePlantillas {
  protected readonly t = t
  protected readonly tm = tm
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly canal = canalLegible
  protected readonly aprobacion = aprobacion
  protected readonly activa = activa
  protected readonly revision = revision
  protected readonly abierto = signal<Abierto>(null)
  protected readonly aviso = signal<string | null>(null)
  protected readonly identidad = (r: PlantillaEnLista) => r.versionId
  protected readonly listado = crearListadoPorCursor<PlantillaEnLista>({
    cargador: cargadorDePlantillas(),
    camposDeBusqueda: ['codigo', 'evento', 'idioma'],
    servidor: { nombre: 'estado', etiqueta: 'Aprobación del proveedor', opciones: opcionesDe(APROBACION) },
    filtros: [
      { nombre: 'canal', etiqueta: 'Canal', valor: (r) => r.canal, texto: canalLegible },
      { nombre: 'revision', etiqueta: 'Revisión', valor: (r) => r.estadoRevision ?? 'SIN_FLUJO', texto: (v) => tm.revision[v]?.texto ?? v },
      { nombre: 'activa', etiqueta: 'Activa', valor: (r) => (r.activa ? 'SI' : 'NO'), opciones: [{ valor: 'SI', texto: t.activa }, { valor: 'NO', texto: t.inactiva }] },
    ],
  })

  protected abrir(a: Abierto): void {
    this.aviso.set(null)
    this.abierto.set(a)
  }

  /** Éxito: cierra el diálogo (el foco vuelve a quien lo abrió), avisa y recarga la página para ver la versión nueva. */
  protected terminar(aviso: string): void {
    this.abierto.set(null)
    this.aviso.set(aviso)
    this.listado.recargar()
  }
}
