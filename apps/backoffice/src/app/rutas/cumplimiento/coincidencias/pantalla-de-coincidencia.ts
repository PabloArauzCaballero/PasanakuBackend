import { ChangeDetectionStrategy, Component, computed, effect, input, signal, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Icono } from '@aportaya/ui/icono/icono'
import type { ErrorTraducido } from '../../../nucleo/errores'
import type { ExpedienteDeSocio } from '../../publicidad/socios/dominio/tipos'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { accionesDeCoincidencia, frena, type CoincidenciaDeSocio, type Decision } from './dominio/coincidencias'
import { FichaDeLaCoincidencia } from './ficha-de-la-coincidencia'
import { FormularioDeDecision } from './formulario-de-decision'
import { RetirosTrasConfirmar } from './retiros-tras-confirmar'
import { textosCoincidencias } from './textos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; coincidencia: CoincidenciaDeSocio; expediente: ExpedienteDeSocio } | { tipo: 'error'; error: ErrorTraducido }

/**
 * CU-143 paso 6a · una coincidencia: el alta del negocio y, debajo, la decisión. Quien cargó o envió ese alta la mira y no la
 * decide (cuatro ojos; el servidor lo vuelve a exigir).
 */
@Component({
  selector: 'ap-pantalla-de-coincidencia',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, Esqueleto, EstadoDeError, EstadoVacio, FichaDeLaCoincidencia, FormularioDeDecision, Icono, RetirosTrasConfirmar, RouterLink],
  styleUrl: './coincidencias.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando'">
      <a class="volver" routerLink="/cumplimiento/coincidencias"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="frenado() ? t.tituloDeFrenado : t.titulo" [descripcion]="proposito" />
      @if (hecho(); as d) { <ap-alerta tono="ok" role="status">{{ textos.decidir.hecho[d] }}</ap-alerta> }
      @else {
        @let c = carga();
        @switch (c.tipo) {
          @case ('cargando') { <ap-esqueleto [lineas]="8" [etiqueta]="t.cargando" /> }
          @case ('error') {
            @if (c.error.estado === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" /> }
            @else if (c.error.estado === 404) { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.explicacionNoExiste" /> }
            @else { <ap-estado-de-error [titulo]="t.errorTitulo" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" /> }
          }
          @case ('lista') {
            <ap-ficha-de-la-coincidencia [coincidencia]="c.coincidencia" [expediente]="c.expediente" />
            @if (frenado()) { <ap-retiros-tras-confirmar [socioId]="c.coincidencia.socioId" [cribadoId]="cribadoId()" /> }
            @if (c.coincidencia.intervine) { <ap-alerta tono="info">{{ textos.errores.intervine }}</ap-alerta> }
            @else if (c.coincidencia.laConfirme) { <ap-alerta tono="info">{{ textos.errores.laConfirmaste }}</ap-alerta> }
            @else { <ap-formulario-de-decision [cribadoId]="cribadoId()" [estado]="c.coincidencia.estado" (decidido)="hecho.set($event)" /> }
          }
        }
      }
    </section>
  `,
})
export class PantallaDeCoincidencia {
  /** De la ruta. */
  readonly cribadoId = input.required<string>()
  protected readonly textos = textosCoincidencias
  protected readonly t = textosCoincidencias.detalle
  protected readonly proposito = textosCoincidencias.lista.proposito
  private readonly acciones = accionesDeCoincidencia()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly hecho = signal<Decision | null>(null)
  protected readonly frenado = computed(() => {
    const c = this.carga()
    return c.tipo === 'lista' && frena(c.coincidencia.estado)
  })
  private ultima = 0

  constructor() {
    effect(() => {
      this.cribadoId()
      untracked(() => {
        this.hecho.set(null)
        void this.cargar()
      })
    })
  }

  protected async cargar(): Promise<void> {
    const esta = ++this.ultima
    this.carga.set({ tipo: 'cargando' })
    try {
      const coincidencia = await this.acciones.ver(this.cribadoId())
      const expediente = await this.acciones.verExpediente(coincidencia.socioId)
      if (esta === this.ultima) this.carga.set({ tipo: 'lista', coincidencia, expediente })
    } catch (x) {
      if (esta === this.ultima) this.carga.set({ tipo: 'error', error: traducirError(x) })
    }
  }
}
