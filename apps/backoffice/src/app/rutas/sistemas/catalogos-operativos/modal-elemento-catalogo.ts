import { ChangeDetectionStrategy, Component, computed, input, output, signal, type OnInit } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { Observable } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { creadorElementoCatalogo, editorElementoCatalogo, type ElementoCatalogoOperativo } from '../dominio/catalogos-operativos'
import { errorDelServidor, validarElemento, type ErroresDeElemento, type FormularioDeElemento } from './errores-de-elemento'
import { textosCatalogos } from './textos-catalogos'

/**
 * Alta (sin `elemento`) o edición (con `elemento`) de un elemento de catálogo operativo. Valida con las reglas del
 * contrato antes de enviar, señala cada error en su campo, bloquea el botón mientras guarda y, si el servidor rechaza,
 * conserva lo escrito. El código sólo se escribe en el alta: después es el identificador que usan otros sistemas.
 */
@Component({
  selector: 'ap-modal-elemento-catalogo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Campo, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="esAlta() ? t.altaTitulo : t.edicionTitulo" [textoDeConfirmar]="enviando() ? t.guardando : esAlta() ? t.guardarAlta : t.guardarEdicion" [cargando]="enviando()" [confirmarDeshabilitado]="enviando()" [puedeDescartar]="puedeCerrar" [hayCambiosSinGuardar]="hayCambios()" [abierto]="true" (confirmar)="guardar()" (cancelar)="cerrar.emit()">
      <div class="campos">
        @if (esAlta()) {
          <ap-campo [etiqueta]="t.codigo" [ayuda]="t.codigoAyuda" [error]="error('codigo')" [deshabilitado]="enviando()" autocompletar="off" [(valor)]="codigo" />
        }
        <ap-campo [etiqueta]="t.nombre" [error]="error('nombre')" [deshabilitado]="enviando()" autocompletar="off" [(valor)]="nombre" />
        <ap-area-de-texto [etiqueta]="t.descripcion" [error]="error('descripcion')" [maximo]="400" [deshabilitado]="enviando()" [(valor)]="descripcion" />
        <ap-campo [etiqueta]="t.orden" tipo="number" modoDeEntrada="numeric" [error]="error('orden')" [deshabilitado]="enviando()" [(valor)]="orden" />
        <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.motivoAyuda" [error]="error('motivo')" [maximo]="500" [deshabilitado]="enviando()" [(valor)]="motivo" />
      </div>
      <ap-error-de-envio [error]="errorGeneral()" />
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; gap: var(--s4); margin-bottom: var(--s3); }`,
})
export class ModalElementoCatalogo implements OnInit {
  readonly catalogoCodigo = input.required<string>()
  readonly elemento = input<ElementoCatalogoOperativo | null>(null)
  readonly cerrar = output<void>()
  readonly guardado = output<ElementoCatalogoOperativo>()

  protected readonly t = textosCatalogos
  protected readonly codigo = signal('')
  protected readonly nombre = signal('')
  protected readonly descripcion = signal('')
  protected readonly orden = signal('')
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly intentado = signal(false)
  protected readonly errorGeneral = signal<ErrorParaVista | null>(null)
  private readonly delServidor = signal<ErroresDeElemento>({})
  private readonly crear = creadorElementoCatalogo()
  private readonly editar = editorElementoCatalogo()
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly esAlta = computed(() => this.elemento() === null)

  private readonly formulario = computed<FormularioDeElemento>(() => ({
    codigo: this.codigo(), nombre: this.nombre(), descripcion: this.descripcion(), orden: this.orden(), motivo: this.motivo(),
  }))
  private readonly locales = computed(() => validarElemento(this.formulario(), this.esAlta()))
  private readonly inicial = signal<FormularioDeElemento | null>(null)
  protected readonly hayCambios = computed(() => JSON.stringify(this.formulario()) !== JSON.stringify(this.inicial()))

  ngOnInit(): void {
    const e = this.elemento()
    if (e) {
      this.nombre.set(e.nombre)
      this.descripcion.set(e.descripcion)
      this.orden.set(String(e.orden))
    }
    this.inicial.set(this.formulario())
  }

  /** El error del servidor manda sobre el local hasta que la persona vuelve a enviar. */
  protected error(campo: keyof FormularioDeElemento): string | undefined {
    return this.delServidor()[campo] ?? (this.intentado() ? this.locales()[campo] : undefined)
  }

  protected guardar(): void {
    if (this.enviando()) return
    this.intentado.set(true)
    this.delServidor.set({})
    this.errorGeneral.set(null)
    if (Object.keys(this.locales()).length > 0) return
    this.enviando.set(true)
    this.enviar().subscribe({
      next: (e) => {
        this.enviando.set(false)
        this.guardado.emit(e)
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        const { campos, general } = errorDelServidor(e)
        this.delServidor.set(campos)
        this.errorGeneral.set(general)
      },
    })
  }

  private enviar(): Observable<ElementoCatalogoOperativo> {
    const f = this.formulario()
    const base = { nombre: f.nombre.trim(), descripcion: f.descripcion.trim(), orden: Number(f.orden), motivo: f.motivo.trim() }
    const e = this.elemento()
    if (!e) return this.crear(this.catalogoCodigo(), { ...base, codigo: f.codigo.trim() })
    return this.editar(this.catalogoCodigo(), e.id, { ...base, version: e.version ?? 0 })
  }
}
