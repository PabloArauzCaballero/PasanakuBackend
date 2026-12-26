import { ChangeDetectionStrategy, Component, computed, effect, inject, model, output, signal, untracked } from '@angular/core'
import { RouterLink } from '@angular/router'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from '../compartido/acceso'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import type { Recibo } from '../dominio/cu43-reportes'
import { registrarRevision, revisionPorHacer, validarRevision, type CampoDeRevision, type DatosDeRevision, type EntradaRevisionDeConocimiento, type SalidaRevisionDeConocimiento } from '../dominio/cu06-revision'
import { sinErrores, type Errores } from '../dominio/validacion'
import { textosRevision as T } from './textos-revision'

const VACIO: DatosDeRevision = { resultado: null, fundamento: '', respaldo: '' }
export type RevisionRegistrada = Recibo<SalidaRevisionDeConocimiento> & { usuarioId: string }

/**
 * CU-06 · registrar que una revisión de conocimiento se hizo (R-UIF-25). Trae el riesgo y la revisión anterior al abrirse; la persona
 * se ve en su ficha, que pide justificación. No cambia el riesgo ni la cuenta. Lo escrito se conserva si falla.
 */
@Component({
  selector: 'ap-registrar-revision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, Esqueleto, EstadoDeError, GrupoRadio, RouterLink],
  template: `
    <ap-dialogo [titulo]="t.titulo" [textoDeConfirmar]="t.confirmar" [abierto]="!!calificacionId()" (abiertoChange)="alCambiar($event)" [cargando]="enviando()" [confirmarDeshabilitado]="!revision()" [hayCambiosSinGuardar]="hayCambios()" (confirmar)="enviar()" (cancelar)="calificacionId.set(null)">
      @if (errorDeCarga(); as e) {
        <ap-estado-de-error [titulo]="t.noCargo" [mensaje]="e.mensaje" [trazaId]="e.trazaId" [conReintento]="!e.codigo?.startsWith('AP-CU06')" (reintentar)="carga.reload()" />
      } @else if (revision(); as r) {
        <div class="formulario">
          <dl>
            <div><dt>{{ t.riesgo }}</dt><dd>{{ t.niveles[r.nivelDeRiesgo] }}</dd></div>
            <div><dt>{{ t.vence }}</dt><dd>{{ dia(r.venceEl) }}</dd></div>
            <div><dt>{{ t.anterior }}</dt><dd>{{ r.anteriorEl ? dia(r.anteriorEl) : t.primera }}</dd></div>
          </dl>
          @if (veFichas) { <p><a [routerLink]="['/cumplimiento/participantes', r.usuarioId]">{{ t.ficha }}</a></p> }
          <div>
            <ap-grupo-radio [etiqueta]="t.resultado" [opciones]="t.resultados" [elegido]="d().resultado" (elegidoChange)="cambiar('resultado', $event)" />
            @if (errores().resultado; as e) { <p class="error" role="alert">{{ e }}</p> }
          </div>
          <ap-area-de-texto [etiqueta]="t.fundamento" [ayuda]="t.fundamentoAyuda" [maximo]="1000" [valor]="d().fundamento" (valorChange)="cambiar('fundamento', $event)" [error]="errores().fundamento" />
          <ap-campo [etiqueta]="t.respaldo" [ayuda]="t.respaldoAyuda" [valor]="d().respaldo" (valorChange)="cambiar('respaldo', $event)" [error]="errores().respaldo" autocompletar="off" />
          <p class="nota">{{ t.consecuencia(r.cadaCuantosMeses) }}</p>
          <ap-error-de-envio [error]="errorGeneral()" />
        </div>
      } @else {
        <ap-esqueleto />
      }
    </ap-dialogo>
  `,
  styles: `
    .formulario { display: grid; gap: var(--s4); }
    p, dl, dd { margin: 0; }
    dl { display: flex; flex-wrap: wrap; gap: var(--s3) var(--s5); }
    dt { font: var(--t-ayuda); color: var(--text-3); }
    dd { font: var(--t-cuerpo-fuerte); color: var(--text); }
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); font-weight: 600; }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .error { font: var(--t-ayuda); color: var(--err-texto); }
    .nota { font: var(--t-cuerpo-chico); }
  `,
})
export class RegistrarRevision {
  private readonly registrar = registrarRevision()
  protected readonly t = T
  protected readonly dia = formatearDia
  protected readonly veFichas = tieneAlguno(inject(Sesion), ['PARTICIPANTES_LEER'])

  /** La revisión que se está registrando; nula, el diálogo está cerrado. */
  readonly calificacionId = model<string | null>(null)
  readonly registro = output<RevisionRegistrada>()

  protected readonly carga = revisionPorHacer(this.calificacionId)
  protected readonly revision = computed(() => (this.carga.hasValue() ? this.carga.value() : undefined))
  protected readonly errorDeCarga = computed(() => (this.carga.status() === 'error' ? traducirError(this.carga.error()?.cause ?? this.carga.error()) : null))
  protected readonly d = signal<DatosDeRevision>(VACIO)
  protected readonly hayCambios = computed(() => this.d() !== VACIO)
  protected readonly enviando = signal(false)
  protected readonly errores = signal<Errores<CampoDeRevision>>({})
  protected readonly errorGeneral = signal<ErrorTraducido | null>(null)

  constructor() {
    // Lo escrito es de una revisión: al abrir otra, o al cerrar, se empieza de cero.
    effect(() => {
      this.calificacionId()
      untracked(() => this.limpiar())
    })
  }

  protected cambiar<K extends CampoDeRevision>(campo: K, valor: DatosDeRevision[K]): void {
    this.d.update((d) => ({ ...d, [campo]: valor }))
  }

  protected alCambiar(abierto: boolean): void {
    if (!abierto) this.calificacionId.set(null)
  }

  async enviar(): Promise<void> {
    const revision = this.revision()
    if (this.enviando() || !revision) return
    const errores = validarRevision(this.d())
    this.errores.set(errores)
    this.errorGeneral.set(null)
    if (!sinErrores(errores)) return
    this.enviando.set(true)
    try {
      const { resultado, fundamento, respaldo } = this.d()
      const recibo = await this.registrar(revision.calificacionId, { resultado: resultado as EntradaRevisionDeConocimiento['resultado'], fundamento: fundamento.trim(), respaldo: respaldo.trim() })
      this.calificacionId.set(null)
      this.registro.emit({ ...recibo, usuarioId: revision.usuarioId })
    } catch (e) {
      this.errorGeneral.set(traducirError(e))
    } finally {
      this.enviando.set(false)
    }
  }

  private limpiar(): void {
    this.d.set(VACIO)
    this.errores.set({})
    this.errorGeneral.set(null)
  }
}
