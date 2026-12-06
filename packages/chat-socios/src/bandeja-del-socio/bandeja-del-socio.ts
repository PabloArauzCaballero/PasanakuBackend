import { NgTemplateOutlet } from '@angular/common'
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, Injector, afterNextRender, computed, effect, inject, signal, untracked, viewChild } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Icono } from '@aportaya/ui/icono/icono'
import { ConversacionAbierta } from '../conversacion/conversacion-abierta'
import { BandejaDatos } from '../dominio/bandeja-datos'
import { ConversacionDatos } from '../dominio/conversacion-datos'
import { ERROR_GENERAL } from '../dominio/errores'
import type { Carpeta, Conversacion, FiltroDeCarpeta } from '../dominio/modelo'
import { SocketDeChat } from '../dominio/socket-de-chat'
import { TiempoRealDeBandeja } from '../dominio/tiempo-real'
import { DialogoDeCarpeta } from './dialogo-de-carpeta'
import { DialogoMover } from './dialogo-mover'
import { disposicionDelAnfitrion } from './disposicion'
import { ListaDeCarpetas } from './lista-de-carpetas'
import { ListaDeConversaciones } from './lista-de-conversaciones'
import { TEXTO_DEL_SOCKET } from './textos'

type Estado = 'cargando' | 'sinPermiso' | 'error' | 'vacio' | 'datos'

/**
 * CONTENEDOR de la bandeja del socio (CU-155): trae los datos (`BandejaDatos`, `ConversacionDatos`),
 * abre el tiempo real y decide qué estado se ve. Todo lo que pinta son componentes presentacionales.
 * El rol NO se decide acá: si el servidor responde 404 (miembro VENTAS o ajeno), se ve «sin permiso».
 * Para montarlo, la app provee `SOCIO_DEL_PORTAL` (y su interceptor agrega el JWT).
 */
@Component({
  selector: 'ap-chat-bandeja-del-socio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [BandejaDatos, ConversacionDatos, SocketDeChat, TiempoRealDeBandeja],
  imports: [NgTemplateOutlet, Alerta, Boton, ConversacionAbierta, DialogoDeCarpeta, DialogoDeConfirmacion, DialogoMover, Esqueleto, EstadoDeError, EstadoVacio, Icono, ListaDeCarpetas, ListaDeConversaciones],
  host: { '[class]': '"d-" + disposicion()' },
  templateUrl: './bandeja-del-socio.html',
  styleUrl: './bandeja-del-socio.css',
})
export class BandejaDelSocioComponent {
  protected readonly datos = inject(BandejaDatos)
  protected readonly conversacion = inject(ConversacionDatos)
  protected readonly tiempoReal = inject(TiempoRealDeBandeja)
  protected readonly disposicion = disposicionDelAnfitrion()
  protected readonly textoDelSocket = TEXTO_DEL_SOCKET

  protected readonly elegida = signal<string | null>(null)
  /**
   * Nombre de la conversación abierta. Sale de la conversación cargada por id (`ConversacionDatos`) y, mientras
   * llega, de la lista; nunca SOLO de la lista filtrada: mover la conversación a otra carpeta, cambiar el filtro o
   * que deje de estar «sin leer» no la cierra ni pierde lo escrito (hallazgo 3 de R0).
   */
  protected readonly nombreDeLaElegida = computed(() => {
    const id = this.elegida()
    const cargada = this.conversacion.conversacion.hasValue() ? this.conversacion.conversacion.value() : undefined
    if (cargada && cargada.conversacionId === id) return cargada.nombreCliente
    return this.datos.conversaciones().find((c) => c.conversacionId === id)?.nombreCliente ?? 'Conversación'
  })
  protected readonly aviso = signal<{ tono: 'ok' | 'error'; texto: string } | null>(null)

  protected readonly estado = computed<Estado>(() => {
    if (this.datos.sinPermiso()) return 'sinPermiso'
    // Error a pantalla completa solo si nunca hubo datos; si ya los había, se conservan y se avisa arriba.
    if (!this.datos.hayDatos()) return this.datos.bandeja.error() ? 'error' : 'cargando'
    return this.datos.conversaciones().length === 0 ? 'vacio' : 'datos'
  })
  protected readonly hayFiltro = computed(() => this.datos.filtro().tipo !== 'TODAS' || this.datos.soloNoLeidas())
  protected readonly nombreDelFiltro = computed(() => {
    const f = this.datos.filtro()
    if (f.tipo === 'TODAS') return 'Todas'
    if (f.tipo === 'SIN_CARPETA') return 'Sin carpeta'
    return this.datos.carpetasOrdenadas().find((c) => c.carpetaId === f.carpetaId)?.nombre ?? 'Carpeta'
  })

  // Diálogos: qué carpeta se edita o borra y qué conversación se mueve. Cada uno con su error y su «en curso».
  protected readonly editando = signal<{ carpeta?: Carpeta } | null>(null)
  protected readonly borrando = signal<Carpeta | null>(null)
  protected readonly moviendo = signal<Conversacion | null>(null)
  protected readonly enCurso = signal(false)
  protected readonly errorDelDialogo = signal<string | undefined>(undefined)

  private readonly injector = inject(Injector)
  private readonly tituloDeLista = viewChild<ElementRef<HTMLElement>>('tituloDeLista')
  /** Se movió una conversación: cuando la lista se relea, si la fila que tenía el foco ya no está, se rescata. */
  private focoTrasMover = false

  constructor() {
    this.tiempoReal.iniciar()
    inject(DestroyRef).onDestroy(() => this.tiempoReal.detener())
    effect(() => this.tiempoReal.conocer(this.datos.conversaciones()))
    // Regla 95.4.2 / WCAG 2.4.3 (hallazgo 5 de R0): si la fila movida salió de la vista, el foco no cae en <body>.
    effect(() => {
      this.datos.conversaciones()
      if (this.datos.bandeja.isLoading() || !this.focoTrasMover) return
      this.focoTrasMover = false
      untracked(() => afterNextRender(() => this.rescatarFoco(), { injector: this.injector }))
    })
  }

  private rescatarFoco(): void {
    const activo = document.activeElement
    if (!activo || activo === document.body || !activo.isConnected) this.tituloDeLista()?.nativeElement.focus()
  }

  protected elegirFiltro(f: FiltroDeCarpeta): void {
    this.datos.filtro.set(f)
  }

  protected quitarFiltros(): void {
    this.datos.filtro.set({ tipo: 'TODAS' })
    this.datos.soloNoLeidas.set(false)
  }

  /** Página siguiente de la lista: un botón (no scroll infinito); si falla, se dice y lo cargado queda. */
  protected async cargarMas(): Promise<void> {
    const r = await this.datos.cargarMas()
    if (!r.ok) this.aviso.set({ tono: 'error', texto: `No se pudieron traer más conversaciones. ${r.mensaje}` })
  }

  protected abrir(conversacionId: string | null): void {
    this.elegida.set(conversacionId)
    this.conversacion.abrir(conversacionId)
  }

  protected abrirDialogoDeCarpeta(carpeta?: Carpeta): void {
    this.errorDelDialogo.set(undefined)
    this.editando.set(carpeta ? { carpeta } : {})
  }

  protected async guardarCarpeta(nombre: string): Promise<void> {
    const carpeta = this.editando()?.carpeta
    const r = await this.enDialogo(() => (carpeta ? this.datos.renombrarCarpeta(carpeta.carpetaId, nombre) : this.datos.crearCarpeta(nombre)))
    if (r) this.cerrarCon(() => this.editando.set(null), carpeta ? `La carpeta ahora se llama «${nombre}».` : `Carpeta «${nombre}» creada.`)
  }

  protected async borrarCarpeta(): Promise<void> {
    const carpeta = this.borrando()
    if (!carpeta) return
    const r = await this.enDialogo(() => this.datos.borrarCarpeta(carpeta.carpetaId))
    if (r) this.cerrarCon(() => this.borrando.set(null), `Carpeta «${carpeta.nombre}» borrada. Sus conversaciones quedaron sin carpeta.`)
    else {
      // La confirmación no tiene campo donde mostrar el error: se cierra y el error queda a la vista, fuera del modal.
      this.borrando.set(null)
      this.aviso.set({ tono: 'error', texto: this.errorDelDialogo() ?? ERROR_GENERAL })
    }
  }

  protected async mover(destino: string | null): Promise<void> {
    const c = this.moviendo()
    if (!c) return
    const r = await this.enDialogo(() => this.datos.mover(c.conversacionId, destino))
    const nombre = destino ? (this.datos.carpetasOrdenadas().find((x) => x.carpetaId === destino)?.nombre ?? 'la carpeta') : null
    if (r) this.focoTrasMover = true
    if (r) this.cerrarCon(() => this.moviendo.set(null), nombre ? `Conversación con ${c.nombreCliente} movida a «${nombre}».` : `Conversación con ${c.nombreCliente} sin carpeta.`)
  }

  /** Corre la mutación con el botón bloqueado (sin doble envío); el error queda en el diálogo y nada se cierra. */
  private async enDialogo(accion: () => Promise<{ ok: boolean; mensaje?: string }>): Promise<boolean> {
    if (this.enCurso()) return false
    this.enCurso.set(true)
    this.errorDelDialogo.set(undefined)
    try {
      const r = await accion()
      if (!r.ok) this.errorDelDialogo.set(r.mensaje)
      return r.ok
    } finally {
      this.enCurso.set(false)
    }
  }

  private cerrarCon(cerrar: () => void, texto: string): void {
    cerrar()
    this.aviso.set({ tono: 'ok', texto })
  }
}
