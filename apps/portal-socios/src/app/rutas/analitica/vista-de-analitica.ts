import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Icono } from '@aportaya/ui/icono/icono'
import { NotaDeVista } from '@aportaya/ui/nota-de-vista/nota-de-vista'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { SocioActivo } from '../../nucleo/socio-activo'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { Barras } from './barras'
import { barrasDeEstrellas, barrasDeSentimiento, barrasDeTerminos, decimal, PERIODOS, porcentajes, rangoDe, semanaCorta, sinActividad, type Analitica, type Barra, deCinco, entero } from './dominio/analitica'
import { GraficoDeTendencia } from './grafico-de-tendencia'
import { PanelDeGrafico } from './panel-de-grafico'
import { TablaAlternativa, type FilaAlternativa } from './tabla-alternativa'

const filasDe = (b: Barra[], conPct = true): FilaAlternativa[] => b.map((x) => ({ clave: x.clave, celdas: conPct ? [x.etiqueta, String(x.valor), `${x.porcentaje} %`] : [x.etiqueta, String(x.valor)] }))

/**
 * CU-150 · la vista de llegada del portal (A1: el «resumen» vive acá, sin «Inicio» en el menú): calificaciones,
 * sentimiento por reglas, tendencia semanal, términos frecuentes y sugerencias del período. Todo número sale del
 * servidor tal cual; acá solo se reparte en porcentajes que suman 100. Cada gráfico tiene su tabla exacta.
 */
@Component({
  selector: 'ap-vista-de-analitica',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Barras, CabeceraDePagina, EstadoDePantalla, GraficoDeTendencia, Icono, NotaDeVista, PanelDeGrafico, RouterLink, SelectorSegmentado, TablaAlternativa, TarjetaKPI, ErrorDeLectura],
  template: `
    <div class="encabezado">
      <ap-cabecera-de-pagina eyebrow="Tu negocio" titulo="Analítica y sentimiento" [descripcion]="'Qué opinan tus clientes de ' + (nombre() || 'tu negocio') + ' y cómo viene cambiando.'" />
      <ap-selector-segmentado etiqueta="Período" [segmentos]="periodos" [(elegido)]="dias" />
    </div>
    @if (soloSusSucursales()) { <ap-alerta tono="info">Estos números cuentan solo las compras de las sucursales que tenés asignadas.</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="analitica" [vacio]="sinActividad" [mensajeVacio]="mensajeVacio()" [accionVacio]="dias() === '365' ? undefined : 'Ver los últimos 12 meses'" (actuarEnVacio)="dias.set('365')" etiquetaDeCarga="Cargando la analítica" (reintentar)="analitica.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" [alternativa]="{ ruta: '/resenas', texto: 'Ir a Reseñas' }" (reintentar)="analitica.reload()" /></ng-template>
      @if (analitica.hasValue()) {
        @let a = analitica.value();
        <div class="kpis">
          <ap-tarjeta-kpi etiqueta="Calificación del negocio" [valor]="deCinco(a.calificacionSocio.promedio)" icono="estrella" tono="aviso" [pista]="cantidad(a.calificacionSocio.cantidad)" />
          <ap-tarjeta-kpi etiqueta="Calificación de productos" [valor]="deCinco(a.calificacionProductos.promedio)" icono="paquete" tono="info" [pista]="cantidad(a.calificacionProductos.cantidad)" />
          <ap-tarjeta-kpi etiqueta="Opiniones positivas" [valor]="conOpinion(a) ? positivas(a) + ' %' : '—'" icono="aprobar" tono="ok" [pista]="conOpinion(a) ? cantidad(conOpinion(a)) + ' con texto analizado' : 'Todavía no hay reseñas con texto en el período.'" />
          <ap-tarjeta-kpi etiqueta="Ventas confirmadas" [valor]="entero(a.ventasConfirmadas)" icono="entrega" pista="Entregas que el cliente confirmó." />
        </div>

        <div class="fila">
          <ap-panel-de-grafico titulo="Sentimiento" descripcion="Cómo se sienten tus clientes según el texto de sus reseñas.">
            <ap-barras grafico forma="apilada" [barras]="sentimiento()" />
            <ap-tabla-alternativa tabla titulo="Reseñas por sentimiento" [columnas]="['Sentimiento', 'Reseñas', 'Porcentaje']" [filas]="filasDe(sentimiento())" />
          </ap-panel-de-grafico>
          <ap-panel-de-grafico titulo="Estrellas del negocio" [descripcion]="'Cómo se reparten las ' + cantidad(a.calificacionSocio.cantidad) + '.'">
            <ap-barras grafico [barras]="estrellas()" />
            <ap-tabla-alternativa tabla titulo="Reseñas por estrellas" [columnas]="['Estrellas', 'Reseñas', 'Porcentaje']" [filas]="filasDe(estrellas())" />
          </ap-panel-de-grafico>
        </div>

        <ap-panel-de-grafico titulo="Tendencia semanal" descripcion="El promedio de estrellas de cada semana, con cuántas reseñas lo forman.">
          <ap-grafico-de-tendencia grafico [semanas]="a.tendencia" />
          <ap-tabla-alternativa tabla titulo="Promedio por semana" [columnas]="['Semana del', 'Reseñas', 'Promedio', 'Positivas', 'Negativas']" [filas]="filasDeTendencia()" />
        </ap-panel-de-grafico>

        <div class="fila">
          <ap-panel-de-grafico titulo="Lo que más destacan" descripcion="Palabras positivas que más se repiten.">
            <ap-barras grafico [barras]="destacan()" [mostrarPorcentaje]="false" />
            <ap-tabla-alternativa tabla titulo="Términos positivos" [columnas]="['Término', 'Menciones']" [filas]="filasDe(destacan(), false)" />
            @if (!destacan().length) { <p class="nada">Todavía no hay términos positivos que se repitan.</p> }
          </ap-panel-de-grafico>
          <ap-panel-de-grafico titulo="Lo que piden mejorar" descripcion="Palabras negativas que más se repiten.">
            <ap-barras grafico [barras]="mejorar()" [mostrarPorcentaje]="false" />
            <ap-tabla-alternativa tabla titulo="Términos negativos" [columnas]="['Término', 'Menciones']" [filas]="filasDe(mejorar(), false)" />
            @if (!mejorar().length) { <p class="nada">Ninguna queja que se repita. ¡Bien!</p> }
          </ap-panel-de-grafico>
        </div>

        <a class="sugerencias" routerLink="/sugerencias">
          <ap-icono nombre="bombilla" tamano="s5" />
          <span><strong>{{ entero(a.sugerencias.recibidas) }} {{ a.sugerencias.recibidas === 1 ? 'sugerencia' : 'sugerencias' }}</strong> en el período · {{ a.sugerencias.sinLeer }} sin leer@if (a.sugerencias.promedioEstrellas) { · {{ decimal(a.sugerencias.promedioEstrellas) }} de 5 }</span>
          <ap-icono nombre="chevronDerecha" tamano="s4" />
        </a>
        <ap-nota-de-vista etiqueta="Cómo se calcula">Contamos las reseñas publicadas y las sugerencias del período. El sentimiento sale de reglas sobre palabras (por ejemplo «llegó rápido» o «caja dañada»), sin inteligencia artificial, y el texto no sale de AportaYa.</ap-nota-de-vista>
      }
    </ap-estado-de-pantalla>
  `,
  styles: `
    :host { display: grid; gap: var(--s5); }
    ap-selector-segmentado { max-width: 100%; overflow-x: auto; }
    .encabezado { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: var(--s3); }
    .kpis { --columna-minima-kpis: 9.5rem; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--columna-minima-kpis)), 1fr)); gap: var(--s4); margin-bottom: var(--s5); }
    .fila { --columna-minima-fila: 22rem; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--columna-minima-fila)), 1fr)); gap: var(--s4); margin-block: var(--s5); }
    .nada { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-3); }
    .sugerencias { display: flex; align-items: center; gap: var(--s3); margin-block: var(--s5); padding: var(--s4) var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); color: var(--text-2); text-decoration: none; }
    .sugerencias span { flex: 1; }
    .sugerencias strong { color: var(--text); }
    .sugerencias:hover { border-color: var(--borde-control); }
    .sugerencias:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class VistaDeAnalitica {
  private readonly url = crearUrlDelSocio()
  private readonly socio = inject(SocioActivo)
  protected readonly periodos = PERIODOS
  protected readonly dias = signal('90')
  readonly analitica = httpResource<Analitica>(() => this.url('/analitica', rangoDe(Number(this.dias()))))
  private readonly dato = computed(() => (this.analitica.hasValue() ? this.analitica.value() : null))

  /** El servidor ya filtra; esto solo lo explica, para que nadie los lea como los de todo el negocio (CU-150). */
  protected readonly soloSusSucursales = computed(() => !!this.socio.socio() && !this.socio.todasLasSucursales())
  protected readonly nombre = computed(() => this.socio.socio()?.razonSocial ?? '')
  protected readonly sentimiento = computed(() => (this.dato() ? barrasDeSentimiento(this.dato()!) : []))
  protected readonly estrellas = computed(() => (this.dato() ? barrasDeEstrellas(this.dato()!.calificacionSocio.distribucion) : []))
  protected readonly destacan = computed(() => barrasDeTerminos(this.dato()?.terminosFrecuentes ?? [], 'POSITIVA'))
  protected readonly mejorar = computed(() => barrasDeTerminos(this.dato()?.terminosFrecuentes ?? [], 'NEGATIVA'))
  protected readonly filasDeTendencia = computed<FilaAlternativa[]>(() =>
    (this.dato()?.tendencia ?? []).map((s) => ({ clave: s.semana, celdas: [semanaCorta(s.semana), String(s.resenas), decimal(s.promedio), String(s.positivas), String(s.negativas)] })),
  )
  protected readonly mensajeVacio = computed(() =>
    `Todavía no hay reseñas, sugerencias ni ventas confirmadas en ${this.dias() === '365' ? 'los últimos 12 meses' : `los últimos ${this.dias()} días`}. Cuando tus clientes califiquen sus compras, vas a ver acá qué opinan.`,
  )
  protected readonly sinActividad = sinActividad
  protected readonly decimal = decimal
  protected readonly deCinco = deCinco
  protected readonly entero = entero
  protected readonly filasDe = filasDe
  protected readonly cantidad = (n: number): string => `${entero(n)} ${n === 1 ? 'reseña' : 'reseñas'}`
  protected readonly conOpinion = (a: Analitica): number => a.sentimiento.positivas + a.sentimiento.neutras + a.sentimiento.negativas
  protected readonly positivas = (a: Analitica): number => porcentajes([a.sentimiento.positivas, a.sentimiento.neutras, a.sentimiento.negativas])[0]!
}
