import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import type { ListaDeUsuariosDelSocio } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import type { Plano } from '../../nucleo/plano'
import { NOMBRE_DE_ROL, type Rol } from '../../nucleo/roles'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { esUltimoAdmin, OPCIONES_DE_ROL, type Usuario } from './dominio/usuarios'
import { InvitacionDeUsuario } from './invitacion-de-usuario'

/**
 * CU-145 · las personas que usan el portal del negocio (solo ADMIN: guarda, menú y servidor). Invitar, cambiar el rol
 * y revocar el acceso, cada uno con su `Idempotency-Key` y bloqueado mientras viaja. La única persona con rol
 * Administración no puede quedar sin él (AP-CU145-04): se avisa en su fila antes de intentarlo.
 */
@Component({
  selector: 'ap-vista-de-usuarios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, Dialogo, DialogoDeConfirmacion, EstadoDePantalla, Fecha, GrupoRadio, InvitacionDeUsuario, TablaDeDatos, ErrorDeLectura],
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
            @case ('nombre') { <span class="pila"><span class="nombre">{{ u.nombre }}</span> @if (u.correoEnmascarado) { <span class="sub">{{ u.correoEnmascarado }}</span> }</span> }
            @case ('rol') { <span class="pila">{{ nombreDeRol(u.rol) }} @if (ultimo(u)) { <span class="sub">Única persona con Administración</span> }</span> }
            @case ('estado') {
              @if (u.estado === 'ACTIVO') { <ap-chip-estado tono="ok" icono="verificado">Con acceso</ap-chip-estado> }
              @else { <ap-chip-estado tono="apagado" icono="candado">Sin acceso</ap-chip-estado> }
            }
            @case ('creadoEn') { <ap-fecha [iso]="u.creadoEn" /> }
            @case ('representanteId') {
              @if (u.estado === 'ACTIVO') {
                <span class="acciones">
                  <ap-boton tamano="sm" variante="secundario" icono="editar" [deshabilitado]="!!ocupado() || ultimo(u)" (pulsado)="abrirRol(u)">Cambiar rol<span class="oculto"> de {{ u.nombre }}</span></ap-boton>
                  <ap-boton tamano="sm" variante="fantasma" icono="prohibido" [deshabilitado]="!!ocupado() || ultimo(u)" (pulsado)="elegido.set(u); revocando.set(true)">Revocar<span class="oculto"> a {{ u.nombre }}</span></ap-boton>
                </span>
                @if (ultimo(u)) { <span class="sub">Para cambiarlo, primero dale Administración a otra persona.</span> }
              }
            }
          }
        </ng-template>
      </ap-tabla-de-datos>
    </ap-estado-de-pantalla>

    <ap-invitacion-de-usuario [(abierto)]="invitando" (invitado)="alInvitar($event)" />
    <ap-dialogo [titulo]="'Rol de ' + (elegido()?.nombre ?? '')" textoDeConfirmar="Guardar rol" [cargando]="ocupado() === 'rol'" [confirmarDeshabilitado]="rolNuevo() === elegido()?.rol" [(abierto)]="cambiandoRol" (confirmar)="guardarRol()">
      <ap-grupo-radio etiqueta="Rol" variante="tarjetas" [opciones]="opciones" [(elegido)]="rolNuevo" />
    </ap-dialogo>
    <ap-dialogo-de-confirmacion [titulo]="'¿Revocar el acceso de ' + (elegido()?.nombre ?? '') + '?'" descripcion="Deja de poder entrar al portal de tu negocio en este momento. Para volver a darle acceso, lo invitás de nuevo." textoDeConfirmar="Revocar acceso" [destructivo]="true" [cargando]="ocupado() === 'revocacion'" [(abierto)]="revocando" (confirmar)="revocar()" />
  `,
  styles: `
    :host { display: grid; gap: var(--s4); }
    .encabezado { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: var(--s3); }
    .nombre { display: block; font: var(--t-cuerpo-fuerte); color: var(--text); }
    .sub { display: block; font: var(--t-ayuda); color: var(--text-3); }
    .pila { display: grid; gap: var(--s1); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  `,
})
export class VistaDeUsuarios {
  private readonly url = crearUrlDelSocio()
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  readonly usuarios = httpResource<Plano<ListaDeUsuariosDelSocio>>(() => this.url('/usuarios'))
  protected readonly opciones = OPCIONES_DE_ROL
  protected readonly filas = computed<Usuario[]>(() => (this.usuarios.hasValue() ? this.usuarios.value().items : []))
  protected readonly invitando = signal(false)
  protected readonly cambiandoRol = signal(false)
  protected readonly revocando = signal(false)
  protected readonly elegido = signal<Usuario | null>(null)
  protected readonly rolNuevo = signal<string | null>(null)
  protected readonly ocupado = signal<false | 'rol' | 'revocacion'>(false)
  protected readonly aviso = signal<{ tono: 'ok' | 'error'; texto: string } | null>(null)
  protected readonly sinItems = (l: Plano<ListaDeUsuariosDelSocio>): boolean => l.items.length === 0
  protected readonly porId = (u: Usuario): string => u.representanteId
  protected readonly nombreDeRol = (r: Rol): string => NOMBRE_DE_ROL[r] ?? r
  protected readonly ultimo = (u: Usuario): boolean => esUltimoAdmin(u, this.filas())
  protected readonly columnas: Columna<Usuario>[] = [
    { clave: 'nombre', titulo: 'Persona' }, { clave: 'rol', titulo: 'Rol' }, { clave: 'estado', titulo: 'Acceso' },
    { clave: 'creadoEn', titulo: 'Desde' }, { clave: 'representanteId', titulo: 'Acciones' },
  ]

  protected alInvitar(u: Plano<{ nombre: string }>): void {
    this.aviso.set({ tono: 'ok', texto: `Invitamos a ${u.nombre}. Le llega un correo para crear su clave.` })
    this.usuarios.reload()
  }

  protected abrirRol(u: Usuario): void {
    this.elegido.set(u)
    this.rolNuevo.set(u.rol)
    this.aviso.set(null)
    this.cambiandoRol.set(true)
  }

  protected guardarRol(): void {
    const u = this.elegido()
    const rol = this.rolNuevo() as Rol | null
    if (!u || !rol || this.ocupado() || rol === u.rol) return
    this.ocupar('rol', this.api.cambiarRol(u.representanteId, rol, this.clave.valor()), `${u.nombre} ahora tiene el rol ${NOMBRE_DE_ROL[rol]}.`)
  }

  protected revocar(): void {
    const u = this.elegido()
    if (!u || this.ocupado()) return
    this.ocupar('revocacion', this.api.revocarUsuario(u.representanteId, this.clave.valor()), `${u.nombre} ya no tiene acceso al portal.`)
  }

  private ocupar(que: 'rol' | 'revocacion', op: ReturnType<ReturnType<typeof crearApiDelSocio>['revocarUsuario']>, exito: string): void {
    this.ocupado.set(que)
    op.subscribe({
      next: () => this.cerrar(undefined, { tono: 'ok', texto: exito }),
      error: (e: ErrorTraducido) => this.cerrar(e, { tono: 'error', texto: e.mensaje }),
    })
  }

  private cerrar(e: ErrorTraducido | undefined, aviso: { tono: 'ok' | 'error'; texto: string }): void {
    this.clave.cerrar(e)
    this.ocupado.set(false)
    this.cambiandoRol.set(false)
    this.revocando.set(false)
    this.aviso.set(aviso)
    if (!e || e.estado === 409) this.usuarios.reload()
  }
}
