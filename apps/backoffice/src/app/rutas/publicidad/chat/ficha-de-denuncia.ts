import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { DenunciaEstadoEnum } from 'clientes/angular/conversaciones/model/denuncia'
import type { Mensaje } from 'clientes/angular/conversaciones/model/mensaje'
import type { DecisionDeDenuncia, DenunciaParaModerar } from '../dominio/cu158-denuncias-chat'
import { MOTIVOS, textoDelMensaje, textosDelChat } from './textos-del-chat'

/**
 * CU-158 · La ficha de una denuncia: el mensaje denunciado resaltado entre sus vecinos (hasta dos antes y dos después), el motivo
 * y el detalle de quien denunció. **Sin datos de contacto ni identificadores de personas**: solo el lado de la conversación
 * (cliente o socio), la hora y el contenido. Presentacional: no llama a ningún servicio; avisa qué se decidió.
 */
@Component({
  selector: 'ap-ficha-de-denuncia',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CajonLateral, ChipEstado, Fecha],
  template: `
    <ap-cajon-lateral [titulo]="t.ficha.titulo" [abierto]="abierto()" (abiertoChange)="abiertoChange.emit($event)">
      @if (denuncia(); as d) {
        <dl class="datos">
          <dt>{{ t.ficha.motivo }}</dt>
          <dd><ap-chip-estado tono="aviso">{{ motivos[d.denuncia.motivo] }}</ap-chip-estado></dd>
          <dt>{{ t.ficha.detalle }}</dt>
          <dd>{{ d.detalle || t.ficha.sinDetalle }}</dd>
        </dl>
        <h3>{{ t.ficha.conversacion }}</h3>
        <p class="nota">{{ t.ficha.contexto }}</p>
        <ol class="mensajes">
          @for (m of mensajes(); track m.mensajeId) {
            <li [class.denunciado]="m.mensajeId === d.mensaje.mensajeId">
              <div class="cabecera">
                <strong>{{ m.lado === 'CLIENTE' ? t.ficha.cliente : t.ficha.socio }}</strong>
                <ap-fecha [iso]="m.enviadoEn" />
                @if (m.mensajeId === d.mensaje.mensajeId) { <ap-chip-estado tono="error">{{ t.ficha.denunciado }}</ap-chip-estado> }
              </div>
              <p class="texto">{{ texto(m) }}</p>
            </li>
          }
        </ol>
        @if (!abierta()) { <p class="nota" role="status">{{ t.ficha.yaResuelta }}</p> }
      }
      <ng-container acciones>
        @if (abierta() && puedeDecidir()) {
          <ap-boton variante="secundario" (pulsado)="decidir.emit('IMPROCEDENTE')">{{ t.ficha.dejar }}</ap-boton>
          <ap-boton variante="peligro" (pulsado)="decidir.emit('PROCEDENTE')">{{ t.ficha.retirar }}</ap-boton>
        }
      </ng-container>
    </ap-cajon-lateral>
  `,
  styles: `
    .datos { display: grid; gap: var(--s1) var(--s3); margin: 0 0 var(--s4); }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0 0 var(--s2); overflow-wrap: anywhere; }
    h3 { margin: 0 0 var(--s1); font: var(--t-titulo-3); }
    .nota { margin: 0 0 var(--s3); color: var(--text-2); font: var(--t-cuerpo-chico); }
    .mensajes { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    li.denunciado { border: var(--borde-foco) solid var(--err-texto); background: var(--surface); }
    .cabecera { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); color: var(--text-2); font: var(--t-cuerpo-chico); }
    .cabecera strong { color: var(--text); }
    .texto { margin: var(--s1) 0 0; color: var(--text); white-space: pre-wrap; overflow-wrap: anywhere; }
  `,
})
export class FichaDeDenuncia {
  protected readonly t = textosDelChat
  protected readonly motivos = MOTIVOS
  readonly denuncia = input<DenunciaParaModerar | null>(null)
  readonly abierto = input(false)
  /** La sesión tiene `CONVERSACIONES_MODERAR`. Es solo comodidad de la vista: el servidor vuelve a exigirlo. */
  readonly puedeDecidir = input(false)
  readonly abiertoChange = output<boolean>()
  readonly decidir = output<DecisionDeDenuncia>()
  protected readonly abierta = computed(() => this.denuncia()?.denuncia.estado === DenunciaEstadoEnum.Abierta)
  /** El mensaje denunciado entre su contexto, en el orden de la conversación (`secuencia`). */
  protected readonly mensajes = computed<Mensaje[]>(() => {
    const d = this.denuncia()
    if (!d) return []
    const todos = new Map<string, Mensaje>([...d.contexto, d.mensaje].map((m) => [m.mensajeId, m]))
    return [...todos.values()].sort((a, b) => a.secuencia - b.secuencia)
  })
  protected readonly texto = textoDelMensaje
}
