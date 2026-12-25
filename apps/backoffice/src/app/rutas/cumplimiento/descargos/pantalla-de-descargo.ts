import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Icono } from '@aportaya/ui/icono/icono'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { crearConsultarExpediente, sePuedeResolver, type SalidaResolucionDescargo, type VistaDeExpediente } from './dominio/descargos'
import { FichaDelExpediente } from './ficha-del-expediente'
import { FormularioDeResolucion } from './formulario-de-resolucion'
import { textosDescargos } from './textos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; expediente: VistaDeExpediente } | { tipo: 'error'; error: ErrorTraducido }
const T = textosDescargos.detalle

/**
 * P-12 · el expediente de un descargo con su argumento y su evidencia, y debajo la resolución. Resolver sin leer decide a
 * ciegas (regla 91.4): el formulario solo se ofrece cuando el expediente cargó y su descargo sigue sin resolver.
 * Cuatro estados: cargando, con datos, vacío (sin descargo: orienta a volver) y error (403 / 404 / reintentable).
 */
@Component({
  selector: 'ap-pantalla-de-descargo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, Esqueleto, EstadoDeError, EstadoVacio, FichaDelExpediente, FormularioDeResolucion, Icono, RouterLink],
  styleUrl: './descargos.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando'">
      <a class="volver" routerLink="/cumplimiento/descargos"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="proposito" />
      @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="8" [etiqueta]="t.cargando" /> }
        @case ('error') {
          @if (c.error.estado === 403) {
            <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" />
          } @else if (c.error.estado === 404) {
            <ap-estado-vacio [titulo]="t.noExiste" explicacion="El enlace puede estar vencido o el expediente fue cerrado. Volvé a la bandeja y abrí el caso desde ahí." />
          } @else {
            <ap-estado-de-error [titulo]="t.errorTitulo" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" />
          }
        }
        @case ('lista') {
          <ap-ficha-del-expediente [expediente]="c.expediente" />
          @if (c.expediente.descargo === null) {
            <ap-estado-vacio [titulo]="t.sinDescargo" explicacion="La persona todavía no presentó su descargo. Mientras corra el plazo no se puede resolver; el plazo restante figura en el expediente." />
          } @else if (resoluble()) {
            <ap-formulario-de-resolucion [expedienteId]="expedienteId()" (resuelto)="alResolver($event)" />
          } @else {
            <ap-alerta tono="info">{{ t.yaResuelto }}</ap-alerta>
          }
        }
      }
    </section>
  `,
})
export class PantallaDeDescargo {
  readonly expedienteId = input.required<string>()
  protected readonly t = T
  protected readonly proposito = textosDescargos.lista.proposito
  private readonly consultar = crearConsultarExpediente()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly recibo = signal('')
  protected readonly resoluble = computed(() => {
    const c = this.carga()
    return c.tipo === 'lista' && c.expediente.descargo !== null && sePuedeResolver(c.expediente.descargo.estado)
  })
  private ultima = 0

  constructor() {
    inject(ExplicadorDeVista).fijar(this.proposito)
    effect(() => {
      this.expedienteId()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    const esta = ++this.ultima
    this.carga.set({ tipo: 'cargando' })
    this.consultar(this.expedienteId()).subscribe({
      next: (expediente) => esta === this.ultima && this.carga.set({ tipo: 'lista', expediente }),
      error: (x: unknown) => esta === this.ultima && this.carga.set({ tipo: 'error', error: traducirError(x) }),
    })
  }

  /** La decisión ya está guardada: se vuelve a leer el expediente para mostrar lo que quedó, no lo que se esperaba. */
  protected alResolver(salida: SalidaResolucionDescargo): void {
    this.recibo.set(textosDescargos.resolver.hecho[salida.estadoDelDescargo])
    this.cargar()
  }
}
