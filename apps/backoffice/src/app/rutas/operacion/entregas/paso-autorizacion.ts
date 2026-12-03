import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Monto } from '@aportaya/ui/monto/monto'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { Sesion } from '../../../nucleo/sesion'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import { montoComoSeVe } from '../comun/como-se-ve'
import { ConsultaDeEntrega } from './dominio/consulta-de-entrega'
import { ataduraDeEntrega, crearMesaDeEntrega, ES_UUID, type SalidaAutorizacion, type SalidaFondeoDelPozo } from './dominio/cu22-cu28-mesa-de-entrega'
import { EnvioDeMesa } from './dominio/envio-de-mesa'
import { EntregaAFirmar } from './entrega-a-firmar'
import { textosEntregas } from './textos'

/**
 * Paso 2 · `autorizarEntrega` (CU-22, permiso ENTREGA_AUTORIZAR). B-59: antes de confirmar se trae la entrega del
 * servidor y la firma (step-up v2) se ata a ella y a su neto; el cuerpo lleva solo `evidenciaMfa`. Sin clave de
 * idempotencia (el contrato no la declara): repetirla devuelve 422 AP-CU22-03 («ya no admite el cambio»).
 * El permiso se muestra, no se usa para ocultar: el 403 real lo decide el servidor.
 */
@Component({
  selector: 'ap-paso-autorizacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, CampoDeFirma, DialogoDeConfirmacion, EntregaAFirmar, Monto],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="ayuda">{{ t.ayuda }}</p>
    <ap-alerta tono="aviso">{{ limites }}</ap-alerta>
    @if (fondeo(); as f) { @if (f.entregaId === entrega().trim().toLowerCase()) { <p class="fila"><span>{{ pozoTexto }}</span> <ap-monto [monto]="f.pozo.monto" [moneda]="f.pozo.moneda" [etiqueta]="pozoTexto" /></p> } }
    @if (!puede()) { <ap-alerta tono="info">{{ t.sinPermiso }}</ap-alerta> }
    @if (sinRed()) { <ap-alerta tono="aviso">{{ c.sinConexion }}</ap-alerta> }
    @if (envio.estado() === 'sinConfirmar') { <ap-alerta tono="aviso" [titulo]="c.sinConfirmar">{{ c.sinConfirmarAyuda }}</ap-alerta> }
    @if (envio.aviso(); as aviso) { <ap-alerta tono="error">{{ aviso }}</ap-alerta> }

    @if (envio.resultado(); as r) {
      <ap-alerta tono="ok">{{ t.hecha }}</ap-alerta>
      <dl class="datos">
        <dt>{{ c2.entrega }}</dt><dd><code class="id">{{ r.entregaId }}</code></dd>
        <dt>{{ t.autorizadaPor }}</dt><dd><code class="id">{{ r.autorizadaPor }}</code> @if (r.autorizadaPor === sujeto()) { ({{ t.vos }}) }</dd>
      </dl>
      <div class="acciones"><ap-boton variante="primario" icono="flechaDerecha" (pulsado)="autorizada.emit(r)">{{ t.seguir }}</ap-boton></div>
    } @else {
      <form (submit)="$event.preventDefault(); revisar()" novalidate>
        <ap-campo [etiqueta]="t.entrega" [ayuda]="c.uuidAyuda" [error]="errorEntrega()" [deshabilitado]="envio.bloqueado() || firma.conEvidencia()" [valor]="entrega()" (valorChange)="escribir($event)" autocompletar="off" />
        <ap-entrega-a-firmar [consulta]="consulta" paso="autorizar" (reintentar)="revisar()" />
        <ap-campo-de-firma [firma]="firma" [etiqueta]="f.etiqueta" [ayuda]="f.ayuda" [deshabilitado]="envio.bloqueado()" />
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="envio.bloqueado()" [deshabilitado]="envio.bloqueado()">
            {{ envio.estado() === 'sinConfirmar' ? c.reintentar : envio.bloqueado() ? t.enviando : t.enviar }}
          </ap-boton>
        </div>
      </form>
    }
    <ap-dialogo-de-confirmacion [titulo]="t.confirmarTitulo" [descripcion]="t.confirmarTexto + ' ' + t.entrega + ': ' + entrega().trim().toLowerCase() + ' · ' + f.neto + ': ' + neto() + '.'" [textoDeConfirmar]="t.confirmar" [textoDeCancelar]="c.cancelar" [cargando]="envio.bloqueado()" [abierto]="envio.dialogoAbierto()" (abiertoChange)="$event || envio.cancelar()" (confirmar)="autorizar()" />
  `,
  styleUrl: './paso.css',
})
export class PasoAutorizacion {
  protected readonly t = textosEntregas.autorizacion
  protected readonly c = textosEntregas.comun
  protected readonly f = textosEntregas.firma
  protected readonly c2 = textosEntregas.fondeo
  /** La entrega que dejó el paso anterior o el enlace (`?entrega=`); se puede escribir otra. */
  readonly entregaInicial = input<string | null>(null)
  /** El fondeo de esta sesión (respuesta del servidor), si lo hubo: su pozo se muestra solo si es la misma entrega. */
  readonly fondeo = input<SalidaFondeoDelPozo | null>(null)
  protected readonly limites = textosEntregas.limitesDelServidor
  protected readonly pozoTexto = textosEntregas.pozoDelFondeo
  readonly autorizada = output<SalidaAutorizacion>()
  private readonly mesa = crearMesaDeEntrega()
  protected readonly consulta = new ConsultaDeEntrega(this.mesa.consultar)
  protected readonly firma = new FirmaAtada()
  protected readonly neto = computed(() => montoComoSeVe(this.consulta.vista()?.neto))
  private readonly sesion = inject(Sesion)
  protected readonly envio = new EnvioDeMesa<SalidaAutorizacion>()
  protected readonly sinRed = senalDeRed()
  protected readonly puede = computed(() => this.sesion.puede('ENTREGA_AUTORIZAR'))
  protected readonly sujeto = this.sesion.sujeto
  protected readonly entrega = signal('')
  private readonly errorLocal = signal('')
  protected readonly errorEntrega = computed(() => this.errorLocal() || this.envio.erroresDelServidor()['entregaId'] || '')

  constructor() {
    effect(() => {
      const inicial = this.entregaInicial()
      if (inicial) this.entrega.set(inicial)
    })
  }

  protected escribir(valor: string): void {
    this.entrega.set(valor)
    this.errorLocal.set('')
    this.envio.olvidarError('entregaId')
    this.consulta.olvidar()
  }

  /** Valida, trae del servidor lo que se firma (su neto) y recién entonces pide confirmación. */
  protected async revisar(): Promise<void> {
    this.errorLocal.set(ES_UUID.test(this.entrega().trim()) ? '' : this.c.uuidError)
    const codigoOk = this.firma.validar(this.f.requerido)
    if (this.errorLocal() || !codigoOk || this.envio.bloqueado()) return
    if (await this.consulta.cargar(this.entrega().trim().toLowerCase())) this.envio.pedirConfirmacion()
  }

  protected autorizar(): void {
    const v = this.consulta.vista()
    if (!v) return
    this.envio.enviarFirmado(this.firma, ataduraDeEntrega(v, 'AUTORIZAR_ENTREGA'), (e) => this.mesa.autorizar(v.entregaId, e), this.f.ataduraLocal, () => void this.consulta.releer())
  }
}
