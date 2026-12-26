import { DatePipe } from '@angular/common'
import { ChangeDetectionStrategy, Component, computed, output, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { DialogoDeActo } from '../compartido/dialogo-de-acto'
import { accionesDeRoles, solicitudesDeRol, type SalidaDeRol, type SolicitudDeRol } from '../dominio/gobierno-de-roles'

const TIPO: Readonly<Record<SolicitudDeRol['tipo'], string>> = { CREAR: 'Crear rol', EDITAR: 'Editar rol', RETIRAR: 'Retirar rol', ASIGNAR: 'Dar el rol', REVOCAR: 'Quitar el rol', REVISAR: 'Revisar una suspensión' }

type Resolucion = { s: SolicitudDeRol; modo: 'aprobar' | 'rechazar' }

/** Lo que provoca cada decisión cuando no es un cambio de rol común. */
const EFECTO: Readonly<Record<Resolucion['modo'], Partial<Record<SolicitudDeRol['tipo'], string>>>> = {
  aprobar: {
    ASIGNAR: 'La persona recibe el rol ahora, con tu nombre como quien lo otorgó.',
    REVOCAR: 'La persona deja de ser superusuario ahora y se cierran sus sesiones.',
    REVISAR: 'La cuenta sigue suspendida y sin roles. Después se la puede reactivar o dar de baja.',
  },
  rechazar: {
    REVOCAR: 'El pedido se descarta: la persona sigue siendo superusuario.',
    REVISAR: 'La cuenta vuelve a estar activa, pero sin roles: hay que dárselos de nuevo, uno por uno.',
  },
}

/** Un plazo vence a la medianoche de Bolivia, esté donde esté el navegador. */
const LA_PAZ = '-0400'

/**
 * Las solicitudes a cuatro ojos pendientes (GU-16): lo que una persona propuso y otra tiene que aprobar o rechazar. Quien
 * propuso no puede resolver la suya: el servidor lo rechaza y lo dice (AP-CU135-12). Resuelve sus cuatro estados.
 */
@Component({
  selector: 'ap-panel-de-solicitudes-de-rol',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDeSeccion, DatePipe, DialogoDeActo, EstadoDePantalla, RouterLink],
  template: `
    <section aria-labelledby="titulo-solicitudes" class="panel">
      <ap-cabecera-de-seccion idTitulo="titulo-solicitudes" icono="aprobar" titulo="Pendientes de una segunda persona" />
      <ap-estado-de-pantalla [recurso]="recurso" [vacio]="estaVacio" mensajeVacio="No hay nada esperando aprobación. Cuando alguien proponga o asigne un rol con permisos de riesgo alto o crítico, aparece acá para que otra persona lo resuelva." explicacionVacio="Nadie tiene que aprobar nada ahora. Si esperabas una solicitud, revisá que la persona haya enviado el cambio de rol." etiquetaDeCarga="Cargando solicitudes" (reintentar)="recurso.reload()">
        <ul class="lista">
          @for (s of solicitudes(); track s.id) {
            <li>
              <div class="que">
                <strong>{{ tipo(s) }} · {{ s.nombre }}</strong> <code>{{ s.codigo }}</code>
                <span class="sub">{{ s.tipo === 'REVISAR' ? 'La hizo' : 'Lo pide' }} {{ s.propuestaPorNombre ?? 'alguien que ya no es personal activo' }} · motivo: {{ s.motivo }}</span>
                @if (s.permisosDeRiesgo.length) {
                  <span class="sub">Permisos de riesgo alto: <strong>{{ s.permisosDeRiesgo.join(', ') }}</strong></span>
                }
                @if (s.afectado; as a) {
                  <span class="sub">{{ s.tipo === 'REVISAR' ? 'Se suspendió a' : 'Lo pierde' }}: <a [routerLink]="['/sistemas/usuarios-internos', a.usuarioId]">{{ a.nombre ?? 'Ver la ficha' }}</a></span>
                }
                @if (s.sinOtroSuperusuario) {
                  <span class="sub vencida">{{ s.tipo === 'REVISAR' ? 'No queda ningún superusuario que pueda entrar: designá a otra persona ahora.' : 'Hoy no hay otro superusuario que pueda entrar: no se puede aprobar hasta designar a uno.' }}</span>
                }
                @if (s.tipo === 'ASIGNAR' || s.tipo === 'EDITAR') {
                  <span class="sub">
                    @if (s.recibirian.length) {
                      Lo recibe{{ s.recibirian.length === 1 ? '' : 'n' }}:
                      @for (p of s.recibirian; track p.usuarioId) {
                        <a [routerLink]="['/sistemas/usuarios-internos', p.usuarioId]">{{ p.nombre ?? 'Ver la ficha' }}</a>{{ $last ? '' : ', ' }}
                      }
                    } @else {
                      Hoy nadie tiene este rol.
                    }
                  </span>
                }
                @if (s.tipo === 'ASIGNAR') {
                  <span class="sub">{{ s.vigenteHasta ? 'Hasta el ' + (s.vigenteHasta | date: 'dd/MM/yyyy' : LA_PAZ) : 'Sin fecha de fin' }}</span>
                }
                @if (vencida(s)) {
                  <span class="sub vencida">Venció el {{ s.venceEn | date: 'dd/MM/yyyy' : LA_PAZ }} y ya no se puede aprobar. Hay que pedirlo de nuevo.</span>
                }
              </div>
              <div class="acciones">
                @if (!vencida(s)) {
                  <ap-boton variante="primario" tamano="sm" (pulsado)="resolver.set({ s, modo: 'aprobar' })">{{ s.tipo === 'REVISAR' ? 'Confirmar suspensión' : 'Aprobar' }}</ap-boton>
                }
                <ap-boton variante="fantasma" tamano="sm" (pulsado)="resolver.set({ s, modo: 'rechazar' })">{{ s.tipo === 'REVISAR' ? 'No correspondía' : 'Rechazar' }}</ap-boton>
              </div>
            </li>
          }
        </ul>
      </ap-estado-de-pantalla>

      @if (resolver(); as r) {
        <ap-dialogo-de-acto [atadura]="{ acto: r.modo === 'aprobar' ? 'APROBAR_SOLICITUD_DE_ROL' : 'RECHAZAR_SOLICITUD_DE_ROL', recurso: r.s.id }" [titulo]="titulo(r)" [textoDeConfirmar]="confirmar(r)" [destructivo]="r.modo === 'rechazar'" [maximoDeMotivo]="160" [efecto]="efecto(r)" [accion]="accion(r)" [abierto]="true" (abiertoChange)="!$event && resolver.set(null)" (completado)="alResolver($event)">
          @if (r.s.afectado; as a) {
            <p>{{ r.s.tipo === 'REVISAR' ? 'Se suspendió a' : 'Lo pierde' }}: {{ a.nombre ?? 'una persona sin nombre a la vista' }}</p>
          } @else {
            <p>Permisos: {{ r.s.permisos.join(', ') }}</p>
          }
          @if (r.s.recibirian.length) {
            <p>Lo recibe{{ r.s.recibirian.length === 1 ? '' : 'n' }}: {{ nombres(r.s) }}</p>
          }
        </ap-dialogo-de-acto>
      }
    </section>
  `,
  styles: `
    .panel { display: grid; gap: var(--s3); }
    .lista { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; gap: var(--s3); align-items: center; justify-content: space-between; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); box-shadow: var(--sombra-1); }
    .que { display: grid; gap: var(--s1); min-width: 0; }
    .sub { font: var(--t-ayuda); color: var(--text-2); overflow-wrap: anywhere; }
    code { font: var(--t-ayuda); font-family: var(--mono); }
    .vencida { font-weight: 600; color: var(--text); }
    .acciones { display: flex; gap: var(--s2); }
  `,
})
export class PanelDeSolicitudesDeRol {
  private readonly acciones = accionesDeRoles()
  protected readonly recurso = solicitudesDeRol()
  protected readonly solicitudes = computed(() => (this.recurso.hasValue() ? this.recurso.value() : []))
  protected readonly resolver = signal<Resolucion | null>(null)
  readonly resuelta = output<SalidaDeRol>()

  protected readonly estaVacio = (l: SolicitudDeRol[]) => l.length === 0
  protected readonly tipo = (s: SolicitudDeRol) => TIPO[s.tipo]
  protected readonly LA_PAZ = LA_PAZ
  /** Una suspensión ya hecha no vence: siempre hay que poder revisarla. */
  protected readonly vencida = (s: SolicitudDeRol) => s.tipo !== 'REVISAR' && Date.parse(s.venceEn) < Date.now()
  protected readonly nombres = (s: SolicitudDeRol) => s.recibirian.map((p) => p.nombre ?? 'una persona que ya no es personal activo').join(', ')
  protected titulo(r: Resolucion): string {
    if (r.s.tipo === 'REVISAR') return r.modo === 'aprobar' ? 'Confirmar la suspensión' : 'La suspensión no correspondía'
    return `${r.modo === 'aprobar' ? 'Aprobar' : 'Rechazar'}: ${this.tipo(r.s)} ${r.s.codigo}`
  }
  protected confirmar(r: Resolucion): string {
    if (r.s.tipo === 'REVISAR') return r.modo === 'aprobar' ? 'Confirmar suspensión' : 'Devolver la cuenta'
    return r.modo === 'aprobar' ? 'Aprobar cambio' : 'Rechazar cambio'
  }
  protected efecto(r: Resolucion): string {
    return EFECTO[r.modo][r.s.tipo] ?? (r.modo === 'aprobar' ? 'El cambio se aplica ahora, con tu nombre como segunda persona.' : 'La propuesta se descarta y no cambia ningún rol.')
  }
  protected accion(r: Resolucion) {
    return (evidenciaMfa: string, motivo: string) =>
      r.modo === 'aprobar' ? this.acciones.aprobar(r.s.id, { motivo, evidenciaMfa }) : this.acciones.rechazar(r.s.id, { motivo, evidenciaMfa })
  }
  protected alResolver(salida: unknown): void {
    this.recurso.reload()
    this.resuelta.emit(salida as SalidaDeRol)
  }
  /** Para que la pantalla refresque la lista tras proponer algo nuevo. */
  recargar(): void {
    this.recurso.reload()
  }
}
