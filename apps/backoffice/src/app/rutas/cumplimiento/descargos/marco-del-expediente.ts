import { NgTemplateOutlet } from '@angular/common'
import { afterNextRender, ChangeDetectionStrategy, Component, contentChild, effect, ElementRef, inject, Injector, input, signal, TemplateRef, untracked, viewChild } from '@angular/core'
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
import { crearConsultarExpediente, type VistaDeExpediente } from './dominio/descargos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; expediente: VistaDeExpediente } | { tipo: 'error'; error: ErrorTraducido }
export type TextosDelMarco = { titulo: string; volver: string; cargando: string; errorTitulo: string; noExiste: string; sinPermiso: string }

/**
 * CU-25 · la lectura de un expediente de Cumplimiento (`consultarExpediente`): volver, título, recibo de lo decidido y los
 * estados cargando, sin acceso, no existe y error con reintento. Lo que se hace con el expediente ya leído lo pone cada
 * pantalla con `<ng-template let-expediente>`: así ninguna decisión se ofrece antes de leer (regla 91.4).
 */
@Component({
  selector: 'ap-marco-del-expediente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, Esqueleto, EstadoDeError, EstadoVacio, Icono, NgTemplateOutlet, RouterLink],
  styleUrl: './descargos.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando'">
      <a class="volver" [routerLink]="lista()"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ textos().volver }}</a>
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="textos().titulo" [descripcion]="proposito()" />
      <div #dicho class="dicho" tabindex="-1">
        @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
      </div>
      @let c = carga();
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="8" [etiqueta]="textos().cargando" /> }
        @case ('error') {
          @if (c.error.estado === 403) {
            <ap-estado-vacio motivo="porPermiso" [titulo]="textos().sinPermiso" />
          } @else if (c.error.estado === 404) {
            <ap-estado-vacio [titulo]="textos().noExiste" explicacion="El enlace puede estar vencido o el expediente fue cerrado. Volvé a la bandeja y abrí el caso desde ahí." />
          } @else {
            <ap-estado-de-error [titulo]="textos().errorTitulo" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" />
          }
        }
        @case ('lista') { <ng-container *ngTemplateOutlet="contenido(); context: { $implicit: c.expediente }" /> }
      }
    </section>
  `,
})
export class MarcoDelExpediente {
  readonly expedienteId = input.required<string>()
  readonly lista = input.required<string>()
  readonly proposito = input.required<string>()
  readonly textos = input.required<TextosDelMarco>()
  protected readonly contenido = contentChild.required<TemplateRef<{ $implicit: VistaDeExpediente }>>(TemplateRef)
  private readonly dicho = viewChild.required<ElementRef<HTMLElement>>('dicho')
  private readonly inyector = inject(Injector)
  private readonly consultar = crearConsultarExpediente()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly recibo = signal('')
  private ultima = 0

  constructor() {
    const explicador = inject(ExplicadorDeVista)
    effect(() => explicador.fijar(this.proposito()))
    effect(() => {
      this.expedienteId()
      untracked(() => {
        this.recibo.set('')
        this.cargar()
      })
    })
  }

  /** La decisión ya está guardada: se vuelve a leer el expediente para mostrar lo que quedó, no lo que se esperaba. */
  decidido(recibo: string): void {
    this.recibo.set(recibo)
    this.cargar()
    // El formulario se va: el foco pasa a lo que se dijo en vez de perderse en la página (regla 95.4.2).
    afterNextRender(() => this.dicho().nativeElement.focus(), { injector: this.inyector })
  }

  protected cargar(): void {
    const esta = ++this.ultima
    this.carga.set({ tipo: 'cargando' })
    this.consultar(this.expedienteId()).subscribe({
      next: (expediente) => esta === this.ultima && this.carga.set({ tipo: 'lista', expediente }),
      error: (x: unknown) => esta === this.ultima && this.carga.set({ tipo: 'error', error: traducirError(x) }),
    })
  }
}
