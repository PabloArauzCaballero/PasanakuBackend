import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, type WritableSignal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import { borradorDe, CAMPOS_DE_PRODUCTO, cambiosDe, entradaDeAlta, errorDeImagen, faltasDe, vuelveAModeracion, type Borrador, type CampoDeProducto, type Producto } from './dominio/productos'

const POR_CODIGO: Partial<Record<string, CampoDeProducto>> = { 'AP-CU147-03': 'categoria', 'AP-CU147-05': 'imagen' }

/**
 * CU-147 · alta y edición de un producto en un cajón lateral, sin dejar la lista. El alta crea un BORRADOR que va a
 * moderación; editar manda solo lo que cambió. La imagen es una segunda operación (con su propia clave): si el
 * producto se guardó y la imagen no, se dice eso exactamente y el reintento solo sube la imagen. Lo escrito no se
 * pierde ante un error (95.3.3) y el botón se bloquea mientras envía (95.3.4).
 */
@Component({
  selector: 'ap-formulario-de-producto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CajonLateral, Campo, CampoMonto, ListaDeOpciones],
  template: `
    <ap-cajon-lateral [titulo]="actual() ? 'Editar producto' : 'Nuevo producto'" [(abierto)]="abierto">
      <form id="form-producto" novalidate (submit)="$event.preventDefault(); guardar()">
        @if (!actual()) { <ap-alerta tono="info">El producto se crea como borrador. Moderación lo revisa y, cuando lo aprueba, lo podés publicar.</ap-alerta> }
        <ap-campo etiqueta="Título" [(valor)]="b.titulo" [error]="errorDe('titulo')" (valorChange)="tocar()" />
        <ap-area-de-texto etiqueta="Descripción" [maximo]="2000" [(valor)]="b.texto" [error]="errorDe('texto')" (valorChange)="tocar()" ayuda="Material, medidas, qué incluye. Opcional." />
        <div class="par">
          <ap-campo-monto etiqueta="Precio" [(valor)]="b.precio" [error]="errorDe('precio')" (valorChange)="tocar()" ayuda="En bolivianos, con centavos." />
          <ap-lista-de-opciones etiqueta="Categoría" [opciones]="categorias()" [(valor)]="b.categoria" [error]="errorDe('categoria')" (valorChange)="tocar()" />
        </div>
        <div class="par">
          <ap-campo etiqueta="Stock" tipo="number" modoDeEntrada="numeric" [(valor)]="b.stock" [error]="errorDe('stock')" (valorChange)="tocar()" ayuda="Vacío: sin límite." />
          <ap-campo etiqueta="Entrega en días" tipo="number" modoDeEntrada="numeric" [(valor)]="b.entregaEstimadaDias" [error]="errorDe('entregaEstimadaDias')" (valorChange)="tocar()" />
        </div>
        <div class="imagen">
          <label for="imagen-producto">Imagen <span class="opcional">(opcional)</span></label>
          <input id="imagen-producto" type="file" accept="image/jpeg,image/png,image/webp" [attr.aria-invalid]="errorDe('imagen') ? 'true' : null" [attr.aria-describedby]="errorDe('imagen') ? 'imagen-error' : 'imagen-ayuda'" (change)="elegirImagen($event)" />
          @if (errorDe('imagen'); as e) { <p id="imagen-error" class="error" role="alert">{{ e }}</p> }
          @else { <p id="imagen-ayuda" class="ayuda">JPEG, PNG o WebP de hasta 5 MB.@if (actual()?.imagenUrl) { Elegir otra reemplaza la actual.}</p> }
        </div>
        @if (aviso(); as a) { <ap-alerta tono="aviso">{{ a }}</ap-alerta> }
        @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
      </form>
      <ap-boton acciones variante="fantasma" [deshabilitado]="enviando()" (pulsado)="abierto.set(false)">Cancelar</ap-boton>
      <ap-boton acciones variante="primario" icono="guardar" [cargando]="enviando()" (pulsado)="guardar()">{{ enviando() ? 'Guardando…' : actual() ? 'Guardar cambios' : 'Crear producto' }}</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .par { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); gap: var(--s4); }
    .imagen { display: grid; gap: var(--s2); }
    label { font: var(--t-cuerpo-fuerte); color: var(--text); }
    .opcional, .ayuda { font: var(--t-ayuda); color: var(--text-3); margin: 0; }
    .error { font: var(--t-ayuda); color: var(--err-texto); margin: 0; }
    input[type='file'] { min-height: var(--area-tactil); font: var(--t-cuerpo); color: var(--text-2); }
    input[type='file']:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class FormularioDeProducto {
  private readonly api = crearApiDelSocio()
  private readonly claveDatos = new ClaveDeOperacion()
  private readonly claveImagen = new ClaveDeOperacion()
  readonly producto = input<Producto | null>(null)
  readonly categorias = input<Opcion[]>([])
  readonly abierto = model(false)
  readonly guardado = output<{ producto: Producto; nuevo: boolean; aModeracion: boolean }>()

  /** El producto sobre el que se trabaja: el recibido o, tras un alta cuya imagen falló, el recién creado. */
  protected readonly actual = signal<Producto | null>(null)
  protected readonly b: { [K in keyof Borrador]: WritableSignal<string> } = {
    titulo: signal(''), texto: signal(''), precio: signal(''), stock: signal(''), entregaEstimadaDias: signal(''), categoria: signal(''),
  }
  private readonly archivo = signal<File | null>(null)
  protected readonly enviando = signal(false)
  protected readonly intentado = signal(false)
  protected readonly error = signal<ErrorDeFormulario<CampoDeProducto> | null>(null)
  protected readonly aviso = signal<string | null>(null)
  private readonly borrador = computed<Borrador>(() => ({
    titulo: this.b.titulo(), texto: this.b.texto(), precio: this.b.precio(), stock: this.b.stock(), entregaEstimadaDias: this.b.entregaEstimadaDias(), categoria: this.b.categoria(),
  }))
  private readonly faltas = computed(() => faltasDe(this.borrador()))

  constructor() {
    // Al abrir, el formulario arranca del producto elegido (o vacío). Mientras está abierto no se pisa lo escrito.
    effect(() => {
      if (!this.abierto()) return
      const p = this.producto()
      this.actual.set(p)
      const inicial = borradorDe(p)
      for (const k of Object.keys(inicial) as (keyof Borrador)[]) this.b[k].set(inicial[k])
      this.archivo.set(null)
      this.intentado.set(false)
      this.error.set(null)
      this.aviso.set(null)
    })
  }

  protected errorDe(campo: CampoDeProducto): string | undefined {
    const e = this.error()
    if (e?.campo === campo) return e.mensaje
    return this.intentado() && campo !== 'imagen' ? this.faltas()[campo] : undefined
  }

  protected tocar(): void {
    if (this.error()?.campo !== 'imagen') this.error.set(null)
  }

  protected elegirImagen(evento: Event): void {
    const archivo = (evento.target as HTMLInputElement).files?.[0] ?? null
    this.error.set(archivo && errorDeImagen(archivo) ? { campo: 'imagen', mensaje: errorDeImagen(archivo)!, sinConfirmar: false } : null)
    this.archivo.set(archivo)
  }

  protected guardar(): void {
    if (this.enviando()) return
    this.intentado.set(true)
    const archivo = this.archivo()
    if (Object.keys(this.faltas()).length > 0 || (archivo && errorDeImagen(archivo))) return
    const p = this.actual()
    const cambios = p ? cambiosDe(p, this.borrador()) : null
    if (p && cambios && Object.keys(cambios).length === 0 && !archivo) return this.abierto.set(false)
    this.enviando.set(true)
    this.error.set(null)
    const datos$ = !p ? this.api.crearProducto(entradaDeAlta(this.borrador()), this.claveDatos.valor()) : Object.keys(cambios!).length ? this.api.editarProducto(p.publicacionId, cambios!, this.claveDatos.valor()) : null
    const aModeracion = !p || vuelveAModeracion(cambios!, !!archivo)
    if (!datos$) return this.subirImagen(p!, archivo!, false, aModeracion)
    datos$.subscribe({
      next: (guardado) => {
        this.claveDatos.cerrar()
        if (archivo) return this.subirImagen(guardado, archivo, !p, aModeracion)
        this.terminar(guardado, !p, aModeracion)
      },
      error: (e: ErrorTraducido) => this.fallar(this.claveDatos, e),
    })
  }

  private subirImagen(p: Producto, archivo: File, nuevo: boolean, aModeracion: boolean): void {
    this.api.subirImagen(p.publicacionId, archivo, this.claveImagen.valor()).subscribe({
      next: (conImagen) => {
        this.claveImagen.cerrar()
        this.terminar(conImagen, nuevo, aModeracion)
      },
      error: (e: ErrorTraducido) => {
        // Los datos quedaron guardados: desde acá, guardar de nuevo solo reintenta la imagen.
        this.actual.set(p)
        this.aviso.set('Guardamos los datos del producto, pero no la imagen. Elegí otra o volvé a intentar.')
        this.fallar(this.claveImagen, e.estado === 413 ? { ...e, mensaje: 'La imagen pesa más de 5 MB. Elegí una más liviana.' } : e, 'imagen')
      },
    })
  }

  private terminar(p: Producto, nuevo: boolean, aModeracion: boolean): void {
    this.enviando.set(false)
    this.guardado.emit({ producto: p, nuevo, aModeracion })
    this.abierto.set(false)
  }

  private fallar(clave: ClaveDeOperacion, e: ErrorTraducido, campo?: CampoDeProducto): void {
    clave.cerrar(e)
    this.enviando.set(false)
    const traducido = errorDeFormulario(e, POR_CODIGO, CAMPOS_DE_PRODUCTO)
    this.error.set(campo && !traducido.campo ? { ...traducido, campo } : traducido)
  }
}
