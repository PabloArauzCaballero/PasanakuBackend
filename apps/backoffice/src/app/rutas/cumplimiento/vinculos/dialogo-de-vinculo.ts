import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { LARGO_DEL_MOTIVO, problemasDeVinculo, rechazoDeVinculo, resolverVinculo, type DecisionDeVinculo, type PosibleVinculo } from './dominio/vinculos'
import { textosVinculos } from './textos'

const T = textosVinculos.dialogo

/** CU-143 · decir si la persona del equipo es la dueña declarada. Lo escrito se conserva ante un fallo. */
@Component({
  selector: 'ap-dialogo-de-vinculo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, GrupoRadio, SeccionClaveValor],
  template: `
    <ap-dialogo [titulo]="t.titulo" [textoDeConfirmar]="t.guardar" [textoDeCancelar]="t.cancelar" [cargando]="enviando()" [abierto]="!!caso()" (abiertoChange)="$event || cerrar()" (confirmar)="enviar()">
      @if (caso(); as c) {
        <div class="cuerpo">
          @if (aviso(); as m) { <ap-alerta tono="error">{{ m }}</ap-alerta> }
          <ap-seccion-clave-valor [titulo]="c.razonSocial" [items]="datos()" />
          <p>{{ t.efecto[c.parecido] }}</p>
          @if (c.yaDecidio) { <ap-alerta tono="aviso">{{ t.yaDecidio }}</ap-alerta> }
          <ap-grupo-radio [etiqueta]="t.pregunta" [opciones]="opciones" [elegido]="decision()" (elegidoChange)="decision.set($any($event))" />
          @if (falta('decision')) { <p class="error" role="alert">{{ e.decision }}</p> }
          <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [maximo]="largo.max" [deshabilitado]="enviando()" [valor]="motivo()" (valorChange)="motivo.set($event)" [error]="falta('motivo') ? e.motivo : undefined" />
        </div>
      }
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    p { margin: 0; overflow-wrap: anywhere; }
    .error { color: var(--err-texto); font: var(--t-cuerpo-chico); }
    /* El control nativo va oculto con posición absoluta: contenido acá para que el foco lo traiga a la vista. */
    ap-grupo-radio { display: block; position: relative; }
  `,
})
export class DialogoDeVinculo {
  readonly caso = input<PosibleVinculo | null>(null)
  readonly cerrado = output<void>()
  readonly resuelto = output<DecisionDeVinculo>()

  private readonly resolver = resolverVinculo()
  protected readonly t = T
  protected readonly e = textosVinculos.errores
  protected readonly largo = LARGO_DEL_MOTIVO
  protected readonly opciones: OpcionDeRadio[] = (['OTRA_PERSONA', 'MISMA_PERSONA'] as const).map((valor) => ({ valor, texto: T.opciones[valor] }))
  protected readonly decision = signal<DecisionDeVinculo | null>(null)
  protected readonly motivo = signal('')
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly aviso = signal('')
  private readonly problemas = computed(() => (this.intento() ? problemasDeVinculo(this.decision(), this.motivo()) : []))
  protected readonly falta = (campo: 'decision' | 'motivo') => this.problemas().includes(campo)
  protected readonly datos = computed<ClaveValor[]>(() => {
    const c = this.caso()
    return c ? [{ etiqueta: T.persona, valor: c.persona }, { etiqueta: T.dueno, valor: c.dueno }, { etiqueta: T.documento, valor: c.documentoEnmascarado }] : []
  })

  constructor() {
    effect(() => {
      this.caso()
      untracked(() => {
        this.decision.set(null)
        this.motivo.set('')
        this.intento.set(false)
        this.aviso.set('')
      })
    })
  }

  protected cerrar(): void {
    if (!this.enviando()) this.cerrado.emit()
  }

  protected async enviar(): Promise<void> {
    const caso = this.caso()
    this.intento.set(true)
    if (!caso || this.enviando() || this.problemas().length) return
    this.enviando.set(true)
    this.aviso.set('')
    const decision = this.decision()!
    try {
      await this.resolver(caso.vinculoId, decision, this.motivo())
      this.resuelto.emit(decision)
    } catch (x) {
      this.aviso.set(rechazoDeVinculo(x as ErrorTraducido))
    } finally {
      this.enviando.set(false)
    }
  }
}
