import { ChangeDetectionStrategy, Component, computed, effect, inject, untracked, viewChild } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import type { Tono } from '@aportaya/ui/tono/tono'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { BarraDeLotes } from '../../publicidad/barra-de-lotes'
import { SITUACIONES, lotesDeEnlaces, type Enlace } from '../dominio/cu185-enlaces'
import { textosEnlaces } from '../textos'
import { FormularioDeEnlace } from './formulario-de-enlace'

const t = textosEnlaces
export const TONO_DE_SITUACION: Record<Enlace['situacion'], Tono> = { ACTIVO: 'ok', PAUSADO: 'neutro', SIN_DESTINO: 'aviso', VENCIDO: 'apagado' }

/** CU-185 · La lista de enlaces cortos. Quien solo aprueba la usa como bandeja («Por aprobar»); quien administra, además crea. */
@Component({
  selector: 'ap-pantalla-de-enlaces',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, BarraDeLotes, Boton, CabeceraDePagina, ChipEstado, Fecha, FormularioDeEnlace, ListadoDeDatos, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Enlaces y QR" [titulo]="t.titulo" [descripcion]="t.proposito">
        @if (puedeGestionar) { <ap-boton acciones icono="mas" variante="primario" (pulsado)="formulario().abrir()">{{ t.nuevo }}</ap-boton> }
      </ap-cabecera-de-pagina>
      <a class="paginas" routerLink="/enlaces/paginas">{{ t.irAPaginas }} →</a>
      @if (sinDominio()) { <ap-alerta tono="aviso">{{ t.sinDominio }}</ap-alerta> }
      <ap-listado [titulo]="t.lista" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" [exportables]="exportables" nombreDeRegistros="enlaces" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" (reintentar)="lotes.recargar()">
        <ap-barra-de-lotes accionesDeListado [hayMas]="lotes.hayMas()" [cargando]="lotes.cargandoMas()" [error]="lotes.errorDeMas()" (cargarMas)="lotes.cargarMas()" />
        <ng-template #celda let-e let-columna="columna">
          @switch (columna.clave) {
            @case ('nombre') { <span class="nombre">{{ e.nombre }}</span> }
            @case ('situacion') {
              <span class="chips">
                <ap-chip-estado [tono]="tonos[aSituacion(e)]">{{ t.situaciones[aSituacion(e)] }}</ap-chip-estado>
                @if (e.propuestaPendiente && e.situacion !== 'SIN_DESTINO') { <ap-chip-estado tono="aviso">{{ t.porAprobar }}</ap-chip-estado> }
              </span>
            }
            @case ('destinoVigente') { <span class="destino">{{ e.destinoVigente ?? e.propuestaPendiente?.destino ?? '—' }}</span> }
            @case ('creadoEn') { <ap-fecha [iso]="e.creadoEn" [conHora]="false" /> }
            @default { {{ e[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-e><ap-acciones-de-fila [fila]="e.nombre" [ver]="true" textoVer="Abrir" (verPulsado)="abrir(e.enlaceId)" /></ng-template>
      </ap-listado>
    </section>
    <ap-formulario-de-enlace (creado)="abrir($event.enlaceId)" />
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .paginas { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .paginas:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .nombre { display: inline-block; min-width: 14ch; max-width: 30ch; font-weight: 600; color: var(--text); white-space: normal; overflow-wrap: anywhere; }
    .destino { display: inline-block; max-width: 36ch; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; vertical-align: bottom; }
    .chips { display: inline-flex; flex-wrap: wrap; gap: var(--s1); }
  `,
})
export class PantallaDeEnlaces {
  private readonly router = inject(Router)
  protected readonly t = t
  protected readonly tonos = TONO_DE_SITUACION
  protected readonly formulario = viewChild.required(FormularioDeEnlace)
  protected readonly lotes = lotesDeEnlaces()
  protected readonly puedeGestionar = inject(Sesion).puede('ENLACES_GESTIONAR')
  protected readonly porId = (e: Enlace) => e.enlaceId
  protected readonly aSituacion = (e: Enlace) => e.situacion
  protected readonly sinDominio = computed(() => this.lotes.filas().some((e) => !e.urlCorta))

  protected readonly listado = crearListado<Enlace>({
    filas: this.lotes.filas,
    camposDeBusqueda: ['nombre', 'codigo', (e) => e.destinoVigente ?? '', (e) => e.propuestaPendiente?.destino ?? ''],
    filtros: [
      { nombre: 'situacion', etiqueta: 'Situación', valor: (e) => e.situacion, opciones: SITUACIONES.map((v) => ({ valor: v, texto: t.situaciones[v] })) },
      { nombre: 'pendiente', etiqueta: 'Aprobación', valor: (e) => (e.propuestaPendiente ? 'si' : 'no'), opciones: [{ valor: 'si', texto: t.porAprobar }] },
    ],
    valorParaOrden: (e, clave) => (e as unknown as Record<string, unknown>)[clave],
  })
  protected readonly columnas: Columna<Enlace>[] = [
    { clave: 'nombre', titulo: 'Nombre', ordenable: true },
    { clave: 'situacion', titulo: 'Situación', ordenable: true },
    { clave: 'destinoVigente', titulo: 'Lleva a' },
    { clave: 'codigo', titulo: 'Código' },
    { clave: 'creadoEn', titulo: 'Creado', ordenable: true },
  ]
  protected readonly exportables: ColumnaExportable<Enlace>[] = [
    { clave: 'nombre', titulo: 'Nombre' },
    { clave: 'situacion', titulo: 'Situación', valor: (e) => t.situaciones[e.situacion] },
    { clave: 'destinoVigente', titulo: 'Lleva a', valor: (e) => e.destinoVigente ?? '' },
    { clave: 'urlCorta', titulo: 'Enlace', valor: (e) => e.urlCorta ?? '' },
    { clave: 'creadoEn', titulo: 'Creado' },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    // Los dos filtros van al servidor: cambiarlos pide de nuevo, porque el cursor solo vale para su consulta.
    const elegidos = computed(() => Object.fromEntries(this.listado.selectores().map((s) => [s.nombre, s.valor ?? ''])), {
      equal: (a, b) => JSON.stringify(a) === JSON.stringify(b),
    })
    effect(() => {
      const filtros = elegidos()
      untracked(() => this.lotes.recargar(filtros))
    })
  }

  protected abrir(id: string): void {
    void this.router.navigate(['/enlaces', id])
  }
}
