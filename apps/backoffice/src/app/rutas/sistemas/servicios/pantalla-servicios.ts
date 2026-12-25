import { ChangeDetectionStrategy, Component, computed, inject, resource, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { cargaDe, filasDe } from '../compartido/carga'
import { CifrasDeSistemas, contar, type Cifra } from '../compartido/cifras'
import { PUERTO_SERVICIOS, type EstadoServicio } from '../dominio/puertos'
import { incumpleSlo, SIN_DATO } from '../dominio/salud-de-servicios'
import { CajonFichaDeServicio } from './cajon-ficha-de-servicio'
import { textosSistemas } from '../textos'

const TONO: Record<EstadoServicio['estado'], 'ok' | 'aviso' | 'error'> = { operativo: 'ok', degradado: 'aviso', caido: 'error' }
const ESTADO: Record<EstadoServicio['estado'], string> = { operativo: 'Operativo', degradado: 'Degradado', caido: 'Caído' }
// L7: the state is the probe of this minute and the budget is 30 days; a negative budget is said next to the state.
const SLO: Record<string, string> = { incumplido: 'SLO incumplido', cumplido: 'Dentro del objetivo', 'sin-dato': 'Sin medición' }
const sloDe = (s: EstadoServicio) => (incumpleSlo(s) ? 'incumplido' : s.presupuestoErrorRestante === SIN_DATO ? 'sin-dato' : 'cumplido')
const estadoCombinado = (s: EstadoServicio) => (incumpleSlo(s) ? `${ESTADO[s.estado]} · ${SLO['incumplido']}` : ESTADO[s.estado])

/**
 * Estado de servicios y SLO con presupuesto de error. Inyecta `PUERTO_SERVICIOS` (quién lo resuelve —simulado o
 * «no disponible»— lo decide `sistemas.routes.ts`) y pinta la colección con el kit de listado: buscador, filtro por
 * estado, CSV/JSON de lo filtrado y paginación. Es de solo lectura; el nombre de cada servicio abre su ficha (L7).
 */
@Component({
  selector: 'ap-pantalla-servicios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, CajonFichaDeServicio, ChipEstado, CifrasDeSistemas, ListadoDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina data-tutorial-id="sistemas-servicios" eyebrow="Sistemas" [titulo]="t.titulo" [descripcion]="t.proposito">
        @if (carga().tipo !== 'sin-fuente') { <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="servicios.isLoading()" (pulsado)="servicios.reload()">Actualizar</ap-boton> }
      </ap-cabecera-de-pagina>
      <ap-cifras-de-sistemas etiqueta="Resumen de servicios" [cifras]="cifras()" [carga]="carga()" />
      <ap-listado [exportable]="true" data-tutorial-id="sistemas-servicios-estado" [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="carga()" ayudaDeBusqueda="Busca por nombre del servicio, estado o fecha de la última interrupción." [exportables]="exportables" nombreDeRegistros="servicios" [textoVacio]="t.vacio" explicacionVacio="Cuando un servicio publique su SLO, aparece acá con su presupuesto de error." (reintentar)="servicios.reload()">
        <ng-template #celda let-f let-c="columna">
          @switch (c.clave) {
            @case ('nombre') { <button type="button" class="abrir-ficha" [attr.aria-label]="'Ver la ficha de ' + f.nombre" (click)="abrirFicha(f)">{{ f.nombre }}</button> }
            @case ('estado') { <ap-chip-estado [tono]="tonoDe(f)">{{ estadoDe(f) }}</ap-chip-estado> }
            @default { {{ f[c.clave] }} }
          }
        </ng-template>
      </ap-listado>
      <ap-cajon-ficha-de-servicio [servicioId]="seleccionado()" [(abierto)]="fichaAbierta" />
    </section>
  `,
  styles: `:host { display: block; min-width: 0; } .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; } /* ap-listado deja sus pistas en «auto»: sin esto la tabla ensancha la página en vez de desplazarse en su marco. */ ap-listado { grid-template-columns: minmax(0, 1fr); } /* The name opens the card: a real button (keyboard, screen reader) styled as the house link (.enlace in base-datos). */ .abrir-ficha { padding: 0; border: 0; background: none; font: inherit; font-weight: 600; color: var(--brand-texto); text-align: left; cursor: pointer; } .abrir-ficha:hover { text-decoration: underline; } .abrir-ficha:focus-visible { outline: var(--borde-foco) solid var(--brand); outline-offset: var(--borde-desfase); }`,
})
export class PantallaServicios {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected readonly t = textosSistemas.servicios
  private readonly puerto = inject(PUERTO_SERVICIOS)
  protected readonly servicios = resource({ loader: () => this.puerto.obtener() })
  protected readonly carga = cargaDe(this.servicios)
  private readonly filas = filasDe<EstadoServicio>(this.servicios)
  protected readonly listado = crearListado<EstadoServicio>({
    filas: this.filas,
    camposDeBusqueda: ['nombre', estadoCombinado, 'ultimaInterrupcion'],
    filtros: [
      { nombre: 'estado', etiqueta: 'Estado', valor: (s) => s.estado, texto: (v) => ESTADO[v as EstadoServicio['estado']] ?? v },
      { nombre: 'slo', etiqueta: 'SLO', valor: sloDe, texto: (v) => SLO[v] ?? v },
    ],
    porPagina: 10,
    // «20 oct 2026, …» ordenado como texto pone octubre antes que septiembre: se ordena por el instante.
    valorParaOrden: (s, clave) => (clave === 'ultimaInterrupcion' ? (s.ultimaInterrupcionIso ?? '') : s[clave as keyof EstadoServicio]),
  })
  protected readonly cifras = computed<Cifra[]>(() => {
    const f = this.filas()
    return [
      { etiqueta: 'Servicios', valor: contar(f), icono: 'servidor' },
      { etiqueta: 'Operativos', valor: contar(f, (s) => s.estado === 'operativo'), icono: 'verificado', tono: 'ok' },
      { etiqueta: 'Degradados', valor: contar(f, (s) => s.estado === 'degradado'), icono: 'advertencia', tono: 'aviso' },
      { etiqueta: 'Caídos', valor: contar(f, (s) => s.estado === 'caido'), icono: 'alerta', tono: 'error' },
      { etiqueta: 'SLO incumplido', valor: contar(f, incumpleSlo), icono: 'advertencia', tono: 'aviso' },
    ]
  })
  protected readonly columnas: Columna<EstadoServicio>[] = [
    { clave: 'nombre', titulo: 'Servicio', ordenable: true },
    { clave: 'estado', titulo: 'Estado', ordenable: true },
    { clave: 'disponibilidad30d', titulo: 'Disponibilidad 30d', numerica: true },
    { clave: 'presupuestoErrorRestante', titulo: 'Presupuesto de error restante', numerica: true },
    { clave: 'ultimaInterrupcion', titulo: 'Última interrupción', ordenable: true },
  ]
  protected readonly seleccionado = signal<string | null>(null)
  protected readonly fichaAbierta = signal(false)
  protected abrirFicha(s: EstadoServicio): void {
    this.seleccionado.set(s.id)
    this.fichaAbierta.set(true)
  }
  protected tonoDe(s: EstadoServicio) {
    return s.estado === 'operativo' && incumpleSlo(s) ? 'aviso' : TONO[s.estado]
  }
  protected estadoDe(s: EstadoServicio): string {
    return estadoCombinado(s)
  }
  protected readonly exportables: ColumnaExportable<EstadoServicio>[] = [
    { clave: 'nombre', titulo: 'Servicio' },
    { clave: 'estado', titulo: 'Estado', valor: estadoCombinado },
    { clave: 'disponibilidad30d', titulo: 'Disponibilidad 30d' },
    { clave: 'presupuestoErrorRestante', titulo: 'Presupuesto de error restante' },
    { clave: 'ultimaInterrupcion', titulo: 'Última interrupción' },
  ]
}
