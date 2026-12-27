import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { cargadorDeCasos, type CasoContable, type PasoDelCaso } from '../dominio/cu230-diferencias'
import { crearListadoPorCursor } from '../listado/listado-por-cursor'
import { TablaPorCursor } from '../listado/tabla-por-cursor'
import { FichaDeCaso } from './ficha-de-caso'
import { ResultadoDelControl } from './resultado-del-control'
import { nombreDeLaClave, textosDeDiferencias } from './textos-de-diferencias'

const t = textosDeDiferencias
const nombre = (c: CasoContable) => nombreDeLaClave(c.comparacion, c.clave)

const COLUMNAS: Columna<CasoContable>[] = [
  { clave: 'clave', titulo: 'Dónde está' },
  { clave: 'abiertoEn', titulo: 'Desde' },
  { clave: 'diferenciaAlAbrir', titulo: 'Diferencia al abrirlo', numerica: true },
  { clave: 'estado', titulo: 'Estado' },
]

const EXPORTABLES = [
  { clave: 'clave', titulo: 'Dónde está', valor: nombre },
  { clave: 'abiertoEn', titulo: 'Desde' },
  { clave: 'diferenciaAlAbrir', titulo: 'Diferencia al abrirlo', valor: (c: CasoContable) => `${c.moneda} ${c.diferenciaAlAbrir}` },
  { clave: 'estado', titulo: 'Estado', valor: (c: CasoContable) => t.estados[c.estado] },
]

/**
 * CU-230 · Diferencias del libro: el último control y los casos. Es la pantalla a la que lleva ALR-73. No corrige importes: un caso
 * se explica, y lo cierra otra persona cuando el control ya da igual.
 */
@Component({
  selector: 'ap-pantalla-de-diferencias',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, CabeceraDePagina, ChipEstado, Fecha, FichaDeCaso, Icono, Monto, ResultadoDelControl, TablaPorCursor],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-resultado-del-control />
      <h2>{{ t.casos }}</h2>
      @if (hecho(); as paso) { <ap-alerta tono="ok">{{ t.hecho[paso] }}</ap-alerta> }
      <ap-tabla-por-cursor [titulo]="t.casos" [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="casos" [textoVacio]="t.sinCasos" [textoSinCoincidencias]="t.sinCasosConFiltro" [explicacionVacio]="t.sinCasosDetalle" ayudaDeBusqueda="Busca en la página cargada.">
        <ng-template #celda let-c let-columna="columna">
          @switch (columna.clave) {
            @case ('clave') { <span class="texto">{{ nombre(c) }}</span> }
            @case ('abiertoEn') { <ap-fecha [iso]="c.abiertoEn" /> }
            @case ('diferenciaAlAbrir') { <ap-monto [monto]="c.diferenciaAlAbrir" [moneda]="c.moneda" [etiqueta]="t.diferencia" /> }
            @default { <ap-chip-estado [tono]="c.estado === 'CERRADO' ? 'ok' : c.estado === 'ABIERTO' ? 'error' : 'aviso'">{{ t.estados[c.estado] }}</ap-chip-estado> }
          }
        </ng-template>
        <ng-template #acciones let-c>
          <ap-acciones-de-fila [fila]="nombre(c)">
            <button type="button" apAccionDeFila [attr.aria-label]="t.ver + ': ' + nombre(c)" (click)="abrir(c)"><ap-icono nombre="lista" tamano="s4" /><span>{{ t.ver }}</span></button>
          </ap-acciones-de-fila>
        </ng-template>
      </ap-tabla-por-cursor>
    </section>
    @if (elegido(); as c) { <ap-ficha-de-caso [caso]="c" (hecho)="alTerminar($event)" (cerrada)="elegido.set(null)" /> }
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .texto { display: inline-block; min-width: 9rem; white-space: normal; overflow-wrap: anywhere; }
    h2 { margin: 0; font-size: 1.15em; }
  `,
})
export class PantallaDeDiferencias {
  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
  }

  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly nombre = nombre
  protected readonly identidad = (c: CasoContable) => c.casoId
  protected readonly elegido = signal<CasoContable | null>(null)
  protected readonly hecho = signal<PasoDelCaso | null>(null)
  protected readonly listado = crearListadoPorCursor<CasoContable>({
    cargador: cargadorDeCasos(),
    camposDeBusqueda: [nombre],
    servidor: { nombre: 'ver', etiqueta: t.filtro, opciones: [{ valor: 'SIN_CERRAR', texto: 'Sin cerrar' }], inicial: 'SIN_CERRAR' },
  })

  protected abrir(c: CasoContable): void {
    this.hecho.set(null)
    this.elegido.set(c)
  }

  protected alTerminar(paso: PasoDelCaso): void {
    this.hecho.set(paso)
    this.listado.recargar()
  }
}
