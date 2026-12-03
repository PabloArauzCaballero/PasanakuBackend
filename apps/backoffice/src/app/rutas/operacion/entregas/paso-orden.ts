import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { Sesion } from '../../../nucleo/sesion'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import { montoComoSeVe } from '../comun/como-se-ve'
import { ConsultaDeEntrega } from './dominio/consulta-de-entrega'
import { ataduraDeEntrega, crearMesaDeEntrega, ES_UUID, GLOSA_MAXIMA, type EntradaOrdenDesembolso, type SalidaOrdenDesembolso } from './dominio/cu22-cu28-mesa-de-entrega'
import { EnvioDeMesa } from './dominio/envio-de-mesa'
import { EntregaAFirmar } from './entrega-a-firmar'
import { textosDesembolsos } from '../desembolsos/textos'
import { textosEntregas } from './textos'

const IDS = ['entregaId', 'proveedorId', 'cuentaDestinoId'] as const
type Id = (typeof IDS)[number]

/**
 * Paso 3 · `emitirOrdenDesembolso` (CU-28, permiso ENTREGA_EJECUTAR). Separación de funciones: si en esta misma sesión
 * la persona autorizó la entrega, la pantalla no le deja emitir (quien autoriza no paga). Es comodidad de la interfaz:
 * el servidor no compara hoy al emisor con el autorizador (riesgo R1 del plan, registrado para `entregas`).
 * B-59: la orden se firma con step-up v2 atado a la entrega y a su neto, leídos del servidor antes de confirmar.
 */
@Component({
  selector: 'ap-paso-orden',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, CampoDeFirma, Casilla, DialogoDeConfirmacion, EntregaAFirmar, RouterLink],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="ayuda">{{ t.ayuda }}</p>
    <ap-alerta tono="aviso">{{ limites }}</ap-alerta>
    @if (!puede()) { <ap-alerta tono="info">{{ t.sinPermiso }}</ap-alerta> }
    @if (autorizoEstaSesion()) { <ap-alerta tono="aviso">{{ t.segregacion }}</ap-alerta> }
    @if (sinRed()) { <ap-alerta tono="aviso">{{ c.sinConexion }}</ap-alerta> }
    @if (envio.estado() === 'sinConfirmar') { <ap-alerta tono="aviso" [titulo]="c.sinConfirmar">{{ c.sinConfirmarAyuda }}</ap-alerta> }
    @if (envio.aviso(); as aviso) { <ap-alerta tono="error">{{ aviso }}</ap-alerta> }

    @if (envio.resultado(); as r) {
      <ap-alerta tono="ok">{{ r.esNueva ? t.nueva : t.repetida }} {{ cierre }}</ap-alerta>
      <dl class="datos">
        <dt>{{ t.ordenId }}</dt><dd><code class="id">{{ r.ordenId }}</code></dd>
        <dt>{{ t.estado }}</dt><dd>{{ estadoDe(r) }}</dd>
        <dt>{{ t.intentos }}</dt><dd>{{ r.intentos }}</dd>
      </dl>
      <div class="acciones"><a class="enlace" routerLink="/operacion/desembolsos">{{ irADesembolsos }}</a></div>
    } @else {
      <form (submit)="$event.preventDefault(); revisar()" novalidate>
        <div class="rejilla">
          @for (id of IDS; track id) {
            <ap-campo [etiqueta]="t.campos[id]" [ayuda]="c.uuidAyuda" [error]="errorDe(id)" [deshabilitado]="envio.bloqueado()" [valor]="valores[id]()" (valorChange)="escribir(id, $event)" autocompletar="off" />
          }
        </div>
        <ap-campo [etiqueta]="t.glosa" [ayuda]="t.glosaAyuda" [error]="errorDe('glosa')" [deshabilitado]="envio.bloqueado()" [valor]="glosa()" (valorChange)="escribirGlosa($event)" />
        <div>
          <ap-casilla [deshabilitada]="envio.bloqueado()" [marcada]="retenido()" (marcadaChange)="marcar($event)">{{ t.retenido }}</ap-casilla>
          <p class="nota">{{ t.retenidoAyuda }}</p>
          @if (errorDe('saldoRetenido'); as e) { <p class="error-campo" role="alert">{{ e }}</p> }
        </div>
        <ap-entrega-a-firmar [consulta]="consulta" paso="emitir" (reintentar)="revisar()" />
        <ap-campo-de-firma [firma]="firma" [etiqueta]="f.etiqueta" [ayuda]="f.ayuda" [deshabilitado]="envio.bloqueado()" />
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="envio.bloqueado()" [deshabilitado]="envio.bloqueado() || autorizoEstaSesion()">
            {{ envio.estado() === 'sinConfirmar' ? c.reintentar : envio.bloqueado() ? t.enviando : t.enviar }}
          </ap-boton>
        </div>
      </form>
    }
    <ap-dialogo-de-confirmacion [titulo]="t.confirmarTitulo" [descripcion]="textoDeConfirmacion()" [textoDeConfirmar]="t.confirmar" [textoDeCancelar]="c.cancelar" [cargando]="envio.bloqueado()" [abierto]="envio.dialogoAbierto()" (abiertoChange)="$event || envio.cancelar()" (confirmar)="emitir()" />
  `,
  styleUrl: './paso.css',
  styles: `.enlace { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); }`,
})
export class PasoOrden {
  protected readonly t = textosEntregas.orden
  protected readonly c = textosEntregas.comun
  protected readonly f = textosEntregas.firma
  protected readonly cierre = textosEntregas.cierreAutomatico
  protected readonly limites = textosEntregas.limitesDelServidor
  protected readonly irADesembolsos = textosEntregas.irADesembolsos
  protected readonly IDS = IDS
  readonly entregaInicial = input<string | null>(null)
  /** Quién autorizó, si fue en esta sesión de la mesa (`autorizadaPor` del paso 2). */
  readonly autorizadaPor = input<string | null>(null)
  private readonly mesa = crearMesaDeEntrega()
  protected readonly consulta = new ConsultaDeEntrega(this.mesa.consultar)
  protected readonly firma = new FirmaAtada()
  private readonly sesion = inject(Sesion)
  protected readonly envio = new EnvioDeMesa<SalidaOrdenDesembolso>()
  protected readonly sinRed = senalDeRed()
  protected readonly puede = computed(() => this.sesion.puede('ENTREGA_EJECUTAR'))
  protected readonly autorizoEstaSesion = computed(() => !!this.autorizadaPor() && this.autorizadaPor() === this.sesion.sujeto())
  protected readonly valores = Object.fromEntries(IDS.map((id) => [id, signal('')])) as Record<Id, ReturnType<typeof signal<string>>>
  protected readonly glosa = signal('')
  /** R4-09 · el diálogo repite completos la entrega, el proveedor y la cuenta de destino que se van a mandar. */
  protected readonly textoDeConfirmacion = computed(() => `${this.t.confirmarTexto} ${IDS.map((id) => `${this.t.campos[id]}: ${this.valores[id]().trim().toLowerCase()}`).join(' · ')} · ${this.f.neto}: ${montoComoSeVe(this.consulta.vista()?.neto)}.`)
  protected readonly retenido = signal(false)
  private readonly erroresLocales = signal<Readonly<Record<string, string>>>({})

  constructor() {
    effect(() => {
      const inicial = this.entregaInicial()
      if (inicial) this.valores.entregaId.set(inicial)
    })
  }

  /** El estado de la orden en palabras, con los mismos textos de la bandeja de desembolsos. */
  protected estadoDe(r: SalidaOrdenDesembolso): string {
    const estados: Readonly<Record<string, string>> = textosDesembolsos.estados
    return estados[String(r.estado)] ?? String(r.estado)
  }

  protected errorDe(campo: string): string {
    return this.erroresLocales()[campo] || this.envio.erroresDelServidor()[campo] || ''
  }

  /** R4-18 · al cambiar un campo, sus errores (del cliente y del servidor) ya no describen lo escrito. */
  protected escribir(id: Id, valor: string): void {
    this.valores[id].set(valor)
    this.olvidar(id)
    if (id === 'entregaId') this.consulta.olvidar()
  }

  protected marcar(valor: boolean): void {
    this.retenido.set(valor)
    this.olvidar('saldoRetenido')
  }

  protected escribirGlosa(valor: string): void {
    this.glosa.set(valor)
    this.olvidar('glosa')
  }

  private olvidar(campo: string): void {
    this.erroresLocales.update((e) => ({ ...e, [campo]: '' }))
    this.envio.olvidarError(campo)
  }

  /** Valida, trae del servidor la entrega (su neto es lo que se firma) y recién entonces pide confirmación. */
  protected async revisar(): Promise<void> {
    if (this.autorizoEstaSesion() || this.envio.bloqueado()) return
    const errores: Record<string, string> = {}
    for (const id of IDS) if (!ES_UUID.test(this.valores[id]().trim())) errores[id] = this.c.uuidError
    const glosa = this.glosa().trim()
    if (!glosa) errores['glosa'] = this.t.glosaRequerida
    else if (glosa.length > GLOSA_MAXIMA) errores['glosa'] = this.t.glosaLarga
    if (!this.retenido()) errores['saldoRetenido'] = this.t.retenidoRequerido
    this.erroresLocales.set(errores)
    const codigoOk = this.firma.validar(this.f.requerido)
    if (Object.keys(errores).length || !codigoOk) return
    if (await this.consulta.cargar(this.valores.entregaId().trim().toLowerCase())) this.envio.pedirConfirmacion()
  }

  protected emitir(): void {
    const vista = this.consulta.vista()
    if (!vista) return
    const v = (id: Id) => this.valores[id]().trim().toLowerCase()
    const entrada: EntradaOrdenDesembolso = {
      entregaId: v('entregaId'),
      proveedorId: v('proveedorId'),
      cuentaDestinoId: v('cuentaDestinoId'),
      glosa: this.glosa().trim(),
      saldoRetenido: this.retenido(),
    }
    this.envio.enviarFirmado(this.firma, ataduraDeEntrega(vista, 'EMITIR_DESEMBOLSO'), (evidenciaMfa) => this.mesa.emitir({ ...entrada, evidenciaMfa }), this.f.ataduraLocal, () => void this.consulta.releer())
  }
}
