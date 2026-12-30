import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { MedioDeAviso } from 'clientes/angular/cumplimiento'
import { FechaYHora } from '../compartido/campos'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { aIsoLaPaz } from '../dominio/validacion'
import { crearAvisoALosAfectados } from './dominio/afectados'
import { medios, textosDeIncidente } from './textos'

/** CU-55 · a quien no tenía cómo recibirlo le avisó una persona: queda quién (la sesión), cuándo y cómo. Sin texto libre. */
@Component({
  selector: 'ap-registro-por-otro-medio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, FechaYHora, GrupoRadio],
  styleUrl: '../descargos/descargos.css',
  template: `
    <form (submit)="$event.preventDefault(); enviar()" novalidate [attr.aria-label]="t.titulo">
      <p><strong>{{ t.titulo }}</strong> · <span class="mono">{{ t.persona(usuarioId()) }}</span></p>
      @if (aviso(); as m) { <ap-alerta tono="error" role="alert">{{ m }}</ap-alerta> }
      <fieldset class="bloque" [disabled]="enviando()"><ap-grupo-radio [etiqueta]="t.medio" [opciones]="opciones" [(elegido)]="medio" /></fieldset>
      @if (falta().medio) { <p class="error-campo" role="alert">{{ t.sinMedio }}</p> }
      <ap-fecha-y-hora [etiqueta]="t.cuando" [error]="falta().cuando ? t.sinFecha : undefined" [(valor)]="cuando" />
      <p class="aviso">{{ t.consecuencia }}</p>
      <div class="acciones">
        <ap-boton variante="primario" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.guardando : t.guardar }}</ap-boton>
        <ap-boton [deshabilitado]="enviando()" (pulsado)="cancelar.emit()">{{ textoCancelar }}</ap-boton>
      </div>
    </form>
  `,
  styles: `p { margin: 0; overflow-wrap: anywhere; }`,
})
export class RegistroPorOtroMedio {
  readonly incidenteId = input.required<string>()
  readonly usuarioId = input.required<string>()
  readonly guardado = output<void>()
  readonly cancelar = output<void>()
  protected readonly t = textosDeIncidente.otroMedio
  protected readonly textoCancelar = textosDeIncidente.cancelar
  protected readonly opciones = [...medios]
  private readonly api = crearAvisoALosAfectados()
  protected readonly medio = signal<string | null>(null)
  protected readonly cuando = signal('')
  protected readonly falta = signal({ medio: false, cuando: false })
  protected readonly enviando = signal(false)
  protected readonly aviso = signal('')

  protected enviar(): void {
    if (this.enviando()) return
    const cuando = aIsoLaPaz(this.cuando())
    this.falta.set({ medio: !this.medio(), cuando: !cuando })
    this.aviso.set('')
    if (!this.medio() || !cuando) return
    this.enviando.set(true)
    this.api.porOtroMedio(this.incidenteId(), this.usuarioId(), { medio: this.medio() as MedioDeAviso, cuando }).subscribe({
      next: () => this.guardado.emit(),
      error: (x: unknown) => {
        const e = traducirError(x)
        this.enviando.set(false)
        this.aviso.set(e.sinConexion || e.tiempoAgotado ? textosDeIncidente.sinConfirmar : e.mensaje)
      },
    })
  }
}
