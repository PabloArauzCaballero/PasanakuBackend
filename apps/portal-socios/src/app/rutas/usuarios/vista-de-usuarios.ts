import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import type { ListaDeUsuariosDelSocio } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import type { Plano } from '../../nucleo/plano'
import { SocioActivo } from '../../nucleo/socio-activo'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { crearApiDeUsuarios, enPalabras } from './dominio/api-de-usuarios'
import { faltaDe, mismoAcceso, type Acceso } from './dominio/permisos'
import { accesoDe, accesoDelUsuario, alcanceDe, esUltimoAdmin, NOMBRE_DE_PLANTILLA, plantillaDe, porAbrir, puedeMas, TEXTO_DE_ACCESO, type Usuario } from './dominio/usuarios'
import { EditorDeAcceso } from './editor-de-acceso'
import { InvitacionDeUsuario } from './invitacion-de-usuario'

/**
 * CU-145 · las personas que usan el portal del negocio. Invitar, cambiar qué puede hacer y dónde, reenviar la invitación y
 * revocar, cada uno con su `Idempotency-Key` y bloqueado mientras viaja. Guardar lleva la versión que se leyó: si otra persona
 * cambió a ese usuario, se avisa y no se pisa. La única administración que puede entrar no se quita (AP-CU145-04) y a quien
 * puede más que uno no se lo administra (AP-CU145-11): se dice en su fila antes de intentarlo.
 */
@Component({
  selector: 'ap-vista-de-usuarios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, Dialogo, DialogoDeConfirmacion, EstadoDePantalla, EditorDeAcceso, Fecha, InvitacionDeUsuario, TablaDeDatos, ErrorDeLectura],
  template: `
    <div class="encabezado">
      <ap-cabecera-de-pagina eyebrow="Cuenta" titulo="Usuarios" descripcion="Quiénes entran al portal de tu negocio y qué puede hacer cada uno." />
      <ap-boton variante="primario" icono="personaMas" (pulsado)="aviso.set(null); invitando.set(true)">Invitar persona</ap-boton>
    </div>
    @if (aviso(); as a) { <ap-alerta [tono]="a.tono">{{ a.texto }}</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="usuarios" [vacio]="sinItems" mensajeVacio="Todavía no hay otras personas en el portal. Invitá a quien atiende tus ventas o tus reseñas." accionVacio="Invitar persona" (actuarEnVacio)="invitando.set(true)" etiquetaDeCarga="Cargando los usuarios" (reintentar)="usuarios.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="usuarios.reload()" /></ng-template>
      <ap-tabla-de-datos titulo="Usuarios del portal" [tituloVisible]="false" [columnas]="columnas" [filas]="filas()" [identidad]="porId" [cabecera]="true" textoRegistros="Personas">
        <ng-template #celda let-u let-c="columna">
          @switch (c.clave) {
            @case ('nombre') { <span class="pila"><span class="nombre">{{ u.nombre }}@if (u.esMio) { (vos) }</span> @if (u.correoEnmascarado) { <span class="sub">{{ u.correoEnmascarado }}</span> }</span> }
            @case ('rol') { <span class="pila">{{ nombre(u) }} <span class="sub">{{ detalle(u) }}</span></span> }
            @case ('estado') {
              @let e = textoDeAcceso(u);
              <span class="pila"><ap-chip-estado [tono]="e.tono">{{ e.texto }}</ap-chip-estado>@if (u.acceso?.invitacionVenceEn; as v) { <span class="sub">vence <ap-fecha [iso]="v" /></span> }</span>
            }
            @case ('creadoEn') { <ap-fecha [iso]="u.creadoEn" /> }
            @case ('representanteId') {
              @if (u.estado === 'ACTIVO') {
                <span class="acciones">
                  @if (pendiente(u)) { <ap-boton tamano="sm" variante="secundario" icono="enviar" [cargando]="ocupado() === 'reenvio' && elegido()?.representanteId === u.representanteId" [deshabilitado]="!!ocupado() || !!traba(u)" (pulsado)="reenviar(u)">Reenviar<span class="oculto"> la invitación a {{ u.nombre }}</span></ap-boton> }
                  <ap-boton tamano="sm" variante="secundario" icono="editar" [deshabilitado]="!!ocupado() || !!traba(u)" (pulsado)="abrirAcceso(u)">Cambiar acceso<span class="oculto"> de {{ u.nombre }}</span></ap-boton>
                  <ap-boton tamano="sm" variante="fantasma" icono="prohibido" [deshabilitado]="!!ocupado() || !!traba(u)" (pulsado)="elegir(u); revocando.set(true)">Revocar<span class="oculto"> a {{ u.nombre }}</span></ap-boton>
                </span>
                @if (traba(u); as t) { <span class="sub traba">{{ t }}</span> }
              }
            }
          }
        </ng-template>
      </ap-tabla-de-datos>
    </ap-estado-de-pantalla>

    <ap-invitacion-de-usuario [(abierto)]="invitando" [miAlcance]="miAlcance()" (invitado)="alInvitar($event)" />
    <ap-dialogo [titulo]="'Acceso de ' + (elegido()?.nombre ?? '')" textoDeConfirmar="Guardar acceso" [cargando]="ocupado() === 'acceso'" [confirmarDeshabilitado]="sinCambios()" [hayCambiosSinGuardar]="!sinCambios()" [(abierto)]="editando" (confirmar)="guardarAcceso()">
      @if (editando()) { <ap-editor-de-acceso [(acceso)]="acceso" [miAlcance]="miAlcance()" [intento]="intento()" /> }
      @if (errorDeAcceso(); as e) {
        <div role="alert"><ap-alerta [tono]="conflicto() ? 'aviso' : 'error'">{{ e.mensaje }} @if (conflicto() && elegido(); as u) { Ahora tiene: {{ nombre(u) }}, {{ detalle(u) }}. Lo que elegiste sigue marcado. }</ap-alerta></div>
      }
    </ap-dialogo>
    <ap-dialogo-de-confirmacion [titulo]="'¿Revocar el acceso de ' + (elegido()?.nombre ?? '') + '?'" descripcion="Deja de poder entrar al portal de tu negocio en este momento, aunque tenga la sesión abierta. Si trabaja en otro negocio, ahí no cambia nada. Para volver a darle acceso, lo invitás de nuevo." textoDeConfirmar="Revocar acceso" [destructivo]="true" [cargando]="ocupado() === 'revocacion'" [(abierto)]="revocando" (confirmar)="revocar()" />
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .encabezado { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: var(--s3); }
    .nombre { display: block; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .sub { display: block; font: var(--t-ayuda); color: var(--text-3); }
    .pila { display: grid; gap: var(--s1); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .traba { max-width: calc(var(--s7) * 5); white-space: normal; }
    /* La columna de acciones queda fija a la derecha: con los botones en fila tapaba el acceso. */
    @media (min-width: 40em) and (max-width: 64em) { .acciones { flex-direction: column; align-items: flex-start; } .traba { max-width: calc(var(--s7) * 3.5); } }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class VistaDeUsuarios {
  private readonly url = crearUrlDelSocio()
  private readonly api = crearApiDeUsuarios()
  private readonly clave = new ClaveDeOperacion()
  private readonly socio = inject(SocioActivo)
  readonly usuarios = httpResource<Plano<ListaDeUsuariosDelSocio>>(() => this.url('/usuarios'))
  protected readonly filas = computed<Usuario[]>(() => (this.usuarios.hasValue() ? this.usuarios.value().items : []))
  protected readonly miAlcance = computed(() => alcanceDe(this.socio.socio()))
  protected readonly invitando = signal(false)
  protected readonly editando = signal(false)
  protected readonly revocando = signal(false)
  protected readonly intento = signal(false)
  private readonly elegidoId = signal<string | null>(null)
  /** Siempre la fila al día: tras un conflicto, trae la versión y el acceso que guardó la otra persona. */
  protected readonly elegido = computed(() => this.filas().find((u) => u.representanteId === this.elegidoId()) ?? null)
  /** El fallo de guardar se muestra en el diálogo, con lo elegido intacto. */
  protected readonly errorDeAcceso = signal<ErrorTraducido | null>(null)
  protected readonly conflicto = computed(() => this.errorDeAcceso()?.codigo === 'AP-CU145-12')
  protected readonly acceso = signal<Acceso>({ plantilla: 'A_MEDIDA', permisos: new Set(), todas: true, sucursales: new Set() })
  protected readonly ocupado = signal<false | 'acceso' | 'revocacion' | 'reenvio'>(false)
  protected readonly aviso = signal<{ tono: 'ok' | 'error'; texto: string } | null>(null)
  protected readonly sinItems = (l: Plano<ListaDeUsuariosDelSocio>): boolean => l.items.length === 0
  protected readonly porId = (u: Usuario): string => u.representanteId
  protected readonly nombre = (u: Usuario): string => NOMBRE_DE_PLANTILLA[plantillaDe(u)]
  protected readonly textoDeAcceso = (u: Usuario) => TEXTO_DE_ACCESO[accesoDe(u)]
  protected readonly pendiente = porAbrir
  protected readonly sinCambios = computed(() => !!this.elegido() && mismoAcceso(this.acceso(), accesoDelUsuario(this.elegido()!)))
  protected readonly columnas: Columna<Usuario>[] = [
    { clave: 'nombre', titulo: 'Persona' }, { clave: 'rol', titulo: 'Qué puede hacer' }, { clave: 'estado', titulo: 'Acceso' },
    { clave: 'creadoEn', titulo: 'Desde' }, { clave: 'representanteId', titulo: 'Acciones', fijaDerecha: true },
  ]

  protected detalle(u: Usuario): string {
    if (esUltimoAdmin(u, this.filas())) return 'Única persona con Administración que puede entrar'
    const n = u.sucursales?.length ?? 0
    const donde = u.todasLasSucursales === false ? (n === 1 ? 'En 1 sucursal' : `En ${n} sucursales`) : 'En todo el negocio'
    return plantillaDe(u) === 'A_MEDIDA' ? `${u.permisos?.length ?? 0} permisos · ${donde}` : donde
  }

  /** Por qué no se lo puede tocar, o `null`. */
  protected traba(u: Usuario): string | null {
    if (esUltimoAdmin(u, this.filas())) return 'Para cambiarlo, primero dale Administración a otra persona.'
    return puedeMas(u, this.miAlcance()) ? 'Puede más que vos: lo cambia alguien con Administración.' : null
  }

  protected alInvitar(u: Plano<{ nombre: string; invitacionEnviada?: boolean | null }>): void {
    const texto = u.invitacionEnviada === false ? `${u.nombre} ya tenía cuenta: le avisamos por correo y entra con su clave de siempre.` : `Invitamos a ${u.nombre}. Le llega un correo para crear su clave.`
    this.aviso.set({ tono: 'ok', texto })
    this.usuarios.reload()
  }

  protected elegir(u: Usuario): void {
    this.elegidoId.set(u.representanteId)
    this.errorDeAcceso.set(null)
  }

  protected abrirAcceso(u: Usuario): void {
    this.elegir(u)
    this.acceso.set(accesoDelUsuario(u))
    this.intento.set(false)
    this.aviso.set(null)
    this.editando.set(true)
  }

  protected guardarAcceso(): void {
    const u = this.elegido()
    this.intento.set(true)
    if (!u || this.ocupado() || this.sinCambios() || faltaDe(this.acceso())) return
    this.errorDeAcceso.set(null)
    this.ocupar('acceso', this.api.cambiarAcceso(u.representanteId, u.version ?? 0, this.acceso(), this.clave.valor(`acceso ${u.representanteId}`)), `Guardamos el acceso de ${u.nombre}. Vale desde su próximo clic.`)
  }

  protected reenviar(u: Usuario): void {
    if (this.ocupado()) return
    this.elegir(u)
    this.ocupar('reenvio', this.api.reenviar(u.representanteId, this.clave.valor(`reenvio ${u.representanteId}`)), `Le mandamos otra invitación a ${u.nombre}. El enlace anterior ya no sirve.`)
  }

  protected revocar(): void {
    const u = this.elegido()
    if (!u || this.ocupado()) return
    this.ocupar('revocacion', this.api.revocar(u.representanteId, this.clave.valor(`baja ${u.representanteId}`)), `${u.nombre} ya no tiene acceso al portal.`)
  }

  private ocupar(que: 'acceso' | 'revocacion' | 'reenvio', op: ReturnType<ReturnType<typeof crearApiDeUsuarios>['revocar']>, exito: string): void {
    this.ocupado.set(que)
    op.subscribe({
      next: () => this.cerrar(undefined, { tono: 'ok', texto: exito }),
      error: (e: ErrorTraducido) => this.cerrar(e, { tono: 'error', texto: enPalabras(e).mensaje }),
    })
  }

  private cerrar(e: ErrorTraducido | undefined, aviso: { tono: 'ok' | 'error'; texto: string }): void {
    this.clave.cerrar(e)
    this.ocupado.set(false)
    if (e && this.editando()) {
      this.errorDeAcceso.set(enPalabras(e))
      if (e.estado === 409) this.usuarios.reload()
      return
    }
    this.editando.set(false)
    this.revocando.set(false)
    this.aviso.set(aviso)
    if (!e || e.estado === 409) this.usuarios.reload()
  }
}
