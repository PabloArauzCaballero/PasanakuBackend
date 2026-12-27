import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import type { EstadoFinancieroEnLista } from 'clientes/angular/erp'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { nombreDelPeriodo } from '../dominio/cu100-periodos'
import { cargadorDeEstadosFinancieros, crearDescarga, DocumentoDiscrepante } from '../dominio/cu106-estados-financieros'
import { crearListadoPorCursor, opcionesDe } from '../listado/listado-por-cursor'
import { TablaPorCursor } from '../listado/tabla-por-cursor'
import { textosContabilidad } from '../textos'
import { guardarArchivo } from './guardar-archivo'

const t = textosContabilidad.estados
const tipo = (e: EstadoFinancieroEnLista) => t.tipos[e.tipo as keyof typeof t.tipos]
const periodo = (e: EstadoFinancieroEnLista) => nombreDelPeriodo(e.anio, e.mes)
const situacion = (e: EstadoFinancieroEnLista): keyof typeof t.generados.situacion => (e.provisorio ? 'PROVISORIO' : 'DEFINITIVO')

const COLUMNAS: Columna<EstadoFinancieroEnLista>[] = [
  { clave: 'tipo', titulo: 'Documento' },
  { clave: 'mes', titulo: 'Período' },
  { clave: 'generadoEn', titulo: 'Generado' },
  { clave: 'provisorio', titulo: 'Situación' },
  { clave: 'hashContenido', titulo: 'Hash' },
]

const EXPORTABLES = [
  { clave: 'documento', titulo: 'Documento', valor: tipo },
  { clave: 'periodo', titulo: 'Período', valor: periodo },
  { clave: 'generadoEn', titulo: 'Generado' },
  { clave: 'situacion', titulo: 'Situación', valor: (e: EstadoFinancieroEnLista) => t.generados.situacion[situacion(e)] },
  { clave: 'hashContenido', titulo: 'Hash' },
]

/**
 * CU-106 · Los estados financieros ya generados, para quien audita: se leen y se descargan, no se generan. Listado por
 * cursor del servidor (el más nuevo primero); los filtros miran la página cargada. El hash se muestra recortado y viaja
 * entero en la exportación; la descarga se compara con él, igual que al generar.
 */
@Component({
  selector: 'ap-pantalla-de-estados-generados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, CabeceraDePagina, ChipEstado, Fecha, Icono, TablaPorCursor],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" [titulo]="t.generados.titulo" [descripcion]="t.generados.proposito" />
      @if (descargado(); as archivo) { <ap-alerta tono="ok" titulo="Documento descargado">{{ archivo }}</ap-alerta> }
      @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
      <ap-tabla-por-cursor densidad="compacta" [titulo]="t.generados.titulo" [explicacionVacio]="t.generados.vacio" [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="estados financieros" [textoVacio]="t.generados.enCero" ayudaDeBusqueda="Busca por documento o período en la página cargada: el servidor no busca por texto.">
        <ng-template #celda let-e let-columna="columna">
          @switch (columna.clave) {
            @case ('tipo') { <span class="texto">{{ tipo(e) }}</span> }
            @case ('mes') { <span class="texto">{{ periodo(e) }}</span> }
            @case ('generadoEn') { <span class="texto"><ap-fecha [iso]="e.generadoEn" /></span> }
            @case ('provisorio') { <ap-chip-estado [tono]="e.provisorio ? 'aviso' : 'ok'">{{ t.generados.situacion[situacion(e)] }}</ap-chip-estado> }
            @case ('hashContenido') { <code [attr.title]="e.hashContenido">{{ e.hashContenido.slice(0, 8) }}</code> }
            @default { {{ e[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-e>
          <ap-acciones-de-fila [fila]="tipo(e) + ' de ' + periodo(e)">
            <button type="button" apAccionDeFila [disabled]="descargando() !== null" [attr.aria-busy]="descargando() === e.estadoFinancieroId || null" [attr.aria-label]="'Descargar ' + tipo(e) + ' de ' + periodo(e)" (click)="descargar(e)"><ap-icono nombre="descargar" tamano="s4" /><span>{{ descargando() === e.estadoFinancieroId ? 'Descargando…' : 'Descargar' }}</span></button>
          </ap-acciones-de-fila>
        </ng-template>
      </ap-tabla-por-cursor>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .texto { display: inline-block; min-width: 4.5rem; white-space: normal; overflow-wrap: anywhere; }
  `,
})
export class PantallaDeEstadosGenerados {
  constructor() {
    inject(ExplicadorDeVista).fijar(t.generados.proposito)
  }

  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly tipo = tipo
  protected readonly periodo = periodo
  protected readonly situacion = situacion
  protected readonly identidad = (e: EstadoFinancieroEnLista) => e.estadoFinancieroId
  /** El identificador del que se está bajando: uno por vez. */
  protected readonly descargando = signal<string | null>(null)
  protected readonly descargado = signal<string | null>(null)
  protected readonly error = signal<string | null>(null)
  private readonly pedirDocumento = crearDescarga()
  protected readonly listado = crearListadoPorCursor<EstadoFinancieroEnLista>({
    cargador: cargadorDeEstadosFinancieros(),
    camposDeBusqueda: [tipo, periodo],
    filtros: [
      { nombre: 'tipo', etiqueta: 'Documento', valor: (e) => e.tipo, opciones: opcionesDe(t.tipos) },
      { nombre: 'situacion', etiqueta: 'Situación', valor: situacion, opciones: opcionesDe(t.generados.situacion) },
    ],
    textosDeError: textosContabilidad.erroresDeListado,
  })

  protected descargar(e: EstadoFinancieroEnLista): void {
    if (this.descargando()) return
    this.descargando.set(e.estadoFinancieroId)
    this.descargado.set(null)
    this.error.set(null)
    this.pedirDocumento(e, periodo(e)).subscribe({
      next: (d) => {
        this.descargando.set(null)
        if (guardarArchivo(d.archivo, d.nombreDeArchivo)) this.descargado.set(d.nombreDeArchivo)
        else this.error.set(t.generados.noSeGuardo)
      },
      error: (fallo: unknown) => {
        this.descargando.set(null)
        this.error.set(fallo instanceof DocumentoDiscrepante ? t.hashDiscrepante : t.generados.noSePudo)
      },
    })
  }
}
