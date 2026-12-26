import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import type { Observable } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { BorradoDeDatos } from './borrado-de-datos'
import { crearAtencionDeDerechos, estaAbierta, situacion, type DerechoAtendido, type DetalleDeDerecho, type EntradaBorradoDeDatos, type EntradaRespuestaDeDerecho } from '../dominio/cu07-derechos'
import { ResponderDerecho } from './responder-derecho'
import { textosDerechos } from './textos'

type Carga = { tipo: 'cargando' } | { tipo: 'lista'; pedido: DetalleDeDerecho } | { tipo: 'error'; error: ErrorTraducido }

/**
 * CU-07 · un pedido sobre datos personales: lo que se pidió, el plazo y qué hacer. Abrirlo deja rastro. Después de cada acto se
 * vuelve a leer: se muestra lo que quedó, no lo que se esperaba. Ocultar un botón no protege: el servidor vuelve a exigirlo.
 */
@Component({
  selector: 'ap-pantalla-de-derecho',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, BorradoDeDatos, CabeceraDePagina, ChipEstado, Esqueleto, EstadoDeError, EstadoVacio, Fecha, Icono, ResponderDerecho, RouterLink],
  styleUrl: './derechos.css',
  template: `
    <section class="pantalla" [attr.aria-busy]="carga().tipo === 'cargando'">
      <a class="volver" routerLink="/cumplimiento/derechos"><ap-icono nombre="flechaIzquierda" tamano="s4" />{{ t.volver }}</a>
      @let c = carga();
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="c.tipo === 'lista' ? (tipos[c.pedido.tipo] ?? c.pedido.tipo) : textos.lista.titulo" />
      <div aria-live="polite">@if (hecho()) { <ap-alerta tono="ok">{{ hecho() }}</ap-alerta> }</div>
      @if (rechazo()) { <ap-alerta tono="error" role="alert">{{ rechazo() }}</ap-alerta> }
      @switch (c.tipo) {
        @case ('cargando') { <ap-esqueleto [lineas]="8" [etiqueta]="t.cargando" /> }
        @case ('error') {
          @if (c.error.estado === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" /> }
          @else if (c.error.codigo === 'AP-CU07-05') { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.noExisteAyuda" /> }
          @else { <ap-estado-de-error [titulo]="t.error" [mensaje]="c.error.mensaje" [trazaId]="c.error.trazaId" (reintentar)="cargar()" /> }
        }
        @case ('lista') {
          @let d = c.pedido;
          @let s = situacion({ estado: d.estado, borradoAprobado: d.borradoAprobado, vence: d.vence, esperaConfirmacion: d.esperaConfirmacion }, ahora);
          <section class="tarjeta" aria-labelledby="t-pedido">
            <h2 id="t-pedido">{{ t.pedido }}</h2>
            <p><ap-chip-estado [tono]="s.tono">{{ s.texto }}</ap-chip-estado></p>
            <p class="texto">{{ d.descripcion }}</p>
            <p class="detalle">{{ t.recibida }} <ap-fecha [iso]="d.recibidaEn" /> · {{ t.vence }} <ap-fecha [iso]="d.vence" [conHora]="false" /></p>
            <p class="detalle">{{ t.persona }}: {{ d.titularId }}</p>
            <p class="detalle">{{ t.plazo }} {{ t.rastro }}</p>
            @if (d.respuesta) { <h3>{{ t.respuesta }}</h3> <p class="texto">{{ d.respuesta }}</p> }
            @if (d.notaInterna) { <h3>{{ t.nota }}</h3> <p class="texto">{{ d.notaInterna }}</p> }
          </section>
          @if (abierta() && d.esPropia) { <ap-alerta tono="info">{{ t.propia }}</ap-alerta> }
          @else if (abierta()) {
            @if (d.tipo === 'CANCELACION') {
              <section class="tarjeta" aria-labelledby="t-borrado">
                <h2 id="t-borrado">{{ textos.borrado.titulo }}</h2>
                <ap-borrado-de-datos [pedido]="d" [enviando]="enviando()" (proponer)="proponer($event)" (confirmar)="confirmar()" (descartar)="descartar()" />
              </section>
            }
            @if (d.tipo !== 'CANCELACION' || !d.motivoDelBorrado) {
              <section class="tarjeta" aria-labelledby="t-responder">
                <h2 id="t-responder">{{ d.tipo === 'CANCELACION' ? textos.borrado.rechazarEnCambio : textos.responder.titulo }}</h2>
                <ap-responder-derecho [posibles]="d.respuestasPosibles" [secundario]="d.tipo === 'CANCELACION'" [enviando]="enviando()" (responder)="responder($event)" />
              </section>
            }
          }
        }
      }
    </section>
  `,
})
export class PantallaDeDerecho {
  readonly solicitudId = input.required<string>()
  protected readonly textos = textosDerechos
  protected readonly t = textosDerechos.detalle
  protected readonly tipos = textosDerechos.tipos
  protected readonly situacion = situacion
  protected readonly ahora = new Date().toISOString()
  private readonly api = crearAtencionDeDerechos()
  protected readonly carga = signal<Carga>({ tipo: 'cargando' })
  protected readonly hecho = signal('')
  protected readonly rechazo = signal('')
  protected readonly enviando = signal(false)
  protected readonly abierta = computed(() => {
    const c = this.carga()
    return c.tipo === 'lista' && estaAbierta(c.pedido.estado)
  })
  private ultima = 0

  constructor() {
    inject(ExplicadorDeVista).fijar(textosDerechos.lista.proposito)
    effect(() => {
      this.solicitudId()
      untracked(() => this.cargar())
    })
  }

  protected cargar(): void {
    const esta = ++this.ultima
    this.carga.set({ tipo: 'cargando' })
    this.leer(esta)
  }

  private leer(esta: number): void {
    this.api.abrir(this.solicitudId()).subscribe({
      next: (pedido) => esta === this.ultima && this.carga.set({ tipo: 'lista', pedido }),
      error: (error: ErrorTraducido) => esta === this.ultima && this.carga.set({ tipo: 'error', error }),
    })
  }

  protected responder(cuerpo: EntradaRespuestaDeDerecho): void {
    this.actuar(this.api.responder(this.solicitudId(), cuerpo), textosDerechos.responder.hecho)
  }

  protected proponer(cuerpo: EntradaBorradoDeDatos): void {
    this.actuar(this.api.proponer(this.solicitudId(), cuerpo), textosDerechos.borrado.propuesto)
  }

  protected confirmar(): void {
    this.actuar(this.api.confirmar(this.solicitudId()), textosDerechos.borrado.confirmado)
  }

  protected descartar(): void {
    this.actuar(this.api.descartar(this.solicitudId()), textosDerechos.borrado.descartado)
  }

  private actuar(accion: Observable<DerechoAtendido>, hecho: string): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.hecho.set('')
    this.rechazo.set('')
    accion.subscribe({
      next: () => {
        this.enviando.set(false)
        this.hecho.set(hecho)
        this.leer(++this.ultima)
      },
      // Lo escrito queda: solo se vuelve a leer si el pedido cambió mientras tanto.
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.rechazo.set(e.mensaje)
        if (e.codigo === 'AP-CU07-05') this.leer(++this.ultima)
      },
    })
  }
}
