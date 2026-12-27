import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Sesion } from '../../../nucleo/sesion'
import { DecisionDeRecuperacion, type ActoDeDecision } from '../recuperaciones/decision-de-recuperacion'
import { ataduraDeAsistida, crearDecidirAsistida, PERMISO_DE_APROBAR, PERMISO_DE_VERIFICAR, type FirmaAsistida, type RecuperacionAsistida } from '../dominio/recuperacion-asistida'
import { FotosDeAsistida } from './fotos-de-asistida'

const TEXTOS: Record<FirmaAsistida, { titulo: (n: string) => string; confirmar: string; consecuencia: string }> = {
  verificacion: {
    titulo: (n) => `Verificar que es ${n}`,
    confirmar: 'Es la misma persona',
    consecuencia: 'Decís que las fotos son de la dueña de la cuenta. Todavía falta que otra persona apruebe.',
  },
  aprobacion: {
    titulo: (n) => `Aprobar que ${n} recupere su cuenta`,
    confirmar: 'Aprobar',
    consecuencia: 'Empieza la espera y se avisa por todos los canales de la cuenta, para que la dueña pueda frenarlo. Al cumplirse, la persona elige su contraseña con un código en su correo nuevo.',
  },
  reapertura: {
    titulo: (n) => `Volver a aceptar pedidos por la cuenta de ${n}`,
    confirmar: 'Reabrir',
    consecuencia: 'El próximo pedido llega a la bandeja y exige igual que dos personas la vean en vivo.',
  },
  rechazo: {
    titulo: (n) => `Rechazar el pedido por la cuenta de ${n}`,
    confirmar: 'Rechazar pedido',
    consecuencia: 'La cuenta no cambia. La persona puede empezar otro pedido.',
  },
}

/** Un pedido abierto: las fotos, quién firmó qué y lo que puede hacer quien está en la sesión. */
@Component({
  selector: 'ap-revision-de-asistida',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, DecisionDeRecuperacion, Fecha, FotosDeAsistida, RouterLink],
  template: `
    <section class="revision" [attr.aria-label]="'Pedido por la cuenta de ' + nombre()">
      <header>
        <h2>{{ nombre() }}</h2>
        <a class="enlace" [routerLink]="['/cumplimiento/participantes', pedido().usuarioId]">Abrir su ficha para comparar</a>
      </header>
      @if (pedido().correoNuevoDeOtraCuenta) { <ap-alerta tono="error" titulo="El correo nuevo es de otra cuenta">Así no se puede verificar ni aprobar. Rechazalo para que la persona pida con otro correo.</ap-alerta> }
      @if (pedido().viaCerrada) { <ap-alerta tono="aviso" titulo="Esta cuenta no acepta pedidos nuevos">Se rechazó en vivo, así que los pedidos sin sesión por esta cuenta no llegan a la bandeja. Reabrila solo después de ver a la dueña con su carnet.</ap-alerta> }
      @if (pedido().fueraDePlazo && abierto()) { <ap-alerta tono="error" titulo="Pasó el plazo de siete días">Ya se avisó a quien supervisa. No se libera solo: hay que aprobarlo o rechazarlo.</ap-alerta> }
      @if (pedido().enVivoDesde && abierto()) {
        <ap-alerta tono="error" titulo="Se frenó dos veces: hay que verla en vivo">No sabemos si la frena la dueña o quien tiene su teléfono. Citala por videollamada o en una oficina, y firmá recién después de verla con su carnet. La otra persona del equipo hace lo mismo. Cuando la primera firme, la salida de plata de esa cuenta queda en pausa, como mucho siete días.</ap-alerta>
      } @else if (pedido().vecesFrenada && abierto()) {
        <ap-alerta tono="aviso" titulo="Ya se frenó un pedido por esta cuenta">Fue desde una sesión abierta: pudo ser la dueña o quien tenga su teléfono. Lo que decide son las fotos.</ap-alerta>
      }
      @if (pedido().otrosPedidosVivos) { <ap-alerta tono="aviso" titulo="Hay más de un pedido por esta cuenta">{{ pedido().otrosPedidosVivos === 1 ? 'Queda otro' : 'Quedan otros ' + pedido().otrosPedidosVivos }} sin terminar.</ap-alerta> }
      @if (pedido().perdioAutenticador) { <ap-alerta tono="info" titulo="También perdió su aplicación de códigos">Al completarse, la anterior deja de servir.</ap-alerta> }
      <ap-fotos-de-asistida [id]="pedido().id" [persona]="nombre()" />
      <dl>
        @if (pedido().correoDeContacto; as c) { <div><dt>Escribile a</dt><dd>{{ c }}</dd></div> }
        @if (pedido().verificadaEn; as v) { <div><dt>Identidad verificada</dt><dd><ap-fecha [iso]="v" /> · {{ pedido().motivoVerificacion }}</dd></div> }
        @if (pedido().aprobadaEn; as a) { <div><dt>Aprobada</dt><dd><ap-fecha [iso]="a" /> · {{ pedido().motivoAprobacion }}</dd></div> }
        @if (pedido().esperaHasta; as h) { <div><dt>La espera termina</dt><dd><ap-fecha [iso]="h" /></dd></div> }
        @if (pedido().rechazadaEn; as r) { <div><dt>Rechazada</dt><dd><ap-fecha [iso]="r" /> · {{ pedido().motivoRechazo }}</dd></div> }
      </dl>
      @if (loVerifiqueYo()) { <ap-alerta tono="info" titulo="Vos verificaste la identidad">La aprobación la da otra persona.</ap-alerta> }
      <div class="acciones">
        @if (firma(); as f) { <ap-boton variante="primario" (pulsado)="abierta.set(f)">{{ f === 'verificacion' ? 'Verificar identidad' : 'Aprobar' }}</ap-boton> }
        @if (abierto()) { <ap-boton variante="peligro" (pulsado)="abierta.set('rechazo')">Rechazar</ap-boton> }
        @if (puedeReabrir()) { <ap-boton (pulsado)="abierta.set('reapertura')">Volver a aceptar pedidos</ap-boton> }
        <ap-boton variante="fantasma" (pulsado)="cerrar.emit()">Volver a la bandeja</ap-boton>
      </div>
    </section>
    @if (acto(); as a) { <ap-decision-de-recuperacion [solicitud]="pedido()" [acto]="a" (decidida)="alDecidir($event)" (cerrar)="abierta.set(null)" /> }
  `,
  styles: `
    .revision { display: grid; gap: var(--s4); min-width: 0; }
    header { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: var(--s2); }
    h2, dl, dd { margin: 0; }
    .enlace { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); }
    dl { display: grid; gap: var(--s2); }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class RevisionDeAsistida {
  private readonly sesion = inject(Sesion)
  private readonly decidir = crearDecidirAsistida()
  readonly pedido = input.required<RecuperacionAsistida>()
  readonly decidida = output<RecuperacionAsistida>()
  readonly cerrar = output<void>()
  protected readonly abierta = signal<FirmaAsistida | null>(null)
  protected readonly nombre = computed(() => `${this.pedido().nombres} ${this.pedido().apellidos}`)
  protected readonly abierto = computed(() => ['EN_REVISION', 'VERIFICADA', 'APROBADA', 'EMITIDA'].includes(this.pedido().estado))
  protected readonly puedeReabrir = computed(() => !!this.pedido().viaCerrada && this.sesion.puede(PERMISO_DE_APROBAR))
  protected readonly loVerifiqueYo = computed(() => this.pedido().estado === 'VERIFICADA' && this.pedido().verificadaPor === this.sesion.sujeto())
  /** La firma que le toca a esta persona, si alguna. */
  protected readonly firma = computed<FirmaAsistida | null>(() => {
    const p = this.pedido()
    if (p.correoNuevoDeOtraCuenta) return null
    if (p.estado === 'EN_REVISION' && this.sesion.puede(PERMISO_DE_VERIFICAR)) return 'verificacion'
    if (p.estado === 'VERIFICADA' && this.sesion.puede(PERMISO_DE_APROBAR) && !this.loVerifiqueYo()) return 'aprobacion'
    return null
  })
  protected readonly acto = computed<ActoDeDecision<RecuperacionAsistida> | null>(() => {
    const firma = this.abierta()
    if (!firma) return null
    const { id } = this.pedido()
    const t = TEXTOS[firma]
    const enVivo = firma !== 'rechazo' && !!this.pedido().enVivoDesde
    const conVivo = enVivo ? { confirmar: 'La vi en vivo: es ella', consecuencia: `Declarás que la viste en vivo, con su carnet. ${t.consecuencia}` } : {}
    return { ...t, ...conVivo, titulo: t.titulo(this.nombre()), destructivo: firma === 'rechazo', atadura: ataduraDeAsistida(id, firma), enviar: (entrada) => this.decidir(id, firma, enVivo ? { ...entrada, comprobadaEnVivo: true } : entrada) }
  })

  protected alDecidir(p: RecuperacionAsistida): void {
    this.abierta.set(null)
    this.decidida.emit(p)
  }
}
