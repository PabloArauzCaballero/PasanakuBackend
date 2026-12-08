import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { senalDeRed } from '../../../nucleo/senal-de-red'
import { Sesion } from '../../../nucleo/sesion'
import { crearResolverDescargo, cuerpoDeResolucion, MAX_RESOLUCION, problemasDeResolucion, rechazoDeResolucion, type DecisionDeDescargo, type SalidaResolucionDescargo } from './dominio/descargos'
import { textosDescargos } from './textos'

type Envio = 'inactivo' | 'enviando' | 'sinConfirmar' | 'rechazado'
const T = textosDescargos.resolver

/**
 * P-12 · la decisión de Cumplimiento sobre un descargo ya leído (`resolverDescargo`, `INCUMPLIMIENTO_RESOLVER`). El
 * revisor es la sesión. Pide confirmación porque la decisión no se deshace; el botón se bloquea mientras viaja (sin doble
 * envío) y, ante un fallo, todo lo escrito se conserva. Cada error va a su campo (regla 95.3).
 */
@Component({
  selector: 'ap-formulario-de-resolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, DialogoDeConfirmacion, GrupoRadio],
  styleUrl: './descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-resolver">
      <h2 id="t-resolver">{{ t.titulo }}</h2>
      <p class="aviso">{{ t.consecuencia }}</p>
      @if (!puede()) { <ap-alerta tono="info">{{ e.sinPermiso }}</ap-alerta> }
      @if (sinRed()) { <ap-alerta tono="aviso">{{ sinConexion }}</ap-alerta> }
      @if (aviso(); as mensaje) { <ap-alerta tono="error">{{ mensaje }}</ap-alerta> }
      <form (submit)="$event.preventDefault(); revisar()" novalidate>
        <fieldset class="bloque" [disabled]="bloqueado() || !puede()">
          <ap-grupo-radio [etiqueta]="t.decision" [opciones]="opciones" [(elegido)]="decision" />
        </fieldset>
        @if (errores().decision; as m) { <p class="error-campo" role="alert">{{ m }}</p> }
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [maximo]="maximo" [error]="errores().resolucion" [deshabilitado]="bloqueado() || !puede()" [(valor)]="resolucion" />
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" icono="enviar" [cargando]="bloqueado()" [deshabilitado]="bloqueado() || !puede()">
            {{ bloqueado() ? t.enviando : envio() === 'sinConfirmar' ? t.reintentar : t.confirmar }}
          </ap-boton>
        </div>
      </form>
      <ap-dialogo-de-confirmacion [titulo]="decision() === 'ACEPTAR' ? t.pregunta.aceptado : t.pregunta.rechazado" [descripcion]="t.consecuencia" [textoDeConfirmar]="t.confirmar" [textoDeCancelar]="t.cancelar" [destructivo]="decision() === 'RECHAZAR'" [cargando]="bloqueado()" [abierto]="confirmando()" (abiertoChange)="$event || confirmando.set(false)" (confirmar)="enviar()" />
    </section>
  `,
})
export class FormularioDeResolucion {
  readonly expedienteId = input.required<string>()
  readonly resuelto = output<SalidaResolucionDescargo>()
  protected readonly t = T
  protected readonly e = textosDescargos.errores
  protected readonly sinConexion = textosDescargos.detalle.sinConexion
  protected readonly maximo = MAX_RESOLUCION
  private readonly sesion = inject(Sesion)
  private readonly resolver = crearResolverDescargo()
  protected readonly opciones: OpcionDeRadio[] = [
    { valor: 'ACEPTAR', texto: T.aceptar },
    { valor: 'RECHAZAR', texto: T.rechazar },
  ]
  protected readonly decision = signal<string | null>(null)
  protected readonly resolucion = signal('')
  protected readonly envio = signal<Envio>('inactivo')
  protected readonly confirmando = signal(false)
  protected readonly aviso = signal('')
  protected readonly errores = signal<{ decision?: string; resolucion?: string }>({})
  protected readonly sinRed = senalDeRed()
  protected readonly puede = computed(() => this.sesion.puede('INCUMPLIMIENTO_RESOLVER'))
  protected readonly bloqueado = computed(() => this.envio() === 'enviando')

  /** Submit: valida lo que el contrato rechazaría y pide confirmación antes de decidir. */
  protected revisar(): void {
    if (this.bloqueado() || !this.validar()) return
    this.confirmando.set(true)
  }

  protected enviar(): void {
    if (this.bloqueado() || !this.validar()) return
    this.envio.set('enviando')
    this.aviso.set('')
    this.resolver(this.expedienteId(), cuerpoDeResolucion(this.decision() as DecisionDeDescargo, this.resolucion())).subscribe({
      next: (salida) => {
        this.confirmando.set(false)
        this.envio.set('inactivo')
        this.resuelto.emit(salida)
      },
      error: (x: unknown) => this.alFallar(x),
    })
  }

  private validar(): boolean {
    const problemas = problemasDeResolucion(this.decision(), this.resolucion())
    this.errores.set({ ...(problemas.includes('decision') ? { decision: this.e.decision } : {}), ...(problemas.includes('resolucion') ? { resolucion: this.e.resolucion } : {}) })
    return problemas.length === 0
  }

  /** Sin respuesta NO es «no pasó»: lo escrito se conserva. Un rechazo va a su campo o, si no tiene, al aviso. */
  private alFallar(x: unknown): void {
    this.confirmando.set(false)
    const r = rechazoDeResolucion(x as Parameters<typeof rechazoDeResolucion>[0])
    const sinConfirmar = r.mensaje === this.e.sinConfirmar
    this.envio.set(sinConfirmar ? 'sinConfirmar' : 'rechazado')
    if (r.campo) this.errores.set({ [r.campo]: r.mensaje })
    else this.aviso.set(r.mensaje)
  }
}
