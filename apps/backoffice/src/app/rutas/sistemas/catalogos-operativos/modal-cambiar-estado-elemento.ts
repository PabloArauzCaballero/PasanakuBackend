import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { actualizadorElementoCatalogo, bajaElementoCatalogo, type ElementoCatalogoOperativo } from '../dominio/catalogos-operativos'
import { textosSistemas } from '../textos'
import { errorDelServidor } from './errores-de-elemento'
import { textosCatalogos } from './textos-catalogos'

/**
 * Acto con motivo sobre un elemento de catálogo: en modo `estado` lo activa o desactiva (PATCH `{activo, motivo}`) y en
 * modo `baja` lo da de baja lógica (POST `…/baja`). Los dos dejan registro inmutable en la bitácora y comparten todo lo
 * demás: resumen, motivo obligatorio, botón bloqueado mientras guarda y el motivo conservado si el servidor rechaza.
 * Se monta con `@if` y abre el `ap-dialogo` nativo: foco atrapado, `Escape` y vuelta del foco.
 */
@Component({
  selector: 'ap-modal-cambiar-estado-elemento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, ChipEstado, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="titulo()" [textoDeConfirmar]="enviando() ? 'Guardando…' : textoDeConfirmar()" [destructivo]="esBaja() || !nuevoEstado()" [cargando]="enviando()" [confirmarDeshabilitado]="!esValido() || enviando()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="guardar()" (cancelar)="cerrar.emit()">
      <dl class="resumen">
        <div><dt>Elemento</dt><dd>{{ elemento().nombre }} <code>{{ elemento().codigo }}</code></dd></div>
        @if (esBaja()) {
          <div><dt>Efecto</dt><dd>{{ tc.bajaAviso }}</dd></div>
        } @else {
          <div><dt>Nuevo estado</dt><dd><ap-chip-estado [tono]="nuevoEstado() ? 'ok' : 'neutro'">{{ nuevoEstado() ? 'Activo' : 'Inactivo' }}</ap-chip-estado></dd></div>
        }
      </dl>
      <ap-area-de-texto [etiqueta]="t.motivoObligatorio" [(valor)]="motivo" [maximo]="500" [deshabilitado]="enviando()" ayuda="Mínimo 5 caracteres. Queda en la bitácora inmutable." />
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `
    .resumen { display: grid; gap: var(--s2); margin: 0 0 var(--s3); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    .resumen div { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    dt { min-width: calc(var(--s7) * 2); font: var(--t-cuerpo-chico); color: var(--text-2); }
    dd { margin: 0; font: var(--t-cuerpo-chico); color: var(--text); overflow-wrap: anywhere; }
    code { padding: 0 var(--s1); border-radius: var(--r-sm); background: var(--surface); font-family: var(--f-mono); }
  `,
})
export class ModalCambiarEstadoElemento {
  readonly catalogoCodigo = input.required<string>()
  readonly elemento = input.required<ElementoCatalogoOperativo>()
  readonly modo = input<'estado' | 'baja'>('estado')
  readonly cerrar = output<void>()
  readonly guardado = output<void>()

  protected readonly t = textosSistemas.catalogosOperativos
  protected readonly tc = textosCatalogos
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorParaVista | null>(null)
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly esBaja = computed(() => this.modo() === 'baja')
  protected readonly titulo = computed(() => (this.esBaja() ? this.tc.bajaTitulo : this.t.cambiarEstadoTitulo))
  protected readonly textoDeConfirmar = computed(() =>
    this.esBaja() ? this.tc.confirmarBaja : `${this.nuevoEstado() ? this.t.activar : this.t.desactivar} elemento`,
  )
  private readonly actualizar = actualizadorElementoCatalogo()
  private readonly darDeBaja = bajaElementoCatalogo()

  protected nuevoEstado(): boolean {
    return !this.elemento().activo
  }

  protected esValido(): boolean {
    return this.motivo().trim().length >= 5
  }

  protected guardar(): void {
    if (!this.esValido() || this.enviando()) return
    this.enviando.set(true)
    this.error.set(null)
    const codigo = this.catalogoCodigo()
    const id = this.elemento().id
    const motivo = this.motivo().trim()
    const peticion = this.esBaja() ? this.darDeBaja(codigo, id, { motivo }) : this.actualizar(codigo, id, { activo: this.nuevoEstado(), motivo })
    peticion.subscribe({
      next: () => {
        this.enviando.set(false)
        this.guardado.emit()
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.error.set(errorDelServidor(e).general)
      },
    })
  }
}
