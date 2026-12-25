import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { cargaDe } from '../compartido/carga'
import { CifrasDeSistemas, contar, type Cifra } from '../compartido/cifras'
import { ESTADO, filaDeError, recursoErrores, TOPE_DE_ERRORES, type EstadoDeError, type FilaDeError } from '../dominio/errores-de-clientes'
import { textosSistemas } from '../textos'
import { CajonErrorDeCliente } from './cajon-error-de-cliente'

/** Sistemas › Errores (CU-190): qué le falla a la gente en la app, el sitio y el backoffice, agrupado y sin sus datos. */
@Component({
  selector: 'ap-pantalla-errores',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, CajonErrorDeCliente, ChipEstado, CifrasDeSistemas, ListadoDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Sistemas" [titulo]="t.titulo" [descripcion]="t.proposito">
        <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="errores.isLoading()" (pulsado)="errores.reload()">Actualizar</ap-boton>
      </ap-cabecera-de-pagina>
      @if (quedanAfuera(); as total) { <p class="nota" role="status">Se muestran los {{ tope }} más recientes de {{ total }}. Las cifras y los filtros cuentan sobre esos.</p> }
      @if (descartados(); as n) { <p class="nota" role="status">En la última hora se {{ n === 1 ? 'descartó un envío' : 'descartaron ' + n.toLocaleString('es-BO') + ' envíos' }} por exceso. Puede faltar algún error.</p> }
      <ap-cifras-de-sistemas etiqueta="Resumen de errores" [cifras]="cifras()" [carga]="carga()" />
      <ap-listado [exportable]="true" [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="carga()" ayudaDeBusqueda="Busca por error, pantalla, versión o lugar." [exportables]="exportables" nombreDeRegistros="errores" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" (reintentar)="errores.reload()">
        <ng-template #celda let-f let-c="columna">
          @switch (c.clave) {
            @case ('estado') { <ap-chip-estado [tono]="estadoDe(f).tono">{{ estadoDe(f).texto }}</ap-chip-estado> }
            @case ('acciones') { <ap-boton variante="secundario" tamano="sm" (pulsado)="mirando.set(f.id)">Ver<span class="solo-lector"> {{ f.tipo }} en {{ f.pantalla }}</span></ap-boton> }
            @default { {{ f[c.clave] }} }
          }
        </ng-template>
      </ap-listado>
      @if (mirando(); as id) { <ap-cajon-error-de-cliente [errorId]="id" (cerrado)="mirando.set(null)" (cambiado)="errores.reload()" /> }
    </section>
  `,
  styles: `:host { display: block; min-width: 0; } .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; } .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; } .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); } /* ap-listado deja sus pistas en «auto»: sin esto la tabla ensancha la página en vez de desplazarse en su marco. */ ap-listado { grid-template-columns: minmax(0, 1fr); }`,
})
export class PantallaErrores {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected readonly t = textosSistemas.errores
  protected readonly tope = TOPE_DE_ERRORES
  protected readonly errores = recursoErrores()
  protected readonly carga = cargaDe(this.errores)
  protected readonly mirando = signal<string | null>(null)
  private readonly filas = computed(() => (this.errores.hasValue() ? this.errores.value().items.map(filaDeError) : []))
  protected readonly descartados = computed(() => (this.errores.hasValue() ? this.errores.value().descartadosUltimaHora : 0))
  protected readonly quedanAfuera = computed(() => (this.errores.hasValue() && this.errores.value().total > TOPE_DE_ERRORES ? this.errores.value().total : null))
  protected readonly listado = crearListado<FilaDeError>({
    filas: this.filas,
    camposDeBusqueda: ['tipo', 'pantalla', 'version', 'superficie', (f) => ESTADO[f.estado].texto],
    filtros: [
      { nombre: 'estado', etiqueta: 'Estado', valor: (f) => f.estado, texto: (v) => ESTADO[v as EstadoDeError]?.texto ?? v },
      { nombre: 'superficie', etiqueta: 'Dónde', valor: (f) => f.superficie },
    ],
    porPagina: 20,
    valorParaOrden: (f, clave) => (clave === 'veces' ? f.vecesN : clave === 'sesiones' ? f.sesionesN : clave === 'ultimaVez' ? f.ultimaVezIso : f[clave as keyof FilaDeError]),
  })
  protected readonly cifras = computed<Cifra[]>(() => {
    const f = this.filas()
    const en = (e: EstadoDeError) => contar(f, (x) => x.estado === e)
    return [
      { etiqueta: 'Volvieron', valor: en('REAPARECIO'), icono: 'alerta', tono: 'error' },
      { etiqueta: 'Nuevos', valor: en('NUEVO'), icono: 'advertencia', tono: 'aviso' },
      { etiqueta: 'En curso', valor: en('EN_CURSO'), icono: 'reloj' },
      { etiqueta: 'Resueltos', valor: en('RESUELTO'), icono: 'verificado', tono: 'ok' },
    ]
  })
  protected readonly columnas: Columna<FilaDeError>[] = [
    { clave: 'tipo', titulo: 'Error', ordenable: true },
    { clave: 'estado', titulo: 'Estado', ordenable: true },
    // Los números van antes que los textos: en una pantalla angosta la columna fija tapa lo que queda a la derecha, y un
    // «940» tapado a la mitad se lee «9»; un texto cortado se nota.
    { clave: 'veces', titulo: 'Veces', ordenable: true, numerica: true },
    { clave: 'sesiones', titulo: 'Sesiones', ordenable: true, numerica: true },
    { clave: 'pantalla', titulo: 'Pantalla', ordenable: true, mono: true },
    { clave: 'superficie', titulo: 'Dónde', ordenable: true },
    { clave: 'version', titulo: 'Última versión', mono: true },
    { clave: 'ultimaVez', titulo: 'Última vez', ordenable: true },
    { clave: 'acciones' as keyof FilaDeError & string, titulo: 'Acciones', fijaDerecha: true },
  ]
  protected readonly exportables: ColumnaExportable<FilaDeError>[] = [
    { clave: 'tipo', titulo: 'Error' },
    { clave: 'estado', titulo: 'Estado', valor: (f) => ESTADO[f.estado].texto },
    { clave: 'pantalla', titulo: 'Pantalla' },
    { clave: 'superficie', titulo: 'Dónde' },
    { clave: 'veces', titulo: 'Veces' },
    { clave: 'sesiones', titulo: 'Sesiones' },
    { clave: 'version', titulo: 'Última versión' },
    { clave: 'ultimaVez', titulo: 'Última vez' },
  ]
  protected estadoDe(f: FilaDeError) {
    return ESTADO[f.estado]
  }
}
