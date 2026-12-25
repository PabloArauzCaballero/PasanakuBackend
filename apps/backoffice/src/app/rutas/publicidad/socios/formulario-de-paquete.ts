import { ChangeDetectionStrategy, Component, computed, input, model, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { accionesDePaquetes } from './dominio/paquetes'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { ContenidoDePaquete, ListaDePaquetes, Paquete } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.paquetes
const TOPES = ['maxProductos', 'maxSucursales', 'maxUsuarios'] as const
const CODIGO = /^[A-Z][A-Z0-9_]{1,39}$/
const ENTERO = /^[1-9]\d{0,5}$/
type Borrador = { codigo: string; nombre: string; descripcion: string; topes: Record<(typeof TOPES)[number], string>; chat: boolean; publicidad: boolean; importacion: boolean; todas: boolean; categorias: ReadonlySet<string> }

const borradorDe = (p: Paquete | null): Borrador => ({
  codigo: p?.codigo ?? '',
  nombre: p?.nombre ?? '',
  descripcion: p?.descripcion ?? '',
  topes: { maxProductos: `${p?.maxProductos ?? ''}`, maxSucursales: `${p?.maxSucursales ?? ''}`, maxUsuarios: `${p?.maxUsuarios ?? ''}` },
  chat: p?.incluyeChat ?? false,
  publicidad: p?.incluyePublicidad ?? false,
  importacion: p?.incluyeImportacion ?? false,
  todas: p?.todasLasCategorias ?? true,
  categorias: new Set(p?.categorias ?? []),
})

/**
 * CU-175 · Crear o editar un paquete, en un diálogo. Un tope vacío es «sin tope» y se dice. Editar viaja con la versión leída:
 * si otra persona lo editó, 409 y no se pisa. Un paquete que ya tienen negocios avisa a cuántos alcanza el cambio.
 */
@Component({
  selector: 'ap-formulario-de-paquete',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Campo, Casilla, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="editado() ? t.editar : t.nuevo" [textoDeConfirmar]="t.guardar" [(abierto)]="abierto" [cargando]="guardando()" [hayCambiosSinGuardar]="sucio()" (confirmar)="guardar()" (cancelar)="abierto.set(false)">
      <div class="formulario">
        @if (editado()?.negocios; as n) { <ap-alerta tono="aviso">{{ t.afecta(n) }}</ap-alerta> }
        @if (!editado()) { <ap-campo [etiqueta]="t.codigo" [ayuda]="t.ayudaCodigo" autocompletar="off" [valor]="b().codigo" (valorChange)="poner({ codigo: $event.toUpperCase() })" [error]="intento() && !codigoValido() ? t.codigoInvalido : error('codigo')" /> }
        <ap-campo [etiqueta]="t.nombre" autocompletar="off" [valor]="b().nombre" (valorChange)="poner({ nombre: $event })" [error]="corto(b().nombre)" />
        <ap-area-de-texto [etiqueta]="t.descripcion" [maximo]="300" [valor]="b().descripcion" (valorChange)="poner({ descripcion: $event })" [error]="corto(b().descripcion)" />
        <fieldset>
          <legend>{{ t.topes }}</legend>
          <p class="nota">{{ t.ayudaTope }}</p>
          <div class="topes">
            @for (k of topes; track k) { <ap-campo [etiqueta]="t[k]" modoDeEntrada="numeric" autocompletar="off" [valor]="b().topes[k]" (valorChange)="tope(k, $event)" [error]="intento() && !topeValido(b().topes[k]) ? t.topeInvalido : undefined" /> }
          </div>
        </fieldset>
        <fieldset>
          <legend>{{ t.incluye }}</legend>
          <ap-casilla [marcada]="b().chat" (marcadaChange)="poner({ chat: $event })">{{ t.chat }}</ap-casilla>
          <ap-casilla [marcada]="b().publicidad" (marcadaChange)="poner({ publicidad: $event })">{{ t.publicidad }}</ap-casilla>
          <ap-casilla [marcada]="b().importacion" (marcadaChange)="poner({ importacion: $event })">{{ t.importacion }}</ap-casilla>
          <ap-casilla [marcada]="b().todas" (marcadaChange)="poner({ todas: $event })">{{ t.todas }}</ap-casilla>
        </fieldset>
        @if (!b().todas) {
          <fieldset [attr.aria-describedby]="faltanCategorias() ? 'error-de-categorias' : null">
            <legend>{{ t.categorias }}</legend>
            <div class="categorias">@for (c of categorias(); track c.codigo) { <ap-casilla [marcada]="b().categorias.has(c.codigo)" (marcadaChange)="categoria(c.codigo, $event)">{{ c.nombre }}</ap-casilla> }</div>
            @if (faltanCategorias()) { <p class="error" id="error-de-categorias" role="alert">{{ t.sinCategorias }}</p> }
          </fieldset>
        }
        <ap-error-de-envio [error]="general()" />
      </div>
    </ap-dialogo>
  `,
  styles: `
    /* El control nativo va oculto con posición absoluta: así el foco por teclado lo trae a la vista dentro del diálogo. */
    ap-casilla { display: block; position: relative; }
    .formulario { display: grid; gap: var(--s4); min-width: 0; }
    fieldset { display: grid; gap: var(--s1); min-width: 0; margin: 0; padding: 0; border: 0; justify-items: start; }
    legend { padding: 0; font-weight: 600; }
    .topes, .categorias { display: grid; gap: var(--s2) var(--s3); width: 100%; grid-template-columns: repeat(auto-fit, minmax(min(100%, 9rem), 1fr)); }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .error { margin: 0; color: var(--err-texto); }
  `,
})
export class FormularioDePaquete {
  readonly categorias = input<ListaDePaquetes['categoriasDisponibles']>([])
  readonly abierto = model(false)
  readonly guardado = output<Paquete>()

  private readonly acciones = accionesDePaquetes()
  protected readonly t = t
  protected readonly topes = TOPES
  protected readonly editado = signal<Paquete | null>(null)
  protected readonly b = signal<Borrador>(borradorDe(null))
  protected readonly sucio = signal(false)
  protected readonly intento = signal(false)
  protected readonly guardando = signal(false)
  private readonly rechazo = signal<Rechazo | null>(null)
  protected readonly general = computed(() => errorGeneral(this.rechazo()))
  protected readonly error = (c: 'codigo') => errorDe(this.rechazo(), c)
  protected readonly codigoValido = computed(() => !!this.editado() || CODIGO.test(this.b().codigo.trim()))
  protected readonly topeValido = (v: string) => !v.trim() || ENTERO.test(v.trim())
  protected readonly corto = (v: string) => (this.intento() && v.trim().length < 2 ? textosSocios.cuenta.obligatorio : undefined)
  protected readonly faltanCategorias = computed(() => this.intento() && !this.b().todas && this.b().categorias.size === 0)

  abrir(p: Paquete | null): void {
    this.editado.set(p)
    this.b.set(borradorDe(p))
    this.sucio.set(false)
    this.intento.set(false)
    this.rechazo.set(null)
    this.abierto.set(true)
  }

  protected poner(parte: Partial<Borrador>): void {
    this.sucio.set(true)
    this.b.update((b) => ({ ...b, ...parte }))
  }
  protected tope(k: (typeof TOPES)[number], v: string): void {
    this.poner({ topes: { ...this.b().topes, [k]: v } })
  }
  protected categoria(codigo: string, si: boolean): void {
    const c = new Set(this.b().categorias)
    if (si) c.add(codigo)
    else c.delete(codigo)
    this.poner({ categorias: c })
  }

  async guardar(): Promise<void> {
    if (this.guardando()) return
    this.intento.set(true)
    const b = this.b()
    if (!this.codigoValido() || b.nombre.trim().length < 2 || b.descripcion.trim().length < 2 || this.faltanCategorias() || !TOPES.every((k) => this.topeValido(b.topes[k]))) return
    const n = (v: string) => (v.trim() ? Number(v.trim()) : null)
    const contenido: ContenidoDePaquete = {
      nombre: b.nombre.trim(), descripcion: b.descripcion.trim(),
      maxProductos: n(b.topes.maxProductos), maxSucursales: n(b.topes.maxSucursales), maxUsuarios: n(b.topes.maxUsuarios),
      incluyeChat: b.chat, incluyePublicidad: b.publicidad, incluyeImportacion: b.importacion,
      todasLasCategorias: b.todas, categorias: b.todas ? [] : [...b.categorias],
    }
    this.guardando.set(true)
    this.rechazo.set(null)
    try {
      const p = this.editado()
      const r = p ? await this.acciones.editar(p, contenido) : await this.acciones.crear(b.codigo.trim(), contenido)
      this.sucio.set(false)
      this.abierto.set(false)
      this.guardado.emit(r)
    } catch (e) {
      this.rechazo.set(traducirRechazo(e))
    } finally {
      this.guardando.set(false)
    }
  }
}
