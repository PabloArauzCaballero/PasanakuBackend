import { ChangeDetectionStrategy, Component, effect, input, model, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { RequerimientoEnLista, RespuestaPreparada, SalidaRequerimientoDeAutoridad } from 'clientes/angular/cumplimiento'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import type { Recibo } from '../dominio/cu43-reportes'
import { accionesDeRequerimientos } from '../dominio/cu45-requerimientos'
import { textosUif } from '../textos-uif'
import { HuellaDeArchivo } from './huella-de-archivo'

/**
 * CU-45 · la segunda firma (`aprobarRespuestaDeRequerimiento`, R-UIF-15). Muestra qué pidió la autoridad y qué se va a
 * entregar, y aprueba exactamente esa respuesta: si la cambiaron, el servidor lo rechaza. Quien la preparó no puede.
 */
@Component({
  selector: 'ap-aprobar-respuesta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Dialogo, ErrorDeEnvio, HuellaDeArchivo],
  template: `
    <ap-dialogo [titulo]="t.titulo(requerimiento()?.numeroOficio ?? '')" [textoDeConfirmar]="t.confirmar" [abierto]="abierto()" (abiertoChange)="abierto.set($event)" [cargando]="enviando()" [confirmarDeshabilitado]="!sePuedeAprobar()" (confirmar)="enviar()" (cancelar)="abierto.set(false)">
      <div class="contenido">
        @if (preparada(); as p) {
          @if (p.laPreparoQuienConsulta) { <ap-alerta tono="aviso">{{ t.propia }}</ap-alerta> } @else { <p>{{ t.consecuencia }}</p> }
          <dl>
            <dt>{{ t.alcance }}</dt><dd>{{ p.alcance }}</dd>
            @for (d of documentos(p); track d.titulo) {
              <dt>{{ d.titulo }}</dt>
              <dd>@if (seAbre(d.enlace)) { <a [href]="d.enlace" target="_blank" rel="noopener noreferrer">{{ d.enlace }}</a> } @else { {{ d.enlace }} }</dd>
            }
            <dt>{{ t.preparada }}</dt><dd>{{ fecha(p.preparadaEn) }}</dd>
          </dl>
          @if (!p.hashRespuesta) { <ap-alerta tono="aviso">{{ t.sinHuella }}</ap-alerta> }
          @else if (!p.laPreparoQuienConsulta) { <ap-huella-de-archivo [etiqueta]="t.archivo" [(huella)]="huella" [error]="huella() && huella() !== p.hashRespuesta ? t.otroArchivo : undefined" /> }
        } @else if (!errorGeneral()) { <p role="status">{{ t.cargando }}</p> }
        <ap-error-de-envio [error]="errorGeneral()" />
      </div>
    </ap-dialogo>
  `,
  styles: `
    .contenido { display: grid; gap: var(--s3); }
    p, dl, dd { margin: 0; }
    dl { display: grid; gap: var(--s1); }
    dt { font: var(--t-ayuda); color: var(--text-2); }
    dd { margin-bottom: var(--s2); overflow-wrap: anywhere; }
    a { color: inherit; }
  `,
})
export class AprobarRespuesta {
  private readonly acciones = accionesDeRequerimientos()
  protected readonly t = textosUif.aprobacion

  readonly abierto = model(false)
  readonly requerimiento = input<RequerimientoEnLista | null>(null)
  readonly aprobo = output<Recibo<SalidaRequerimientoDeAutoridad>>()

  protected readonly preparada = signal<RespuestaPreparada | null>(null)
  protected readonly huella = signal('')
  protected readonly enviando = signal(false)
  protected readonly errorGeneral = signal<ErrorTraducido | null>(null)
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  protected readonly seAbre = (enlace: string) => enlace.startsWith('https://')
  protected readonly documentos = (p: RespuestaPreparada) => [
    { titulo: this.t.oficio, enlace: p.documentoUrl },
    { titulo: this.t.respuesta, enlace: p.respuestaUrl },
  ]

  /** Se aprueba con el archivo delante: su huella tiene que ser la que dejó quien la preparó. */
  protected readonly sePuedeAprobar = () => {
    const p = this.preparada()
    return !!p && !p.laPreparoQuienConsulta && !!p.hashRespuesta && this.huella() === p.hashRespuesta
  }

  constructor() {
    effect(() => {
      const r = this.requerimiento()
      if (this.abierto() && r) void this.cargar(r.requerimientoId)
    })
  }

  private async cargar(requerimientoId: string): Promise<void> {
    this.preparada.set(null)
    this.huella.set('')
    this.errorGeneral.set(null)
    try {
      const leida = await this.acciones.consultar(requerimientoId)
      if (this.requerimiento()?.requerimientoId === requerimientoId) this.preparada.set(leida)
    } catch (e) {
      this.errorGeneral.set(traducirError(e))
    }
  }

  async enviar(): Promise<void> {
    const p = this.preparada()
    if (this.enviando() || !p || !this.sePuedeAprobar()) return
    this.errorGeneral.set(null)
    this.enviando.set(true)
    try {
      const recibo = await this.acciones.aprobar(p.requerimientoId, { respuestaUrl: p.respuestaUrl, hashRespuesta: this.huella() })
      this.abierto.set(false)
      this.aprobo.emit(recibo)
    } catch (e) {
      this.errorGeneral.set(traducirError(e))
    } finally {
      this.enviando.set(false)
    }
  }
}
