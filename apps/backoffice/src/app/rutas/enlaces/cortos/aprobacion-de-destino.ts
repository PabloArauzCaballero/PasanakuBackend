import { ChangeDetectionStrategy, Component, computed, effect, inject, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { EntradaDecisionDeDestinoDecisionEnum as Decision } from 'clientes/angular/publicidad/model/entradaDecisionDeDestino'
import type { PropuestaDeDestino } from 'clientes/angular/publicidad/model/propuestaDeDestino'
import { Sesion } from '../../../nucleo/sesion'
import { crearNombresDeOperadores } from '../../configuracion/parametros/nombres-de-operadores'
import { accionesDeEnlace, repartirRechazo, type Enlace, type RechazoDeEnlace } from '../dominio/cu185-enlaces'
import { textosEnlaces } from '../textos'

const t = textosEnlaces.aprobacion

/**
 * R-ENL-03 · Otra persona mira el sitio y decide. El dominio va grande y aparte de la dirección completa: en una dirección
 * larga, lo que engaña es lo que rodea al dominio. La dirección NO es un enlace, para que nadie abra sin querer un sitio
 * que todavía no se revisó.
 */
@Component({
  selector: 'ap-aprobacion-de-destino',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDeSeccion, Dialogo, ErrorDeEnvio, Fecha],
  template: `
    <ap-cabecera-de-seccion [titulo]="t.titulo" />
    <dl>
      <dt>{{ t.sitio }}</dt><dd class="sitio">{{ propuesta().anfitrion }}</dd>
      <dt>{{ t.completo }}</dt><dd>{{ propuesta().destino }}</dd>
      <dt>{{ t.propuso }}</dt><dd>{{ propuesta().laPropuseYo ? 'Vos' : nombres.nombreDe(propuesta().propuestaPor) }} · <ap-fecha [iso]="propuesta().propuestaEn" /></dd>
      @if (propuesta().motivo) { <dt>{{ t.motivo }}</dt><dd>{{ propuesta().motivo }}</dd> }
    </dl>
    @if (codificado()) { <ap-alerta tono="aviso">{{ t.codificado }}</ap-alerta> }
    @if (propuesta().laPropuseYo) { <p class="nota">{{ t.esTuya }}</p> }
    @else if (!puedeAprobar) { <p class="nota">{{ t.sinPermiso }}</p> }
    @else {
      <p class="nota">{{ t.revisa }}</p>
      <div class="acciones">
        <ap-boton icono="aprobar" variante="primario" (pulsado)="preguntar(true)">{{ t.aprobar }}</ap-boton>
        <ap-boton icono="rechazar" (pulsado)="preguntar(false)">{{ t.rechazar }}</ap-boton>
      </div>
      <ap-dialogo [titulo]="aprueba() ? t.tituloAprobar : t.tituloRechazar" [textoDeConfirmar]="aprueba() ? t.aprobar : t.rechazar" [destructivo]="!aprueba()" [(abierto)]="abierto" [cargando]="guardando()" (confirmar)="decidir()" (cancelar)="abierto.set(false)">
        <div class="dialogo">
          @if (aprueba()) { <p>{{ t.explicaAprobar }}</p><p class="sitio">{{ propuesta().anfitrion }}</p> }
          @else { <ap-area-de-texto [etiqueta]="t.motivo" [maximo]="300" [(valor)]="motivo" [error]="rechazo().motivo" /> }
          <ap-error-de-envio [error]="rechazo().general ?? null" />
        </div>
      </ap-dialogo>
    }
  `,
  styles: `
    :host, .dialogo { display: grid; gap: var(--s3); min-width: 0; }
    dl { display: grid; gap: var(--s1); margin: 0; }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0 0 var(--s2); overflow-wrap: anywhere; }
    p { margin: 0; overflow-wrap: anywhere; }
    .sitio { font: var(--t-titulo-3); font-family: var(--mono); }
    .nota { color: var(--text-2); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class AprobacionDeDestino {
  private readonly acciones = accionesDeEnlace()
  protected readonly puedeAprobar = inject(Sesion).puede('ENLACES_APROBAR')
  protected readonly nombres = crearNombresDeOperadores(textosEnlaces.historial)
  protected readonly t = t
  readonly enlace = input.required<Enlace>()
  readonly propuesta = input.required<PropuestaDeDestino>()
  readonly decidido = output<Enlace>()

  protected readonly codificado = computed(() => this.propuesta().anfitrion.split('.').some((parte) => parte.startsWith('xn--')))
  protected readonly abierto = signal(false)
  protected readonly aprueba = signal(true)
  protected readonly motivo = signal('')
  protected readonly guardando = signal(false)
  protected readonly rechazo = signal<RechazoDeEnlace>({})

  constructor() {
    effect(() => {
      const p = this.propuesta()
      if (!p.laPropuseYo) untracked(() => this.nombres.resolver([p.propuestaPor]))
    })
  }

  protected preguntar(aprueba: boolean): void {
    this.aprueba.set(aprueba)
    this.motivo.set('')
    this.rechazo.set({})
    this.abierto.set(true)
  }

  protected async decidir(): Promise<void> {
    if (this.guardando()) return
    const motivo = this.motivo().trim() || undefined
    this.rechazo.set(!this.aprueba() && !motivo ? { motivo: textosEnlaces.motivoObligatorio } : {})
    if (this.rechazo().motivo) return
    this.guardando.set(true)
    try {
      const enlace = await this.acciones.decidir(this.enlace().enlaceId, this.propuesta().propuestaId, { decision: this.aprueba() ? Decision.Aprobar : Decision.Rechazar, motivo })
      this.abierto.set(false)
      this.decidido.emit(enlace)
    } catch (e) {
      this.rechazo.set(repartirRechazo(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
