import { ChangeDetectionStrategy, Component, inject } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { BarraDeLotes } from '../barra-de-lotes'
import { GESTIONAR_AVISOS, lotesDeAvisos, type Aviso } from '../dominio/cu180-avisos'
import { PoliticaDeAvisos } from './politica-de-avisos'
import { textosAvisos as t } from './textos-de-avisos'

/** CU-180 · la lista de avisos comerciales. Quien escribe crea desde acá; quien aprueba entra a cada uno a decidir. */
@Component({
  selector: 'ap-pantalla-de-avisos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BarraDeLotes, Boton, CabeceraDePagina, ChipEstado, Fecha, ListadoDeDatos, PoliticaDeAvisos, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad" [titulo]="t.titulo" [descripcion]="t.proposito">
        @if (puedeEscribir()) { <ap-boton acciones icono="mas" variante="primario" (pulsado)="escribir()">{{ t.nuevo }}</ap-boton> }
      </ap-cabecera-de-pagina>
      <ap-listado [titulo]="t.tituloLista" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" nombreDeRegistros="avisos" [ayudaDeBusqueda]="t.busqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [accionVacio]="puedeEscribir() ? t.nuevo : undefined" (primeraAccion)="escribir()" (reintentar)="lotes.recargar()">
        <ap-barra-de-lotes accionesDeListado [hayMas]="lotes.hayMas()" [cargando]="lotes.cargandoMas()" [error]="lotes.errorDeMas()" (cargarMas)="lotes.cargarMas()" />
        <ng-template #celda let-a let-columna="columna">
          @switch (columna.clave) {
            @case ('nombre') { <a class="nombre" [routerLink]="['/publicidad/avisos', a.campanaId]">{{ a.nombre }}</a> }
            @case ('titulo') { <span class="texto">{{ a.titulo }}</span> }
            @case ('estado') { <ap-chip-estado [tono]="tonoDe(a)">{{ estadoDe(a) }}</ap-chip-estado> }
            @case ('publico') { {{ publicoDe(a) }} }
            @case ('programadaPara') { @if (a.programadaPara) { <ap-fecha [iso]="a.programadaPara" /> } @else { Al aprobarlo } }
            @default { <ap-fecha [iso]="a.creadaEn" /> }
          }
        </ng-template>
      </ap-listado>
      <ap-politica-de-avisos />
    </section>
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .nombre { display: inline-flex; align-items: center; min-height: var(--area-tactil); min-width: 14ch; font-weight: 600; color: var(--brand-texto); white-space: normal; overflow-wrap: anywhere; }
    .nombre:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .texto { display: inline-block; min-width: 16ch; max-width: 32ch; white-space: normal; overflow-wrap: anywhere; }
  `,
})
export class PantallaDeAvisos {
  private readonly router = inject(Router)
  private readonly sesion = inject(Sesion)
  protected readonly t = t
  protected readonly lotes = lotesDeAvisos()
  protected readonly porId = (a: Aviso) => a.campanaId
  protected readonly puedeEscribir = () => this.sesion.puede(GESTIONAR_AVISOS)
  protected readonly tonoDe = (a: Aviso) => t.tonos[a.estado]
  protected readonly estadoDe = (a: Aviso) => t.estados[a.estado]
  protected readonly publicoDe = (a: Aviso) => t.publicos[a.publico]
  protected readonly listado = crearListado<Aviso>({
    filas: this.lotes.filas,
    camposDeBusqueda: ['nombre', 'titulo', 'cuerpo'],
    filtros: [{ nombre: 'estado', etiqueta: 'Estado', valor: (a) => a.estado, opciones: Object.entries(t.estados).map(([valor, texto]) => ({ valor, texto })) }],
  })
  protected readonly columnas: Columna<Aviso>[] = [
    { clave: 'nombre', titulo: 'Nombre', ordenable: true },
    { clave: 'titulo', titulo: 'Qué dice' },
    { clave: 'estado', titulo: 'Estado', ordenable: true },
    { clave: 'publico', titulo: 'A quién' },
    { clave: 'programadaPara', titulo: 'Cuándo sale', ordenable: true },
    { clave: 'creadaEn', titulo: 'Escrito', ordenable: true },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    this.lotes.recargar()
  }

  protected escribir(): void {
    void this.router.navigate(['/publicidad/avisos/nuevo'])
  }
}
