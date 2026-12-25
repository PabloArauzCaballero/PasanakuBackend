import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { accionesDeExpediente } from './dominio/expedientes'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { DecisionDeExpediente, ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.decision

/**
 * CU-143 · La decisión del expediente. Observar y rechazar exigen motivo (5–500, sin datos personales); aprobar pide
 * confirmación enumerando lo que pasa (el socio queda ACTIVO). Quien cargó algo del expediente no lo aprueba: la interfaz lo
 * avisa y no ofrece el botón, y el servidor igual lo rechaza (403 AP-CU143-06). Un 409 AP-CU143-05 trae faltantes:
 * la ficha se vuelve a pedir para listarlos al día. El motivo escrito queda si el envío falla.
 */
@Component({
  selector: 'ap-seccion-de-decision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, DialogoDeConfirmacion, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    @if (cargue()) { <ap-alerta tono="info">{{ t.cargadoPorVos }}</ap-alerta> }
    <div class="formulario">
      <ap-lista-de-opciones [etiqueta]="t.titulo" [opciones]="opciones()" [(valor)]="decision" />
      @if (decision() !== 'APROBAR') {
        <ap-area-de-texto [etiqueta]="t.motivo" [maximo]="500" [(valor)]="motivo" [error]="faltaMotivo() ? t.motivoObligatorio : errorDelMotivo()" />
      }
      <ap-error-de-envio [error]="general()" />
      <ap-boton variante="primario" [icono]="decision() === 'APROBAR' ? 'aprobar' : decision() === 'RECHAZAR' ? 'rechazar' : 'editar'" [cargando]="enviando()" [deshabilitado]="enviando()" (pulsado)="pedir()">{{ textoDelBoton() }}</ap-boton>
    </div>
    <ap-dialogo-de-confirmacion [titulo]="t.aprobar" [descripcion]="t.confirmarAprobar" [textoDeConfirmar]="t.aprobar" [cargando]="enviando()" [(abierto)]="confirmando" (confirmar)="enviar()" (cancelar)="confirmando.set(false)" />
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .formulario { display: grid; gap: var(--s3); max-width: 36rem; }
  `,
})
export class SeccionDeDecision {
  readonly expediente = input.required<ExpedienteDeSocio>()
  /** Tras el 200, o ante un 409 de faltantes: quien aloja vuelve a pedir el expediente. */
  /** El expediente como quedó; vacío si hay que volver a pedirlo. */
  readonly cambio = output<ExpedienteDeSocio | undefined>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  /** Quien abrió el expediente o cargó algo en él no lo aprueba (R-PUB-30). */
  protected readonly cargue = () => !!(this.expediente().cargadoPorMi || this.expediente().abiertoPorMi)
  protected readonly decision = signal<string>('OBSERVAR')
  protected readonly motivo = signal('')
  protected readonly faltaMotivo = signal(false)
  protected readonly enviando = signal(false)
  protected readonly confirmando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly general = () => errorGeneral(this.rechazo())
  protected readonly errorDelMotivo = () => errorDe(this.rechazo(), 'motivo')
  /** Quien cargó no ve «Aprobar» entre las opciones: la segregación de funciones también se respeta en la interfaz. */
  protected readonly opciones = () =>
    (['APROBAR', 'OBSERVAR', 'RECHAZAR'] as const)
      .filter((d) => d !== 'APROBAR' || !this.cargue())
      .map((d) => ({ valor: d, texto: t[d === 'APROBAR' ? 'aprobar' : d === 'OBSERVAR' ? 'observar' : 'rechazar'] }))
  protected readonly textoDelBoton = () => (this.decision() === 'APROBAR' ? t.aprobar : this.decision() === 'RECHAZAR' ? t.rechazar : t.observar)

  protected pedir(): void {
    if (this.enviando()) return
    if (this.decision() === 'APROBAR') return this.confirmando.set(true)
    this.faltaMotivo.set(this.motivo().trim().length < 5)
    if (!this.faltaMotivo()) void this.enviar()
  }

  async enviar(): Promise<void> {
    if (this.enviando()) return
    const decision = this.decision() as DecisionDeExpediente
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const quedo = await this.acciones.resolver(this.expediente().socioId, decision, decision === 'APROBAR' ? null : this.motivo().trim(), this.expediente().version ?? 0)
      this.confirmando.set(false)
      this.cambio.emit(quedo)
    } catch (e) {
      const r = traducirRechazo(e, 'archivo', decision === 'APROBAR' ? undefined : 'motivo')
      this.rechazo.set(r)
      this.confirmando.set(false)
      if (['AP-CU143-05', 'AP-CU143-07', 'AP-CU143-13'].includes(r.codigo ?? '')) this.cambio.emit(undefined)
    } finally {
      this.enviando.set(false)
    }
  }
}
