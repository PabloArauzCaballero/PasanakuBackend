import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { ActivatedRoute, Router } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { ServicioOperaciones } from '../operaciones/dominio/servicio-operaciones'
import { ServicioFlujos } from './dominio/servicio-flujos'
import { GrafoDeFlujo } from './grafo-de-flujo'
import { ListaDePasos } from './lista-de-pasos'

@Component({
  selector: 'ap-pantalla-flujos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, ChipEstado, EstadoVacio, ListaDeOpciones, TarjetaKPI, GrafoDeFlujo, ListaDePasos],
  template: `
    <section class="pantalla-flujos">
      <ap-cabecera-de-pagina
        eyebrow="Sistemas · Recorridos"
        titulo="Mapa de flujos del sistema"
        descripcion="Cada recorrido de AportaYa como un grafo de pasos: qué operación o trabajo los ejecuta, a dónde lleva el éxito, cada condición y cada error del contrato. Un paso con operación abre su ficha."
      />

      <div class="kpis">
        <ap-tarjeta-kpi etiqueta="Flujos catalogados" [valor]="'' + flujos().length" icono="libro" tono="info" />
        <ap-tarjeta-kpi etiqueta="Flujos con dinero" [valor]="'' + conDinero()" icono="aporte" tono="ok" />
        <ap-tarjeta-kpi etiqueta="Pasos en los grafos" [valor]="'' + totalPasos()" icono="relacion" tono="neutro" />
        <ap-tarjeta-kpi etiqueta="Huecos declarados" [valor]="'' + totalHuecos()" icono="advertencia" tono="aviso" />
      </div>

      @if (flujos().length === 0) {
        <ap-estado-vacio titulo="Todavía no hay flujos catalogados" explicacion="Los flujos se escriben en docs/catalogo-de-flujos/ y se generan con scripts/generar_catalogo_operaciones.py." />
      } @else {
        <ap-lista-de-opciones class="selector" etiqueta="Flujo" [opciones]="opciones()" [valor]="elegido()?.id ?? ''" (valorChange)="elegir($event)" ayuda="Elegí el recorrido que querés ver como grafo." />

        @if (elegido(); as f) {
          <article class="flujo">
            <header class="cabeza">
              <h2 class="titulo">{{ f.nombre }}</h2>
              <div class="chips">
                @if (f.dinero) { <ap-chip-estado tono="ok">Mueve dinero</ap-chip-estado> }
                @for (cu of f.cus; track cu) { <ap-chip-estado tono="neutro">{{ cu }}</ap-chip-estado> }
              </div>
            </header>
            <p class="objetivo">{{ f.objetivo }}</p>
            <p class="resumen">
              {{ f.nodos.length }} pasos · {{ f.aristas.length }} transiciones · casos: {{ f.casos.validos }} válidos, {{ f.casos.limite }} límite,
              {{ f.casos.invalidos }} inválidos · {{ operacionesDe(f.id) }} operaciones del catálogo en este flujo
            </p>
            @if (f.nodos.length) {
              <ap-grafo-de-flujo [flujo]="f" />
              <details class="alternativa">
                <summary>Ver los pasos como lista</summary>
                <ap-lista-de-pasos [flujo]="f" />
              </details>
            } @else {
              <ap-estado-vacio titulo="Este flujo no tiene pasos sostenidos por el código" explicacion="Sus huecos explican qué falta implementar antes de poder dibujarlo." />
            }
            @if (f.huecos.length || f.hallazgos.length) {
              <ap-alerta tono="aviso" titulo="Lo que el código no sostiene todavía">
                @for (h of f.huecos; track $index) { <span class="hueco">Hueco: {{ h }}</span> }
                @for (h of f.hallazgos; track $index) { <span class="hueco">Hallazgo: {{ h }}</span> }
              </ap-alerta>
            }
          </article>
        }
      }
    </section>
  `,
  styles: `
    :host { display: block; width: 100%; min-width: 0; }
    .pantalla-flujos { display: flex; flex-direction: column; gap: var(--s4); width: 100%; min-width: 0; }
    .kpis { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 11rem), 1fr)); }
    .selector { max-width: 40rem; }
    .flujo { display: flex; flex-direction: column; gap: var(--s3); min-width: 0; padding: var(--s4); background: var(--surface); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); }
    .cabeza { display: flex; justify-content: space-between; align-items: flex-start; gap: var(--s3); flex-wrap: wrap; }
    .titulo { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .chips { display: flex; flex-wrap: wrap; gap: var(--s1); }
    .objetivo { margin: 0; font: var(--t-cuerpo); color: var(--text-2); }
    .resumen { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-3); }
    .hueco { display: block; min-width: 0; overflow-wrap: anywhere; }
    .alternativa summary { cursor: pointer; font: var(--t-cuerpo-fuerte); color: var(--brand-texto); padding: var(--s2) 0; }
  `,
})
export class PantallaFlujos {
  private readonly servicioFlujos = inject(ServicioFlujos)
  private readonly servicioOps = inject(ServicioOperaciones)
  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)

  protected readonly flujos = this.servicioFlujos.flujos
  private readonly idElegido = signal(this.ruta.snapshot.queryParamMap.get('flujo') ?? '')

  protected readonly elegido = computed(() => this.servicioFlujos.buscarPorId(this.idElegido()) ?? this.flujos()[0])
  protected readonly opciones = computed(() => this.flujos().map((f) => ({ valor: f.id, texto: f.nombre, descripcion: `${f.nodos.length} pasos` })))
  protected readonly conDinero = computed(() => this.flujos().filter((f) => f.dinero).length)
  protected readonly totalPasos = computed(() => this.flujos().reduce((n, f) => n + f.nodos.length, 0))
  protected readonly totalHuecos = computed(() => this.flujos().reduce((n, f) => n + f.huecos.length, 0))

  constructor() {
    inject(ExplicadorDeVista).fijar(
      'Mapa de flujos del sistema: cada recorrido de negocio como un grafo de pasos con sus bifurcaciones de éxito, condición y error, y los huecos que el código todavía no sostiene.'
    )
  }

  protected elegir(id: string): void {
    this.idElegido.set(id)
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { flujo: id || null }, replaceUrl: true })
  }

  protected operacionesDe(flujoId: string): number {
    return this.servicioOps.operaciones().filter((op) => op.flujo?.id === flujoId).length
  }
}
