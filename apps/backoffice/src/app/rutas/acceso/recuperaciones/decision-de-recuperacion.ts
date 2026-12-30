import { ChangeDetectionStrategy, Component, computed, input, output, signal, type OnDestroy, type OnInit } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import type { Observable } from 'rxjs'
import type { EntradaDecisionDeRecuperacion } from 'clientes/angular/identidad'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import type { AtaduraSinMonto } from '../../sistemas/dominio/paso-de-seguridad-v2'
import { ataduraDeAprobacion, crearDecidirRecuperacion, type Decision, type SolicitudDeRecuperacion } from '../dominio/cuenta'
import { errorDeCuenta, rechazoDeFirmaDeCuenta } from '../dominio/errores-de-cuenta'

export const MOTIVO_MINIMO = 10
export const MOTIVO_MAXIMO = 200
export const TEXTOS_DE_FIRMA = {
  codigoFalta: 'Escribí el código de 6 dígitos de tu segundo factor.',
  atadura: 'La firma queda atada a esta recuperación: no sirve para otra.',
  ataduraLocal: 'No se pudo preparar la confirmación. Cerrá este diálogo y volvé a abrirlo.',
  sinConfirmar: 'No pudimos confirmar si se aprobó. Lo que escribiste sigue acá: volvé a intentar y, si ya se había aprobado, no se duplica.',
} as const
const TEXTOS = {
  aprobacion: {
    titulo: (n: string) => `Aprobar la recuperación de ${n}`,
    confirmar: 'Aprobar recuperación',
    consecuencia: 'Se abre un plazo de espera. Recién al cumplirse se le envía a la persona un enlace de un solo uso. Podés ver cuándo termina apenas apruebes.',
  },
  rechazo: {
    titulo: (n: string) => `Rechazar la recuperación de ${n}`,
    confirmar: 'Rechazar recuperación',
    consecuencia: 'No se emite ningún enlace. La persona tendría que pedir otra recuperación si lo necesita.',
  },
} as const

/** Otro acto sobre el mismo diálogo: qué dice, qué se firma (si se firma) y a dónde va. */
export type ActoDeDecision<T> = {
  titulo: string
  confirmar: string
  consecuencia: string
  destructivo: boolean
  atadura: AtaduraSinMonto | null
  enviar: (entrada: EntradaDecisionDeRecuperacion) => Observable<T>
}

/**
 * Aprobar o rechazar una recuperación (`aprobarRecuperacion` / `rechazarRecuperacion`, `SEGURIDAD_ACCESO_RESTABLECER`). Modal sobre
 * `ap-dialogo`: rol y nombre, foco atrapado, `Escape` cierra y el foco vuelve a quien lo abrió. El motivo (10 a 200 caracteres) queda
 * en el expediente; el confirmar se bloquea mientras envía y lo escrito se conserva ante cualquier fallo. Que el titular no pueda
 * decidir la suya (`AP-CU09-09`) lo exige el servidor: acá solo se explica.
 *
 * Approving moves another person's access, so identity demands step-up evidence bound to `APROBAR_RECUPERACION` + the
 * request id (ADR-038 §3, AP-CU08-09). In two steps: the challenge opens when the approval dialog opens (an e-mailed
 * code is sent then), the field says where the code comes from, and the code typed after that is verified with that
 * factor. Rejecting signs nothing.
 */
@Component({
  selector: 'ap-decision-de-recuperacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, CampoDeFirma, Dialogo],
  template: `
    <ap-dialogo [titulo]="t().titulo" [textoDeConfirmar]="t().confirmar" [destructivo]="t().destructivo" [abierto]="true" [cargando]="enviando()" [hayCambiosSinGuardar]="!!motivo().trim() && !enviando()" (confirmar)="enviar()" (cancelar)="cerrar.emit()">
      <p>{{ t().consecuencia }}</p>
      @if (aviso(); as a) { <ap-alerta [tono]="sinConfirmar() ? 'aviso' : 'error'">{{ a }}</ap-alerta> }
      <ap-area-de-texto etiqueta="Motivo de la decisión" ayuda="Queda en el expediente. Entre 10 y 200 caracteres." [maximo]="maximo" [(valor)]="motivo" [error]="errorMotivo()" [deshabilitado]="enviando() || firma.conEvidencia()" />
      @if (aprueba()) {
        <ap-campo-de-firma [firma]="firma" [ayuda]="f.atadura" [deshabilitado]="enviando()" (pedir)="pedirCodigo()" />
      }
    </ap-dialogo>
  `,
})
export class DecisionDeRecuperacion<T = SolicitudDeRecuperacion> implements OnInit, OnDestroy {
  private readonly decidir = crearDecidirRecuperacion()
  readonly solicitud = input.required<{ id: string; nombres: string; apellidos: string }>()
  readonly decision = input<Decision>('aprobacion')
  /** Con él, el diálogo sirve a otro acto (la recuperación asistida); sin él, es el de siempre. */
  readonly acto = input<ActoDeDecision<T> | null>(null)
  readonly decidida = output<T>()
  readonly cerrar = output<void>()
  protected readonly maximo = MOTIVO_MAXIMO
  protected readonly f = TEXTOS_DE_FIRMA
  protected readonly firma = new FirmaAtada()
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly errorMotivo = signal<string | undefined>(undefined)
  protected readonly aviso = signal<string | null>(null)
  protected readonly sinConfirmar = signal(false)
  protected readonly t = computed<ActoDeDecision<T>>(() => this.acto() ?? (this.delOperador() as ActoDeDecision<unknown> as ActoDeDecision<T>))
  protected readonly aprueba = computed(() => this.t().atadura !== null)

  private delOperador(): ActoDeDecision<SolicitudDeRecuperacion> {
    const { id, nombres, apellidos } = this.solicitud()
    const decision = this.decision()
    const textos = TEXTOS[decision]
    return {
      ...textos,
      titulo: textos.titulo(`${nombres} ${apellidos}`),
      destructivo: decision === 'rechazo',
      atadura: decision === 'aprobacion' ? ataduraDeAprobacion(id) : null,
      enviar: (entrada) => this.decidir(id, decision, entrada),
    }
  }

  ngOnInit(): void {
    // The dialog opens already open: request the code now so it is on its way while the approver writes the reason.
    if (this.aprueba()) this.pedirCodigo()
  }

  ngOnDestroy(): void {
    this.firma.limpiar()
  }

  protected pedirCodigo(): void {
    const atadura = this.t().atadura
    if (atadura) this.firma.pedir(atadura)
  }

  protected enviar(): void {
    if (this.enviando()) return
    const motivo = this.motivo().trim()
    this.errorMotivo.set(motivo.length < MOTIVO_MINIMO || motivo.length > MOTIVO_MAXIMO ? `El motivo tiene entre ${MOTIVO_MINIMO} y ${MOTIVO_MAXIMO} caracteres: contá por qué decidís así.` : undefined)
    const codigoOk = !this.aprueba() || this.firma.validar(this.f.codigoFalta)
    if (this.errorMotivo() || !codigoOk) return
    this.enviando.set(true)
    this.aviso.set(null)
    this.sinConfirmar.set(false)
    const { atadura, enviar } = this.t()
    const envio$ = atadura ? this.firma.firmar(atadura, (evidenciaMfa) => enviar({ motivo, evidenciaMfa })) : enviar({ motivo })
    envio$.subscribe({
      next: (s) => {
        this.enviando.set(false)
        this.firma.confirmada()
        this.decidida.emit(s)
      },
      error: (e: unknown) => this.alFallar(e),
    })
  }

  /** No answer keeps everything (and the evidence) to retry; a code rejection goes to the code field (rule 95.3). */
  private alFallar(e: unknown): void {
    this.enviando.set(false)
    if (!this.aprueba()) {
      this.aviso.set(errorDeCuenta(e as ErrorTraducido).mensaje)
      return
    }
    const d = this.firma.fallo(e, rechazoDeFirmaDeCuenta, this.f.ataduraLocal)
    this.sinConfirmar.set(d.tipo === 'sinConfirmar')
    this.aviso.set(d.tipo === 'sinConfirmar' ? this.f.sinConfirmar : (d.aviso ?? null))
  }
}
