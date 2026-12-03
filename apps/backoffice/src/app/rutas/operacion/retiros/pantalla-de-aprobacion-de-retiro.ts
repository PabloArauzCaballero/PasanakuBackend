import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal, untracked } from '@angular/core'
import { Router } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { Sesion } from '../../../nucleo/sesion'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { ataduraDeRetiro, crearAprobarRetiro, MOTIVO_MAXIMO_RETIRO, rechazoDeRetiro, type DesenlaceDeRetiro, type EntradaAprobacionRetiro, type SalidaAprobacionRetiro } from './dominio/cu11-aprobacion-de-retiro'
import { BusquedaDeRetiro } from './dominio/cu11-retiros-en-revision'
import { montoComoSeVe } from '../comun/como-se-ve'
import { ResumenDeRetiro } from './resumen-de-retiro'
import { textosRetiros } from './textos'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

type Envio = 'inactivo' | 'enviando' | 'confirmado' | 'sinConfirmar' | 'rechazado'

/** CU-11 · la segunda firma de un retiro (`RETIRO_APROBAR`), con step-up v2 atado al desenlace, la orden y lo solicitado (B-59). */
@Component({
  selector: 'ap-pantalla-de-aprobacion-de-retiro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, Campo, CampoDeFirma, DialogoDeConfirmacion, GrupoRadio, ResumenDeRetiro],
  template: `
    <section class="pantalla" aria-labelledby="titulo-retiro">
      <ap-cabecera-de-pagina id="titulo-retiro" eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito">
        <ap-boton acciones variante="secundario" icono="flechaIzquierda" (pulsado)="volver()">{{ t.volverABandeja }}</ap-boton>
      </ap-cabecera-de-pagina>
      @if (!ordenId()) { <p class="aviso">{{ t.sinListado }}</p> }
      <div class="cuerpo" [class.con-resumen]="busqueda() !== 'inactiva'">
      @switch (busqueda()) {
        @case ('cargando') { <p class="tarjeta" role="status">{{ d.cargando }}</p> }
        @case ('noEsta') { <ap-alerta class="tarjeta" tono="aviso">{{ d.noEsta }}</ap-alerta> }
        @case ('sinUbicar') { <div class="tarjeta"><ap-alerta tono="aviso">{{ d.sinUbicar }}</ap-alerta><ap-boton variante="secundario" (pulsado)="buscar()">{{ d.reintentar }}</ap-boton></div> }
        @case ('error') { <div class="tarjeta"><ap-alerta tono="error">{{ d.error }}</ap-alerta><ap-boton variante="secundario" (pulsado)="buscar()">{{ d.reintentar }}</ap-boton></div> }
        @case ('hallada') { @if (resumen(); as r) { <ap-resumen-de-retiro class="tarjeta" [retiro]="r" [attr.aria-label]="t.resumen" /> } }
      }
      <div class="tarjeta">
      @if (resultado(); as r) {
        <ap-alerta [tono]="r.estado === 'AUTORIZADA' ? 'ok' : 'info'">
          {{ r.estado === 'AUTORIZADA' ? t.confirmadaAutorizada : t.confirmadaRechazada }}
          <span class="traza">{{ t.aprobadaPor }} {{ r.aprobadaPor }}</span>
        </ap-alerta>
        <!-- Con la orden fijada por la ruta, «Volver a la bandeja» ya está en la cabecera. -->
        @if (!ordenId()) { <div class="acciones"><ap-boton variante="secundario" icono="mas" (pulsado)="otra()">{{ t.otra }}</ap-boton></div> }
      } @else {
        @if (!puedeAprobar()) {
          <ap-alerta tono="info">{{ t.sinPermiso }}</ap-alerta>
        }
        @if (sinRed()) {
          <ap-alerta tono="aviso">{{ t.sinConexion }}</ap-alerta>
        }
        @if (envio() === 'sinConfirmar') {
          <ap-alerta tono="aviso" [titulo]="t.sinConfirmar">{{ t.sinConfirmarAyuda }}</ap-alerta>
        }
        @if (avisoDelServidor(); as mensaje) {
          <ap-alerta tono="error">{{ mensaje }}</ap-alerta>
        }

        <form (submit)="$event.preventDefault(); revisar()" novalidate>
          <ap-campo [etiqueta]="t.ordenEtiqueta" [ayuda]="t.ordenAyuda" [error]="errorOrden()" [deshabilitado]="bloqueado() || !!ordenId() || firma.conEvidencia()" [(valor)]="ordenEscrita" />
          <fieldset class="bloque" [disabled]="bloqueado() || firma.conEvidencia()">
            <ap-grupo-radio [etiqueta]="t.desenlaceEtiqueta" [opciones]="opciones" [(elegido)]="desenlace" />
          </fieldset>
          @if (errorDesenlace()) {
            <p class="error-campo" role="alert">{{ errorDesenlace() }}</p>
          }
          @if (desenlace() === 'AUTORIZADA') {
            <p class="advertencia">{{ t.advertenciaAutorizar }}</p>
          } @else if (desenlace() === 'RECHAZADA') {
            <p class="advertencia">{{ t.advertenciaRechazar }}</p>
          }
          <ap-campo [etiqueta]="t.motivoEtiqueta" [ayuda]="t.motivoAyuda" [error]="errorMotivo()" [deshabilitado]="bloqueado() || firma.conEvidencia()" [(valor)]="motivo" />
          <ap-campo-de-firma [firma]="firma" [etiqueta]="t.stepUp.etiqueta" [ayuda]="t.stepUp.ayuda" [deshabilitado]="bloqueado()" />
          <div class="acciones">
            @if (propia()) { <p class="advertencia" role="status">{{ t.bandeja.propia }}</p> }
            <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="envio() === 'enviando'" [deshabilitado]="bloqueado() || propia()">
              {{ envio() === 'sinConfirmar' ? t.reintentar : envio() === 'enviando' ? t.resolviendo : t.resolver }}
            </ap-boton>
          </div>
        </form>
      }
      </div>
      </div>
      <ap-dialogo-de-confirmacion [titulo]="desenlace() === 'RECHAZADA' ? d.confirmarRechazar : d.confirmarAutorizar" [descripcion]="textoDeConfirmacion()" [textoDeConfirmar]="desenlace() === 'RECHAZADA' ? t.rechazar : t.autorizar" [textoDeCancelar]="d.cancelar" [destructivo]="desenlace() === 'RECHAZADA'" [cargando]="bloqueado()" [abierto]="confirmando()" (abiertoChange)="$event || confirmando.set(false)" (confirmar)="enviar()" />
    </section>
  `,
  styleUrl: './pantalla-de-aprobacion-de-retiro.css',
})
export class PantallaDeAprobacionDeRetiro {
  protected readonly t = textosRetiros
  private readonly sesion = inject(Sesion)
  private readonly aprobar = crearAprobarRetiro()
  private readonly router = inject(Router)
  /** `retiros/:ordenId` (enlace profundo o fila de la bandeja): la orden llega fijada por la ruta. */
  readonly ordenId = input<string | undefined>(undefined)
  /** UX-P-01 · la orden que se decide, del SERVIDOR (nunca del estado de navegación: un enlace directo no lo trae). */
  protected readonly d = textosRetiros.detalle
  private readonly orden = new BusquedaDeRetiro()
  protected readonly resumen = this.orden.retiro
  protected readonly busqueda = this.orden.estado
  protected readonly confirmando = signal(false)
  protected readonly propia = computed(() => this.resumen()?.puedeDecidir === false) // R4-16: la pidió quien mira (el servidor: AP-CU11-10)
  protected readonly textoDeConfirmacion = computed(() => {
    const neto = montoComoSeVe(this.resumen()?.neto)
    return (this.desenlace() === 'RECHAZADA' ? this.d.textoRechazar : this.d.textoAutorizar).replace('{neto}', neto)
  })

  protected readonly opciones: OpcionDeRadio[] = [
    { valor: 'AUTORIZADA', texto: this.t.autorizar },
    { valor: 'RECHAZADA', texto: this.t.rechazar },
  ]
  protected readonly ordenEscrita = signal('')
  protected readonly desenlace = signal<string | null>(null)
  protected readonly motivo = signal('')
  protected readonly errorOrden = signal('')
  protected readonly errorDesenlace = signal('')
  protected readonly errorMotivo = signal('')
  protected readonly firma = new FirmaAtada()
  protected readonly envio = signal<Envio>('inactivo')
  protected readonly avisoDelServidor = signal('')
  protected readonly resultado = signal<SalidaAprobacionRetiro | null>(null)
  protected readonly sinRed = senalDeRed()
  protected readonly puedeAprobar = computed(() => this.sesion.puede('RETIRO_APROBAR'))
  protected readonly bloqueado = computed(() => this.envio() === 'enviando')

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    effect(() => {
      const orden = this.ordenId()
      // Solo `ordenId` dispara: la búsqueda lee otras señales y no debe re-disparar el efecto.
      if (orden) untracked(() => (this.ordenEscrita.set(orden), void this.buscar()))
    })
  }

  protected volver(): void {
    void this.router.navigateByUrl('/operacion/retiros')
  }

  /** Trae la orden escrita desde la bandeja del servidor; sin encontrarla no hay nada que decidir. */
  protected buscar(): Promise<boolean> {
    return this.orden.buscar(this.ordenEscrita().trim().toLowerCase())
  }

  /** Submit: valida, muestra lo que se decide (leído del servidor) y pide confirmación con el monto neto. */
  protected async revisar(): Promise<void> {
    if (this.bloqueado() || !this.validar()) return
    if (await this.buscar()) this.confirmando.set(true)
  }

  protected enviar(): void {
    const retiro = this.resumen()
    if (this.bloqueado() || !this.validar() || !retiro) return
    const orden = this.ordenEscrita().trim().toLowerCase()
    const desenlace = this.desenlace() as DesenlaceDeRetiro
    const motivo = this.motivo().trim()
    this.envio.set('enviando')
    this.avisoDelServidor.set('')
    const entrada = (evidenciaMfa: string): EntradaAprobacionRetiro => (motivo ? { desenlace, motivo, evidenciaMfa } : { desenlace, evidenciaMfa }) // sin `motivo` vacío: el servidor rechaza campos que no declara
    this.firma.firmar(ataduraDeRetiro(retiro, desenlace), (evidencia) => this.aprobar(orden, entrada(evidencia))).subscribe({
      next: (r) => {
        this.firma.confirmada()
        this.resultado.set(r)
        this.envio.set('confirmado')
        this.confirmando.set(false)
      },
      error: (e: unknown) => this.alFallar(e),
    })
  }

  private validar(): boolean {
    this.errorOrden.set(UUID.test(this.ordenEscrita().trim()) ? '' : this.t.ordenError)
    this.errorDesenlace.set(this.desenlace() ? '' : this.t.desenlaceRequerido)
    this.errorMotivo.set(this.motivo().trim().length > MOTIVO_MAXIMO_RETIRO ? this.t.motivoLargo : '')
    const codigoOk = this.firma.validar(this.t.stepUp.requerido)
    return !this.errorOrden() && !this.errorDesenlace() && !this.errorMotivo() && codigoOk
  }

  /** Sin respuesta NO es «no pasó»: pudo registrarse. Todo lo escrito se conserva (`FirmaAtada.fallo`). */
  private alFallar(e: unknown): void {
    this.confirmando.set(false)
    const d = this.firma.fallo(e, rechazoDeRetiro, this.t.stepUp.ataduraLocal)
    this.envio.set(d.tipo)
    if (d.aviso) this.avisoDelServidor.set(d.aviso)
  }

  protected otra(): void {
    this.resultado.set(null)
    this.envio.set('inactivo')
    this.ordenEscrita.set('')
    this.desenlace.set(null)
    this.motivo.set('')
    this.firma.limpiar()
  }
}
