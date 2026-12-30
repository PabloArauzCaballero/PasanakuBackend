import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { accionesDeCoincidencia, BORRADOR, DATOS, DECISIONES, LARGO, frena, problemasDe, rechazoDe, type Borrador, type CampoDeDecision, type EstadoDeCoincidencia, type DatoPedido, type Decision } from './dominio/coincidencias'
import { textosCoincidencias } from './textos'

const T = textosCoincidencias.decidir

/**
 * CU-143 paso 6a · descartar, confirmar o pedir más datos; una confirmada, liberarla. Descartar y confirmar no se deshacen y piden confirmación. Lo
 * escrito se conserva ante un fallo y cada falta se dice en su campo.
 */
@Component({
  selector: 'ap-formulario-de-decision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Casilla, DialogoDeConfirmacion, GrupoRadio],
  styleUrl: './coincidencias.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-decidir">
      <h2 id="t-decidir">{{ frenado() ? t.tituloDeFrenado : t.titulo }}</h2>
      @if (aviso(); as m) { <ap-alerta tono="error">{{ m }}</ap-alerta> }
      <form novalidate (submit)="$event.preventDefault(); revisar()">
        @if (frenado()) { <p class="nota">{{ estado() === 'POR_ACLARAR' ? t.explicacionPorAclarar : t.explicacionDeFrenado }}</p> }
        @else { <ap-grupo-radio [etiqueta]="t.pregunta" [opciones]="opciones" [elegido]="b().decision" (elegidoChange)="poner({ decision: $any($event) })" /> }
        @if (falta('decision')) { <p class="error" role="alert">{{ e.decision }}</p> }
        @if (b().decision === 'PEDIR_DATOS') {
          <fieldset [disabled]="enviando()">
            <legend>{{ t.datos }}</legend>
            <p class="nota">{{ t.datosAyuda }}</p>
            @for (d of datos; track d) { <ap-casilla [marcada]="b().datos.has(d)" (marcadaChange)="marcar(d, $event)">{{ t.opcionesDeDatos[d] }}</ap-casilla> }
          </fieldset>
          @if (falta('datos')) { <p class="error" role="alert">{{ e.datos }}</p> }
        }
        <ap-area-de-texto [etiqueta]="t.fundamento" [ayuda]="t.fundamentoAyuda" [maximo]="largo.fundamento.max" [deshabilitado]="enviando()" [valor]="b().fundamento" (valorChange)="poner({ fundamento: $event })" [error]="falta('fundamento') ? e.fundamento : undefined" />
        @if (b().decision !== 'PEDIR_DATOS') {
          <ap-area-de-texto [etiqueta]="t.evidencia" [ayuda]="t.evidenciaAyuda" [maximo]="largo.evidencia.max" [deshabilitado]="enviando()" [valor]="b().evidencia" (valorChange)="poner({ evidencia: $event })" [error]="falta('evidencia') ? e.evidencia : undefined" />
        }
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : textoDeEnviar() }}</ap-boton>
        </div>
      </form>
      <ap-dialogo-de-confirmacion [titulo]="confirmacion().titulo" [descripcion]="confirmacion().detalle" [textoDeConfirmar]="textoDeEnviar()" [textoDeCancelar]="t.cancelar" [destructivo]="b().decision === 'CONFIRMADA'" [cargando]="enviando()" [abierto]="confirmando()" (abiertoChange)="$event || confirmando.set(false)" (confirmar)="enviar()" />
    </section>
  `,
})
export class FormularioDeDecision {
  readonly cribadoId = input.required<string>()
  readonly estado = input<EstadoDeCoincidencia>('POR_RESOLVER')
  readonly decidido = output<Decision>()

  private readonly acciones = accionesDeCoincidencia()
  protected readonly t = T
  protected readonly e = textosCoincidencias.errores
  protected readonly datos = DATOS
  protected readonly largo = LARGO
  protected readonly opciones: OpcionDeRadio[] = DECISIONES.map((valor) => ({ valor, texto: T.opciones[valor] }))
  private readonly borrador = signal<Borrador>(BORRADOR)
  /** Una confirmada solo se libera: no hay nada que elegir. */
  protected readonly frenado = computed(() => frena(this.estado()))
  protected readonly b = computed<Borrador>(() => (this.frenado() ? { ...this.borrador(), decision: 'LIBERAR' } : this.borrador()))
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly confirmando = signal(false)
  protected readonly aviso = signal('')
  private readonly problemas = computed(() => (this.intento() ? problemasDe(this.b()) : []))
  protected readonly falta = (campo: CampoDeDecision) => this.problemas().includes(campo)
  protected readonly textoDeEnviar = computed(() => (this.b().decision ? T.enviar[this.b().decision!] : T.guardar))
  protected readonly confirmacion = computed(() => {
    const d = this.b().decision
    return T.confirmar[d && d !== 'PEDIR_DATOS' ? d : 'DESCARTADA']
  })

  protected poner(parte: Partial<Borrador>): void {
    this.borrador.update((b) => ({ ...b, ...parte }))
  }
  protected marcar(d: DatoPedido, si: boolean): void {
    const datos = new Set(this.b().datos)
    if (si) datos.add(d)
    else datos.delete(d)
    this.poner({ datos })
  }

  protected revisar(): void {
    this.intento.set(true)
    if (this.enviando() || problemasDe(this.b()).length) return
    if (this.b().decision === 'PEDIR_DATOS') void this.enviar()
    else this.confirmando.set(true)
  }

  async enviar(): Promise<void> {
    if (this.enviando() || problemasDe(this.b()).length) return
    this.enviando.set(true)
    this.aviso.set('')
    try {
      await this.acciones.decidir(this.cribadoId(), this.b())
      this.decidido.emit(this.b().decision!)
    } catch (x) {
      this.aviso.set(rechazoDe(x as ErrorTraducido))
    } finally {
      this.confirmando.set(false)
      this.enviando.set(false)
    }
  }
}
