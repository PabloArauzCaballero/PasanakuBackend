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
import { ARMAR_ANUNCIOS, lotesDeAnuncios, type Anuncio } from '../dominio/cu183-anuncios'
import { porcentajeEnPalabras, textosAnuncios as t, vistasEnPalabras } from './textos-de-anuncios'

/** CU-183 · los anuncios con su resultado a la vista. Quien arma crea desde acá; quien aprueba entra a cada uno a decidir. */
@Component({
  selector: 'ap-pantalla-de-anuncios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BarraDeLotes, Boton, CabeceraDePagina, ChipEstado, Fecha, ListadoDeDatos, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad" [titulo]="t.titulo" [descripcion]="t.proposito">
        @if (puedeArmar()) { <ap-boton acciones icono="mas" variante="primario" (pulsado)="armar()">{{ t.nuevo }}</ap-boton> }
      </ap-cabecera-de-pagina>
      <ap-listado [titulo]="t.tituloLista" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" nombreDeRegistros="anuncios" [ayudaDeBusqueda]="t.busqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [accionVacio]="puedeArmar() ? t.nuevo : undefined" (primeraAccion)="armar()" (reintentar)="lotes.recargar()">
        <ap-barra-de-lotes accionesDeListado [hayMas]="lotes.hayMas()" [cargando]="lotes.cargandoMas()" [error]="lotes.errorDeMas()" (cargarMas)="lotes.cargarMas()" />
        <ng-template #celda let-a let-columna="columna">
          @switch (columna.clave) {
            @case ('nombre') { <a class="nombre" [routerLink]="['/publicidad/anuncios', a.campanaId]">{{ a.nombre }}</a> }
            @case ('anunciante') { <span class="texto">{{ a.anunciante }}</span> }
            @case ('estado') { <ap-chip-estado [tono]="tonoDe(a)">{{ estadoDe(a) }}</ap-chip-estado> }
            @case ('nombreDelLugar') { {{ a.nombreDelLugar }} }
            @case ('desempeno') { <span class="texto">{{ resultadoDe(a) }}</span> }
            @default { <ap-fecha [iso]="a.fechaInicio" [conHora]="false" /> }
          }
        </ng-template>
      </ap-listado>
    </section>
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .nombre { display: inline-flex; align-items: center; min-height: var(--area-tactil); min-width: 14ch; font-weight: 600; color: var(--brand-texto); white-space: normal; overflow-wrap: anywhere; }
    .nombre:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .texto { display: inline-block; min-width: 14ch; max-width: 30ch; white-space: normal; overflow-wrap: anywhere; }
  `,
})
export class PantallaDeAnuncios {
  private readonly router = inject(Router)
  private readonly sesion = inject(Sesion)
  protected readonly t = t
  protected readonly lotes = lotesDeAnuncios()
  protected readonly porId = (a: Anuncio) => a.campanaId
  protected readonly puedeArmar = () => ARMAR_ANUNCIOS.some((p) => this.sesion.puede(p))
  protected readonly tonoDe = (a: Anuncio) => t.tonos[a.estado]
  protected readonly estadoDe = (a: Anuncio) => t.estados[a.estado]
  protected readonly resultadoDe = (a: Anuncio) => {
    const porcentaje = porcentajeEnPalabras(a.desempeno)
    return vistasEnPalabras(a.desempeno) + (porcentaje ? ` · ${porcentaje} lo tocó` : '')
  }
  protected readonly listado = crearListado<Anuncio>({
    filas: this.lotes.filas,
    camposDeBusqueda: ['nombre', 'anunciante', 'titulo'],
    filtros: [{ nombre: 'estado', etiqueta: 'Estado', valor: (a) => a.estado, opciones: Object.entries(t.estados).map(([valor, texto]) => ({ valor, texto })) }],
  })
  protected readonly columnas: Columna<Anuncio>[] = [
    { clave: 'nombre', titulo: 'Nombre', ordenable: true },
    { clave: 'anunciante', titulo: 'Quién anuncia', ordenable: true },
    { clave: 'estado', titulo: 'Estado', ordenable: true },
    { clave: 'nombreDelLugar', titulo: 'Dónde sale', ordenable: true },
    { clave: 'desempeno', titulo: 'Resultado' },
    { clave: 'fechaInicio', titulo: 'Desde', ordenable: true },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    this.lotes.recargar()
  }

  protected armar(): void {
    void this.router.navigate(['/publicidad/anuncios/nuevo'])
  }
}
