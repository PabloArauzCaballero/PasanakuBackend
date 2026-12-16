import { ChangeDetectionStrategy, Component, computed, inject, input, model, resource } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Icono } from '@aportaya/ui/icono/icono'
import { SeccionClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { PUERTO_FICHA_DE_SERVICIO } from '../dominio/ficha-de-servicio'

const TONO_SEVERIDAD: Readonly<Record<string, 'error' | 'aviso' | 'info'>> = { SEV1: 'error', SEV2: 'aviso', SEV3: 'info' }

/**
 * The card of one service in a side drawer (L7, 2026-12-12): what the generated catalogue says about it, its health
 * and SLO, and its recent incidents. Container and presentation in one piece because it is only a composition of kit
 * organisms (drawer, four states, key–value sections); the data comes through `PUERTO_FICHA_DE_SERVICIO`.
 * It loads only while open: closing and reopening the same service asks the server again.
 */
@Component({
  selector: 'ap-cajon-ficha-de-servicio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CajonLateral, ChipEstado, EstadoDePantalla, Icono, SeccionClaveValor],
  template: `
    <ap-cajon-lateral [titulo]="titulo()" [(abierto)]="abierto">
      <ap-estado-de-pantalla [recurso]="ficha" mensajeVacio="Este servicio no está en el catálogo." explicacionVacio="Volvé al listado de servicios y abrí uno del catálogo vigente. Si falta un servicio desplegado, revisá su registro en plataforma." etiquetaDeCarga="Cargando la ficha del servicio" (reintentar)="ficha.reload()">
        @if (ficha.hasValue() ? ficha.value() : null; as f) {
          <div class="cuerpo">
            <header class="cabecera">
              <span class="insignia"><ap-icono [nombre]="f.icono" tamano="s6" /></span>
              <div class="titular">
                <p class="proposito">{{ f.proposito }}</p>
                <ul class="stack" aria-label="Lenguaje y stack">
                  @for (pieza of f.stack; track pieza) { <li><ap-chip-estado tono="neutro">{{ pieza }}</ap-chip-estado></li> }
                </ul>
              </div>
            </header>
            <ap-seccion-clave-valor titulo="Salud y SLO" descripcion="El estado es la sonda de ahora; la disponibilidad y el presupuesto, los últimos 30 días." [items]="f.salud" />
            <ap-seccion-clave-valor titulo="Datos y rutas" [items]="f.identidad" />
            <ap-seccion-clave-valor titulo="Contrato OpenAPI" [items]="f.contrato" />
            <section class="incidentes" aria-labelledby="incidentes-titulo">
              <h3 id="incidentes-titulo">Incidentes recientes</h3>
              @if (f.incidentes.length) {
                <ul>
                  @for (i of f.incidentes; track i.codigo) {
                    <li>
                      <ap-chip-estado [tono]="tonoDe(i.severidad)">{{ i.severidad }}</ap-chip-estado>
                      <span class="codigo">{{ i.codigo }}</span> {{ i.titulo }}
                      <span class="meta">{{ i.estado }} · {{ i.detectado }}</span>
                    </li>
                  }
                </ul>
              } @else {
                <p class="sin-incidentes">No hay incidentes registrados para este servicio. Si hubo uno, se registra en Sistemas › Incidentes con este servicio como sistema afectado.</p>
              }
            </section>
          </div>
        }
      </ap-estado-de-pantalla>
      <ap-boton acciones variante="fantasma" icono="cerrar" (pulsado)="abierto.set(false)">Cerrar</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    .cuerpo { display: flex; flex-direction: column; gap: var(--s4); }
    .cabecera { display: flex; gap: var(--s3); align-items: flex-start; }
    .insignia { display: inline-flex; flex: none; align-items: center; justify-content: center; width: var(--s7); height: var(--s7); border-radius: var(--r-md); background: var(--surface-2); color: var(--text); }
    .titular { display: flex; flex-direction: column; gap: var(--s2); min-width: 0; }
    .proposito { margin: 0; font: var(--t-cuerpo); color: var(--text); }
    .stack { display: flex; flex-wrap: wrap; gap: var(--s1); margin: 0; padding: 0; list-style: none; }
    .incidentes { display: flex; flex-direction: column; gap: var(--s2); }
    .incidentes h3 { margin: 0; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .incidentes ul { display: flex; flex-direction: column; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    .incidentes li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); font: var(--t-cuerpo-chico); color: var(--text); }
    .codigo { font-family: var(--mono); color: var(--text-2); }
    .meta, .sin-incidentes { color: var(--text-2); }
    .sin-incidentes { margin: 0; font: var(--t-cuerpo-chico); }
  `,
})
export class CajonFichaDeServicio {
  readonly servicioId = input<string | null>(null)
  readonly abierto = model(false)
  private readonly puerto = inject(PUERTO_FICHA_DE_SERVICIO)
  protected readonly ficha = resource({
    params: () => (this.abierto() ? this.servicioId() : undefined) ?? undefined,
    loader: ({ params }) => this.puerto.obtener(params),
  })
  protected readonly titulo = computed(() => (this.servicioId() ? `Ficha de ${this.servicioId()}` : 'Ficha del servicio'))
  protected tonoDe(severidad: string) {
    return TONO_SEVERIDAD[severidad] ?? 'neutro'
  }
}
