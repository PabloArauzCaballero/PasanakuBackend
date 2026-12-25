import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { AvisoDeConflicto } from './aviso-de-conflicto'
import { aEntrada, filaVacia, revisar, sinErrores, type ErroresDeFila, type FilaDeBeneficiario } from './dominio/beneficiarios'
import { accionesDeExpediente } from './dominio/expedientes'
import { errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { CriterioDeBeneficiario, ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.beneficiarios

/**
 * CU-143 · Quién está detrás del negocio (D.S. 4904, art. 17). Muestra la declaración vigente con el documento enmascarado;
 * cambiarla es declarar de nuevo a TODAS las personas (el servidor sustituye y conserva la anterior). Cada error va a su
 * campo; lo escrito queda si falla o si otra persona cambió el expediente en el medio.
 */
@Component({
  selector: 'ap-seccion-de-beneficiarios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AvisoDeConflicto, Boton, Campo, Casilla, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    <p class="nota">{{ t.explicacion(umbral()) }}</p>
    @if (declarados().length) {
      <ul class="lista">
        @for (b of declarados(); track b.beneficiarioId) {
          <li><strong>{{ b.nombre }}</strong><span>{{ b.documentoEnmascarado }}</span><span>{{ criterios[b.criterio] }}@if (b.porcentaje) { ({{ b.porcentaje }} %) }</span>@if (b.expuestoPoliticamente) { <span>{{ t.expuesta }}</span> }</li>
        }
      </ul>
    } @else if (!editando()) { <p class="nota">{{ t.vacio }}</p> }
    @if (editable()) {
      @if (!editando()) { <ap-boton [variante]="declarados().length ? 'secundario' : 'primario'" icono="editar" (pulsado)="empezar()">{{ declarados().length ? t.editar : t.agregarPrimera }}</ap-boton> }
      @else {
        @if (declarados().length) { <ap-alerta tono="info">{{ t.reemplaza }}</ap-alerta> }
        <form class="personas" novalidate (submit)="$event.preventDefault(); guardar()">
          @for (f of filas(); track $index; let i = $index) {
            <fieldset>
              <legend>{{ t.persona(i + 1) }}</legend>
              <ap-campo [etiqueta]="t.nombre" autocompletar="off" [valor]="f.nombre" (valorChange)="poner(i, { nombre: $event })" [error]="err(i, 'nombre')" />
              <ap-campo [etiqueta]="t.documento" autocompletar="off" [valor]="f.documento" (valorChange)="poner(i, { documento: $event })" [error]="err(i, 'documento')" />
              <ap-lista-de-opciones [etiqueta]="t.criterio" [opciones]="opciones" [valor]="f.criterio" (valorChange)="poner(i, { criterio: criterio($event) })" />
              @if (f.criterio === 'PARTICIPACION') { <ap-campo [etiqueta]="t.porcentaje" modoDeEntrada="decimal" autocompletar="off" [valor]="f.porcentaje" (valorChange)="poner(i, { porcentaje: $event })" [error]="err(i, 'porcentaje')" /> }
              <ap-casilla class="ancho" [marcada]="f.pep" (marcadaChange)="poner(i, { pep: $event })">{{ t.pep }}</ap-casilla>
              @if (filas().length > 1) { <ap-boton class="ancho" variante="fantasma" tamano="sm" icono="eliminar" (pulsado)="quitar(i)">{{ t.quitar(i + 1) }}</ap-boton> }
            </fieldset>
          }
          @if (deConjunto(); as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (conflicto()) { <ap-aviso-de-conflicto [alDia]="alDia()" (traer)="recargar.emit()" /> }
          <ap-error-de-envio [error]="general()" />
          <div class="acciones">
            <ap-boton icono="mas" [deshabilitado]="filas().length >= 20" (pulsado)="agregar()">{{ t.agregar }}</ap-boton>
            <ap-boton tipo="submit" variante="primario" icono="guardar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ t.guardar }}</ap-boton>
            <ap-boton variante="fantasma" [deshabilitado]="enviando()" (pulsado)="editando.set(false)">{{ t.cancelar }}</ap-boton>
          </div>
        </form>
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; justify-items: start; }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); max-width: 70ch; }
    .lista { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s2); width: 100%; }
    .lista li { display: flex; flex-wrap: wrap; gap: var(--s1) var(--s4); padding: var(--s2) 0; border-bottom: var(--borde-fino) solid var(--border); overflow-wrap: anywhere; }
    .personas { display: grid; gap: var(--s4); width: 100%; min-width: 0; }
    fieldset { display: grid; gap: var(--s3) var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, 16rem), 1fr)); min-width: 0; margin: 0; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); }
    legend { padding: 0 var(--s2); font-weight: 600; }
    .ancho { grid-column: 1 / -1; justify-self: start; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .error { margin: 0; color: var(--err-texto); }
  `,
})
export class SeccionDeBeneficiarios {
  readonly expediente = input.required<ExpedienteDeSocio>()
  readonly editable = input(true)
  readonly cambio = output<ExpedienteDeSocio>()
  readonly recargar = output<void>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  protected readonly criterios = textosSocios.criterios
  protected readonly opciones = (Object.keys(textosSocios.criterios) as CriterioDeBeneficiario[]).map((v) => ({ valor: v, texto: textosSocios.criterios[v] }))
  protected readonly umbral = computed(() => this.expediente().umbralDeParticipacion ?? '20')
  protected readonly declarados = computed(() => this.expediente().beneficiarios ?? [])
  protected readonly editando = signal(false)
  protected readonly filas = signal<FilaDeBeneficiario[]>([filaVacia()])
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  private readonly versionBase = signal(0)
  protected readonly conflicto = computed(() => this.rechazo()?.codigo === 'AP-CU143-13')
  protected readonly alDia = computed(() => (this.expediente().version ?? 0) > this.versionBase())
  protected readonly general = computed(() => (this.conflicto() ? null : errorGeneral(this.rechazo())))
  private readonly revision = computed(() => revisar(this.filas(), this.umbral()))
  protected readonly deConjunto = computed(() => (!this.intento() ? null : this.revision().suma ? t.sumaDeMas : this.revision().gerencia ? t.gerenciaSola : null))
  protected readonly criterio = (v: string) => v as CriterioDeBeneficiario

  protected err(i: number, campo: keyof ErroresDeFila): string | undefined {
    const e = this.intento() ? this.revision().filas[i]?.[campo] : undefined
    return e && { obligatorio: textosSocios.cuenta.obligatorio, documento: t.documentoInvalido, repetido: t.repetido, porcentaje: t.porcentajeInvalido(this.umbral()) }[e]
  }

  protected empezar(): void {
    this.filas.set([filaVacia()])
    this.intento.set(false)
    this.rechazo.set(null)
    this.versionBase.set(this.expediente().version ?? 0)
    this.editando.set(true)
  }
  protected poner(i: number, parte: Partial<FilaDeBeneficiario>): void {
    this.filas.update((fs) => fs.map((f, j) => (j === i ? { ...f, ...parte } : f)))
  }
  protected agregar(): void {
    this.filas.update((fs) => [...fs, filaVacia(fs.at(-1)?.criterio)])
  }
  protected quitar(i: number): void {
    this.filas.update((fs) => fs.filter((_, j) => j !== i))
  }

  async guardar(): Promise<void> {
    if (this.enviando()) return
    this.intento.set(true)
    if (!sinErrores(this.revision())) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const e = await this.acciones.declararBeneficiarios(this.expediente().socioId, this.expediente().version ?? 0, this.filas().map(aEntrada))
      this.editando.set(false)
      this.cambio.emit(e)
    } catch (x) {
      this.rechazo.set(traducirRechazo(x))
    } finally {
      this.enviando.set(false)
    }
  }
}
