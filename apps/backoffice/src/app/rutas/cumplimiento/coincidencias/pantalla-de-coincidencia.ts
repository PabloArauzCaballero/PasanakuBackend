import { ChangeDetectionStrategy, Component, effect, inject, input, signal, untracked } from '@angular/core'
import { HttpClient } from '@angular/common/http'
import { RouterLink } from '@angular/router'
import { firstValueFrom } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Icono } from '@aportaya/ui/icono/icono'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import type { ExpedienteDeSocio } from '../../publicidad/socios/dominio/tipos'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { accionesDeCoincidencia, type CoincidenciaDeSocio, type Decision } from './dominio/coincidencias'
import { FichaDeLaCoincidencia } from './ficha-de-la-coincidencia'
import { FormularioDeDecision } from './formulario-de-decision'
import { textosCoincidencias } from './textos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; coincidencia: CoincidenciaDeSocio; expediente: ExpedienteDeSocio } | { tipo: 'error'; error: ErrorTraducido }

/**
 * CU-143 paso 6a · una coincidencia: el alta del negocio y, debajo, la decisión. Quien cargó o envió ese alta la mira y no la
 * decide (cuatro ojos; el servidor lo vuelve a exigir).
 */
@Component({
  selector: 'ap-pantalla-de-coincidencia',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, Esqueleto, EstadoDeError, EstadoVacio, FichaDeLaCoincidencia, FormularioDeDecision, Icono, RouterLink],
  styleUrl: './coincidencias.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando'">
      <a class="volver" routerLink="/cumplimiento/coincidencias"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="proposito" />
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
            @if (c.coincidencia.intervine) { <ap-alerta tono="info">{{ textos.errores.intervine }}</ap-alerta> }
            @else { <ap-formulario-de-decision [cribadoId]="cribadoId()" (decidido)="hecho.set($event)" /> }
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
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly hecho = signal<Decision | null>(null)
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
      const expediente = await firstValueFrom(this.http.get<ExpedienteDeSocio>(`${this.gateway}/socios/expedientes/${coincidencia.socioId}`))
      if (esta === this.ultima) this.carga.set({ tipo: 'lista', coincidencia, expediente })
    } catch (x) {
      if (esta === this.ultima) this.carga.set({ tipo: 'error', error: traducirError(x) })
    }
  }
}
