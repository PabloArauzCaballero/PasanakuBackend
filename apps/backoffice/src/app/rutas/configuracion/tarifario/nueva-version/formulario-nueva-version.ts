import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import type { TarifarioEnLista } from 'clientes/angular/tarifas/model/tarifarioEnLista'
import type { ErrorTraducido } from '../../../../nucleo/errores'
import {
  armarEntrada,
  borradorVacio,
  CAMPO_DEL_CODIGO,
  exigePreaviso,
  TIPOS_DE_CAMBIO,
  validar,
  type BorradorNuevaVersion,
  type CampoNuevaVersion,
  type ErroresNuevaVersion,
} from './modelo'
import { crearProponerTarifario } from '../dominio/publicar-tarifario'
import type { PropuestaDeTarifario } from '../dominio/propuestas-de-tarifario'
import { textosNuevaVersion } from './textos'

const DIA_MS = 86_400_000

/**
 * CU-34 · «Nueva versión» (lane L9). The current version is immutable (R-TAR-02): this publishes the NEXT one from the
 * base row, which the server leaves EN_PREAVISO with its future start date. Field errors stay next to their field, a
 * server rejection keeps what was typed, and the button is locked while the request is in flight.
 */
@Component({
  selector: 'ap-formulario-nueva-version',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDeSeccion, Alerta, Boton, Campo, Casilla, ListaDeOpciones],
  template: `
    <section class="tarjeta" [attr.aria-labelledby]="idTitulo">
      <ap-cabecera-de-seccion [idTitulo]="idTitulo" [titulo]="t.titulo(base().codigo, base().version)" />
      <p class="ayuda">{{ t.explicacion }}</p>
      <ap-alerta tono="aviso">{{ t.sinConceptos }}</ap-alerta>
      @if (error(); as e) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> }
      <form (submit)="$event.preventDefault(); enviar()" novalidate>
        <ap-campo [etiqueta]="t.campos.nombre" [valor]="b().nombre" (valorChange)="poner('nombre', $event)" [error]="errores().nombre ?? ''" [deshabilitado]="enviando()" />
        <ap-lista-de-opciones [etiqueta]="t.campos.tipoCambio" [opciones]="tipos" [valor]="b().tipoCambio" (valorChange)="poner('tipoCambio', $event)" [error]="errores().tipoCambio ?? ''" [deshabilitado]="enviando()" />
        @if (conPreaviso()) {
          <ap-campo [etiqueta]="t.campos.diasPreaviso" tipo="number" modoDeEntrada="numeric" [ayuda]="t.campos.diasAyuda" [valor]="b().diasPreaviso" (valorChange)="poner('diasPreaviso', $event)" [error]="errores().diasPreaviso ?? ''" [deshabilitado]="enviando()" />
        } @else if (b().tipoCambio) {
          <p class="ayuda">{{ t.campos.sinPreaviso }}</p>
        }
        @if (entraria(); as fecha) { <p class="ayuda" aria-live="polite">{{ t.entraria(fecha) }}</p> }
        <ap-campo [etiqueta]="t.campos.actaComite" [valor]="b().actaComite" (valorChange)="poner('actaComite', $event)" [error]="errores().actaComite ?? ''" [deshabilitado]="enviando()" />
        <ap-campo [etiqueta]="t.campos.urlPublicacion" autocompletar="url" [valor]="b().urlPublicacion" (valorChange)="poner('urlPublicacion', $event)" [error]="errores().urlPublicacion ?? ''" [deshabilitado]="enviando()" />
        <ap-campo [etiqueta]="t.campos.hashDocumento" [ayuda]="t.campos.hashAyuda" [valor]="b().hashDocumento" (valorChange)="poner('hashDocumento', $event)" [error]="errores().hashDocumento ?? ''" [deshabilitado]="enviando()" />
        <ap-campo [etiqueta]="t.campos.canalAviso" [ayuda]="t.campos.canalAyuda" [valor]="b().canalAviso" (valorChange)="poner('canalAviso', $event)" [error]="errores().canalAviso ?? ''" [deshabilitado]="enviando()" />
        <ap-campo [etiqueta]="t.campos.deltaIngresoEstimado(base().monedaBase)" modoDeEntrada="decimal" [ayuda]="t.campos.deltaAyuda" [valor]="b().deltaIngresoEstimado" (valorChange)="poner('deltaIngresoEstimado', $event)" [error]="errores().deltaIngresoEstimado ?? ''" [deshabilitado]="enviando()" />
        <ap-campo [etiqueta]="t.campos.usuariosImpactados" tipo="number" modoDeEntrada="numeric" [valor]="b().usuariosImpactados" (valorChange)="poner('usuariosImpactados', $event)" [error]="errores().usuariosImpactados ?? ''" [deshabilitado]="enviando()" />
        <ap-casilla [marcada]="b().permiteRescisionSinCosto" (marcadaChange)="marcarRescision($event)" [deshabilitada]="enviando()">{{ t.campos.rescision }}</ap-casilla>
        <div class="acciones">
          <ap-boton variante="primario" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : t.enviar }}</ap-boton>
          <ap-boton variante="secundario" [deshabilitado]="enviando()" (pulsado)="cerrar.emit()">{{ t.cancelar }}</ap-boton>
        </div>
      </form>
    </section>
  `,
  styles: `
    .tarjeta { display: grid; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); min-width: 0; }
    form { display: grid; gap: var(--s3); }
    .ayuda { margin: 0; color: var(--text-2); }
    .acciones { display: flex; gap: var(--s2); flex-wrap: wrap; }
  `,
})
export class FormularioNuevaVersion {
  private static secuencia = 0
  protected readonly idTitulo = `ap-nueva-version-${++FormularioNuevaVersion.secuencia}`
  protected readonly t = textosNuevaVersion
  protected readonly tipos = TIPOS_DE_CAMBIO.map((v) => ({ valor: v, texto: textosNuevaVersion.tipos[v] }))

  readonly base = input.required<TarifarioEnLista>()
  readonly publicada = output<PropuestaDeTarifario>()
  readonly cerrar = output<void>()

  private readonly publicar = crearProponerTarifario()
  protected readonly b = signal<BorradorNuevaVersion>(borradorVacio())
  protected readonly errores = signal<ErroresNuevaVersion>({})
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly conPreaviso = computed(() => exigePreaviso(this.b().tipoCambio))
  /** Preview only: the server fixes the real date from its own clock when it publishes. */
  protected readonly entraria = computed(() => {
    const b = this.b()
    if (!b.tipoCambio) return null
    const dias = this.conPreaviso() ? Number(b.diasPreaviso) : 0
    if (!Number.isInteger(dias) || dias < 0 || dias > 90) return null
    return formatearFecha(new Date(Date.now() + dias * DIA_MS).toISOString(), false)
  })

  protected poner(campo: CampoNuevaVersion, valor: string): void {
    this.b.update((b) => ({ ...b, [campo]: valor }))
    this.errores.update((e) => ({ ...e, [campo]: undefined }))
  }

  protected marcarRescision(valor: boolean): void {
    this.b.update((b) => ({ ...b, permiteRescisionSinCosto: valor }))
  }

  protected enviar(): void {
    if (this.enviando()) return
    const errores = validar(this.b())
    this.errores.set(errores)
    this.error.set(null)
    if (Object.keys(errores).length) return

    this.enviando.set(true)
    this.publicar(armarEntrada(this.base(), this.b())).subscribe({
      next: (s) => {
        this.enviando.set(false)
        this.publicada.emit(s)
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        const propio = e.codigo ? this.t.errores[e.codigo] : undefined
        const campo = e.codigo ? CAMPO_DEL_CODIGO[e.codigo] : undefined
        if (campo) this.errores.update((x) => ({ ...x, [campo]: propio ?? e.mensaje }))
        this.error.set(campo ? { ...e, mensaje: this.t.revisarCampos } : propio ? { ...e, mensaje: propio } : e)
      },
    })
  }
}
