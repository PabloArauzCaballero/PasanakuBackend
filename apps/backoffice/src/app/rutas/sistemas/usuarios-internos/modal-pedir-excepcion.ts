import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { DialogoDeActo } from '../compartido/dialogo-de-acto'
import type { ErrorDeGobierno } from '../dominio/errores-de-gobierno'
import { accionesDeExcepciones } from '../dominio/excepciones-de-segregacion'

/** El servidor admite como mucho 24 horas: el tope ofrecido deja margen para el viaje del pedido. */
const PLAZOS: Opcion[] = [1, 4, 8, 12, 23].map((h) => ({ valor: String(h), texto: h === 1 ? '1 hora' : `${h} horas` }))

/** Pedir la excepción temporal (CU-08): no da nada hasta que otra persona la apruebe. */
@Component({
  selector: 'ap-modal-pedir-excepcion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DialogoDeActo, ListaDeOpciones],
  template: `
    <ap-dialogo-de-acto [camposPropios]="['vigencia']" [atadura]="{ acto: 'ASIGNAR_ROL', recurso: usuarioId() }" titulo="Pedir excepción temporal" textoDeConfirmar="Pedir excepción" [maximoDeMotivo]="160" efecto="No se da ningún rol todavía: otra persona, que no sea quien lo pide ni quien lo recibe, tiene que aprobarlo en «Excepciones de segregación». El rol vence al terminar el plazo." [valido]="horas() !== ''" [accion]="accion" [abierto]="true" (abiertoChange)="!$event && cerrar.emit()" [(error)]="error" (completado)="pedida.emit()">
      <ap-lista-de-opciones etiqueta="Plazo" [opciones]="plazos" [(valor)]="horas" textoVacio="Elegí un plazo" [error]="errorDePlazo()" />
    </ap-dialogo-de-acto>
  `,
})
export class ModalPedirExcepcion {
  readonly usuarioId = input.required<string>()
  readonly rolId = input.required<string>()
  readonly cerrar = output<void>()
  readonly pedida = output<void>()

  private readonly acciones = accionesDeExcepciones()
  protected readonly plazos = PLAZOS
  protected readonly horas = signal('')
  protected readonly error = signal<ErrorDeGobierno | null>(null)
  protected readonly errorDePlazo = computed(() => (this.error()?.campo === 'vigencia' ? this.error()!.mensaje : undefined))
  /** Se fija al elegir el plazo, así un reintento manda lo mismo. */
  private readonly venceEn = computed(() => new Date(Date.now() + Number(this.horas()) * 3_600_000).toISOString())

  protected readonly accion = (evidenciaMfa: string, motivo: string) =>
    this.acciones.pedir({ usuarioId: this.usuarioId(), rolId: this.rolId(), venceEn: this.venceEn(), motivo, evidenciaMfa })
}
