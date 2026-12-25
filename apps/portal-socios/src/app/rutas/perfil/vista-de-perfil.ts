import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, effect, inject, signal } from '@angular/core'
import type { EntradaPerfilDelSocio, PerfilDelPortal } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import type { Plano } from '../../nucleo/plano'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'

type Perfil = Plano<PerfilDelPortal>
type Editable = 'descripcion' | 'rubro' | 'emailContacto' | 'telefonoContacto'
const EDITABLES: readonly Editable[] = ['descripcion', 'rubro', 'emailContacto', 'telefonoContacto']
/** Lo que `EntradaPerfilDelSocio` (publicidad.yaml) admite; el servidor lo vuelve a exigir, acá se avisa antes de enviar. */
const TELEFONO = /^\+?\d{7,15}$/
const MAXIMO_RUBRO = 60
const MAXIMO_CORREO = 120

/**
 * CU-146 · el perfil del negocio. Los datos legales (los `camposProtegidos` del contrato) se muestran de solo lectura
 * con «Lo cambia Operaciones»; lo que ven los clientes lo edita solo ADMIN (el servidor igual lo exige). Un
 * AP-CU146-01 vuelve al campo que nombra su `detalle.campo`; lo escrito no se pierde ante una falla (95.3.3).
 */
@Component({
  selector: 'ap-vista-de-perfil',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CabeceraDePagina, Campo, EstadoDePantalla, SeccionClaveValor, ErrorDeLectura],
  template: `
    <ap-cabecera-de-pagina eyebrow="Cuenta" titulo="Perfil del negocio" descripcion="Lo que ven tus clientes en la tienda y los datos legales con los que operás." />
    <ap-estado-de-pantalla [recurso]="perfil" etiquetaDeCarga="Cargando el perfil" mensajeVacio="Todavía no hay un perfil para este negocio." (reintentar)="perfil.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="perfil.reload()" /></ng-template>
      @if (perfil.hasValue()) {
        <div class="columnas">
          <form class="tarjeta" novalidate aria-labelledby="titulo-publico" (submit)="$event.preventDefault(); guardar()">
            <h2 id="titulo-publico">Lo que ven tus clientes</h2>
            @if (!puedeEditar()) { <ap-alerta tono="info">Solo una persona con rol Administración puede cambiar estos datos.</ap-alerta> }
            <ap-area-de-texto etiqueta="Descripción" [maximo]="500" [(valor)]="descripcion" [deshabilitado]="!puedeEditar()" [error]="errorDe('descripcion')" (valorChange)="limpiar()" ayuda="Contá en pocas líneas qué vendés y por qué elegirte." />
            <ap-campo etiqueta="Rubro" [(valor)]="rubro" [deshabilitado]="!puedeEditar()" [error]="errorDe('rubro')" (valorChange)="limpiar()" />
            <ap-campo etiqueta="Correo de contacto" tipo="email" autocompletar="email" [(valor)]="emailContacto" [deshabilitado]="!puedeEditar()" [error]="errorDe('emailContacto')" (valorChange)="limpiar()" />
            <ap-campo etiqueta="Teléfono de contacto" tipo="tel" autocompletar="tel" [(valor)]="telefonoContacto" [deshabilitado]="!puedeEditar()" [error]="errorDe('telefonoContacto')" (valorChange)="limpiar()" ayuda="Con el código de país, por ejemplo +591." />
            @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
            @if (guardado()) { <ap-alerta tono="ok">Guardamos los cambios. Tus clientes ya los ven.</ap-alerta> }
            @if (puedeEditar()) {
              <div class="acciones">
                <ap-boton tipo="submit" variante="primario" icono="guardar" [cargando]="enviando()" [deshabilitado]="!hayCambios()">{{ enviando() ? 'Guardando…' : 'Guardar cambios' }}</ap-boton>
                <ap-boton variante="fantasma" [deshabilitado]="enviando() || !hayCambios()" (pulsado)="restaurar()">Descartar</ap-boton>
              </div>
            }
          </form>
          <ap-seccion-clave-valor titulo="Datos legales" descripcion="Lo cambia Operaciones: escribinos si hay que corregir alguno." [items]="legales()" />
        </div>
      }
    </ap-estado-de-pantalla>
  `,
  styles: `
    :host { display: grid; gap: var(--s5); }
    .columnas { display: grid; grid-template-columns: minmax(0, 3fr) minmax(0, 2fr); gap: var(--s5); align-items: start; }
    .tarjeta { display: grid; gap: var(--s4); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    @media (max-width: 64rem) { .columnas { grid-template-columns: minmax(0, 1fr); } }
  `,
})
export class VistaDePerfil {
  private readonly url = crearUrlDelSocio()
  private readonly api = crearApiDelSocio()
  private readonly socio = inject(SocioActivo)
  private readonly clave = new ClaveDeOperacion()
  readonly perfil = httpResource<Perfil>(() => this.url('/perfil'))

  protected readonly descripcion = signal('')
  protected readonly rubro = signal('')
  protected readonly emailContacto = signal('')
  protected readonly telefonoContacto = signal('')
  protected readonly enviando = signal(false)
  protected readonly guardado = signal(false)
  protected readonly error = signal<ErrorDeFormulario<Editable> | null>(null)
  protected readonly puedeEditar = computed(() => this.socio.tiene('PERFIL_EDITAR'))

  protected readonly legales = computed<ClaveValor[]>(() => {
    const p = this.perfil.hasValue() ? this.perfil.value() : null
    if (!p) return []
    return [
      { etiqueta: 'Razón social', valor: p.razonSocial },
      { etiqueta: 'NIT', valor: p.nit, mono: true },
      { etiqueta: 'Matrícula de comercio', valor: p.matriculaSeprec },
      { etiqueta: 'Domicilio legal', valor: p.domicilioLegal },
      { etiqueta: 'Representante legal', valor: p.representanteLegal },
    ]
  })

  private readonly cambios = computed<Plano<EntradaPerfilDelSocio>>(() => {
    const p = this.perfil.hasValue() ? this.perfil.value() : null
    if (!p) return {}
    const actual: Record<Editable, string> = { descripcion: this.descripcion(), rubro: this.rubro(), emailContacto: this.emailContacto(), telefonoContacto: this.telefonoContacto() }
    const salida: Record<string, string | null> = {}
    for (const c of EDITABLES) if ((p[c] ?? '') !== actual[c].trim()) salida[c] = actual[c].trim() || (c === 'emailContacto' ? '' : null)
    return salida as Plano<EntradaPerfilDelSocio>
  })
  protected readonly hayCambios = computed(() => Object.keys(this.cambios()).length > 0)

  constructor() {
    // Cada vez que llega el perfil del servidor, el formulario arranca de él (nunca pisa lo escrito ante un error).
    effect(() => {
      if (this.perfil.hasValue()) this.restaurar()
    })
  }

  protected errorDe(campo: Editable): string | undefined {
    const e = this.error()
    return e?.campo === campo ? e.mensaje : undefined
  }

  protected limpiar(): void {
    this.error.set(null)
    this.guardado.set(false)
  }

  protected restaurar(): void {
    const p = this.perfil.value()
    if (!p) return
    this.descripcion.set(p.descripcion ?? '')
    this.rubro.set(p.rubro ?? '')
    this.emailContacto.set(p.emailContacto ?? '')
    this.telefonoContacto.set(p.telefonoContacto ?? '')
    this.error.set(null)
  }

  private invalido(): { campo: Editable; mensaje: string } | null {
    const telefono = this.telefonoContacto().trim()
    if (!/^\S+@\S+\.\S+$/.test(this.emailContacto().trim()) || this.emailContacto().trim().length > MAXIMO_CORREO) return { campo: 'emailContacto', mensaje: 'Escribí un correo válido, por ejemplo ventas@tunegocio.com.' }
    if (telefono && !TELEFONO.test(telefono)) return { campo: 'telefonoContacto', mensaje: 'Escribí solo números, de 7 a 15 dígitos, con el código de país si querés, por ejemplo +59171234567.' }
    if (this.rubro().trim().length > MAXIMO_RUBRO) return { campo: 'rubro', mensaje: `El rubro admite hasta ${MAXIMO_RUBRO} caracteres.` }
    return null
  }

  protected guardar(): void {
    if (this.enviando() || !this.puedeEditar() || !this.hayCambios()) return
    const invalido = this.invalido()
    if (invalido) return this.error.set({ ...invalido, sinConfirmar: false })
    this.enviando.set(true)
    this.guardado.set(false)
    this.api.editarPerfil(this.cambios(), this.clave.valor()).subscribe({
      next: (p) => {
        this.clave.cerrar()
        this.enviando.set(false)
        this.perfil.set(p)
        this.guardado.set(true)
      },
      error: (e: ErrorTraducido) => {
        this.clave.cerrar(e)
        this.enviando.set(false)
        const cambiados = Object.keys(this.cambios()) as Editable[]
        this.error.set(errorDeFormulario(e, {}, EDITABLES, cambiados.length === 1 ? cambiados[0] : undefined))
      },
    })
  }
}
