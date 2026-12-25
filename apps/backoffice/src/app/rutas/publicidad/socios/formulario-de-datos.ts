import { ChangeDetectionStrategy, Component, type OnInit, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { AvisoDeConflicto } from './aviso-de-conflicto'
import { accionesDeExpediente } from './dominio/expedientes'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { DatosDelNegocio, ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.datos
const CAMPOS = ['razonSocial', 'nit', 'matriculaSeprec', 'domicilioLegal', 'rubro', 'emailContacto', 'telefonoContacto'] as const
type Clave = (typeof CAMPOS)[number]
const NIT = /^\d{5,15}$/
const TELEFONO = /^\+?\d{7,15}$/
const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const leer = (e: ExpedienteDeSocio | null): Record<Clave, string> =>
  Object.fromEntries(CAMPOS.map((c) => [c, e?.[c] ?? ''])) as Record<Clave, string>

/**
 * CU-143 · Los datos del negocio: abre el expediente o lo corrige. Al corregir viaja la versión leída; si otra persona guardó
 * antes, no se pisa nada: se avisa, se trae lo último y se dice QUÉ cambió, con lo escrito intacto. Cada rechazo va a su campo.
 */
@Component({
  selector: 'ap-formulario-de-datos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AvisoDeConflicto, Boton, Campo, ErrorDeEnvio],
  template: `
    @if (guardado()) { <ap-alerta tono="ok">{{ t.guardado }}</ap-alerta> }
    <form class="campos" novalidate (submit)="$event.preventDefault(); guardar()">
      <ap-campo class="ancho" [etiqueta]="t.razonSocial" autocompletar="off" [valor]="v().razonSocial" (valorChange)="poner('razonSocial', $event)" [error]="err('razonSocial')" />
      <ap-campo [etiqueta]="t.nit" [ayuda]="t.ayudaNit" modoDeEntrada="numeric" autocompletar="off" [valor]="v().nit" (valorChange)="poner('nit', $event)" [error]="err('nit')" />
      <ap-campo [etiqueta]="t.matricula" autocompletar="off" [valor]="v().matriculaSeprec" (valorChange)="poner('matriculaSeprec', $event)" [error]="err('matriculaSeprec')" />
      <ap-campo class="ancho" [etiqueta]="t.domicilio" autocompletar="off" [valor]="v().domicilioLegal" (valorChange)="poner('domicilioLegal', $event)" [error]="err('domicilioLegal')" />
      <ap-campo [etiqueta]="t.correo" tipo="email" autocompletar="off" [valor]="v().emailContacto" (valorChange)="poner('emailContacto', $event)" [error]="err('emailContacto')" />
      <ap-campo [etiqueta]="t.telefono" tipo="tel" autocompletar="off" [valor]="v().telefonoContacto" (valorChange)="poner('telefonoContacto', $event)" [error]="err('telefonoContacto')" />
      <ap-campo [etiqueta]="t.rubro" autocompletar="off" [valor]="v().rubro" (valorChange)="poner('rubro', $event)" [error]="err('rubro')" />
      @if (expediente()?.cribado) { <p class="nota ancho">{{ t.invalidaCribado }}</p> }
      @if (conflicto()) { <ap-aviso-de-conflicto class="ancho" [cambios]="cambiosAjenos()" [alDia]="alDia()" (traer)="recargar.emit()" /> }
      <ap-error-de-envio class="ancho" [error]="general()" />
      <div class="ancho"><ap-boton tipo="submit" variante="primario" icono="guardar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ expediente() ? t.guardar : t.abrir }}</ap-boton></div>
    </form>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    .campos { display: grid; gap: var(--s3) var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, 16rem), 1fr)); max-width: 48rem; }
    .ancho { grid-column: 1 / -1; }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class FormularioDeDatos implements OnInit {
  /** Sin expediente: abre uno nuevo. */
  readonly expediente = input<ExpedienteDeSocio | null>(null)
  readonly listo = output<ExpedienteDeSocio>()
  readonly recargar = output<void>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  protected readonly v = signal(leer(null))
  /** Lo que había al empezar a editar: contra esto se sabe qué cambió otra persona. */
  private readonly base = signal(leer(null))
  private readonly versionBase = signal(0)
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly guardado = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly conflicto = computed(() => this.rechazo()?.codigo === 'AP-CU143-13')
  protected readonly alDia = computed(() => (this.expediente()?.version ?? 0) > this.versionBase())
  protected readonly cambiosAjenos = computed(() => {
    const ahora = leer(this.expediente())
    const nombres: Record<Clave, string> = { razonSocial: t.razonSocial, nit: t.nit, matriculaSeprec: t.matricula, domicilioLegal: t.domicilio, rubro: t.rubro, emailContacto: t.correo, telefonoContacto: t.telefono }
    return CAMPOS.filter((c) => ahora[c] !== this.base()[c]).map((c) => ({ campo: nombres[c], valor: ahora[c] || '—' }))
  })
  protected readonly general = computed(() => (this.conflicto() ? null : errorGeneral(this.rechazo())))

  private readonly locales = computed<Partial<Record<Clave, string>>>(() => {
    const v = this.v()
    const largo = (c: Clave, n: number) => v[c].trim().length >= n
    return {
      ...(largo('razonSocial', 2) ? {} : { razonSocial: textosSocios.cuenta.obligatorio }),
      ...(NIT.test(v.nit.trim()) ? {} : { nit: textosSocios.cuenta.nitInvalido }),
      ...(largo('matriculaSeprec', 3) ? {} : { matriculaSeprec: t.matriculaInvalida }),
      ...(largo('domicilioLegal', 5) ? {} : { domicilioLegal: t.domicilioInvalido }),
      ...(CORREO.test(v.emailContacto.trim()) ? {} : { emailContacto: textosSocios.credenciales.correoInvalido }),
      ...(!v.telefonoContacto.trim() || TELEFONO.test(v.telefonoContacto.trim()) ? {} : { telefonoContacto: t.telefonoInvalido }),
    }
  })
  protected readonly err = (c: Clave) => (this.intento() ? this.locales()[c] : undefined) ?? (c === 'nit' ? errorDe(this.rechazo(), 'nit') : undefined)

  ngOnInit(): void {
    this.fijar(this.expediente())
  }

  protected poner(campo: Clave, valor: string): void {
    this.guardado.set(false)
    this.v.update((v) => ({ ...v, [campo]: valor }))
  }

  async guardar(): Promise<void> {
    if (this.enviando()) return
    this.intento.set(true)
    if (Object.keys(this.locales()).length) return
    const e = this.expediente()
    const datos = this.datos()
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      // La versión de lo que se está viendo: tras un conflicto, la que se trajo y se mostró.
      const r = e ? await this.acciones.editar(e.socioId, e.version ?? 0, datos) : await this.acciones.abrir(datos)
      this.fijar(r)
      this.guardado.set(!!e)
      this.listo.emit(r)
    } catch (x) {
      this.rechazo.set(traducirRechazo(x))
    } finally {
      this.enviando.set(false)
    }
  }

  private fijar(e: ExpedienteDeSocio | null): void {
    this.v.set(leer(e))
    this.base.set(leer(e))
    this.versionBase.set(e?.version ?? 0)
    this.intento.set(false)
  }

  private datos(): DatosDelNegocio {
    const v = this.v()
    const opcional = (x: string) => x.trim() || null
    return {
      razonSocial: v.razonSocial.trim(),
      nit: v.nit.trim(),
      matriculaSeprec: v.matriculaSeprec.trim(),
      domicilioLegal: v.domicilioLegal.trim(),
      rubro: opcional(v.rubro),
      emailContacto: v.emailContacto.trim(),
      telefonoContacto: opcional(v.telefonoContacto),
    }
  }
}
