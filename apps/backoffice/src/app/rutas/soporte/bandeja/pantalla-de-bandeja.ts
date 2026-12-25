import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, signal, untracked, viewChild } from '@angular/core'
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop'
import { ActivatedRoute, Router, RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Pestanas } from '@aportaya/ui/pestanas/pestanas'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { AvisosDeSoporte } from '../dominio/avisos-de-soporte'
import { bandejaDeSoporte } from '../dominio/bandeja'
import { equipoDeSoporte } from '../dominio/equipo'
import { traducir, type Ticket } from '../dominio/cu161-tickets'
import { CATEGORIAS, ESTADOS, PRIORIDADES, textosDeSoporte } from '../textos'
import { consultaDe, hayFiltros, selectoresDe } from './filtros-en-url'
import { MiAlias } from './mi-alias'
import { Vencimiento } from './vencimiento'

const MINUTO = 60_000

/**
 * CU-161 — **La bandeja de soporte.** Una lista y no una tabla: cada ticket es un renglón que se lee entero también en el
 * teléfono. El orden (lo que vence antes) y los filtros son del servidor. Cuando algo cambia, avisa y deja que el operador
 * actualice: mover la lista sola mientras elige haría que toque el ticket equivocado.
 */
@Component({
  selector: 'ap-pantalla-de-bandeja-de-soporte',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, ChipEstado, Esqueleto, EstadoDeError, EstadoVacio, ListaDeOpciones, MiAlias, Pestanas, RouterLink, Vencimiento],
  providers: [AvisosDeSoporte],
  templateUrl: './pantalla-de-bandeja.html',
  styleUrl: './pantalla-de-bandeja.css',
})
export class PantallaDeBandejaDeSoporte {
  protected readonly t = textosDeSoporte.bandeja
  protected readonly eyebrow = textosDeSoporte.eyebrow
  protected readonly bandeja = bandejaDeSoporte()
  private readonly equipo = equipoDeSoporte()
  private readonly avisos = inject(AvisosDeSoporte)
  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)
  private readonly parametros = toSignal(this.ruta.queryParamMap, { requireSync: true })
  protected readonly consulta = computed(() => consultaDe(this.parametros()))
  protected readonly selectores = computed(() => selectoresDe(this.consulta()))
  protected readonly conFiltros = computed(() => hayFiltros(this.consulta()))
  protected readonly vistas = (['SIN_ASIGNAR', 'MIOS', 'TODOS'] as const).map((valor) => ({ valor, texto: this.t.vistas[valor] }))
  protected readonly vacio = computed(() => this.t.vacio[this.consulta().asignacion])
  protected readonly hayNovedades = signal(false)
  protected readonly ahora = signal(Date.now())
  protected readonly yo = computed(() => this.equipo.operadores().find((o) => o.soyYo))
  protected readonly guardandoAlias = signal(false)
  protected readonly falloDeAlias = signal<string | undefined>(undefined)
  private readonly miAlias = viewChild(MiAlias)

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    effect(() => {
      const c = this.consulta()
      untracked(() => {
        this.hayNovedades.set(false)
        this.bandeja.consultar(c)
      })
    })
    this.avisos.novedades.pipe(takeUntilDestroyed()).subscribe((n) => {
      const visto = this.bandeja.filas().find((f) => f.ticketId === n.ticketId)
      if (!visto || visto.version < n.version) this.hayNovedades.set(true)
    })
    this.avisos.conectado.pipe(takeUntilDestroyed()).subscribe(({ primera }) => {
      if (!primera) return this.hayNovedades.set(true)
      // Entre la primera lectura y la conexión pudo entrar un ticket que nadie va a avisar.
      void this.bandeja.hayCambios().then((si) => si && this.hayNovedades.set(true))
    })
    this.avisos.iniciar()
    // El alias es accesorio: si no se puede leer, la bandeja sirve igual y no se ofrece cambiarlo.
    void this.equipo.cargar().catch(() => undefined)
    const reloj = setInterval(() => this.ahora.set(Date.now()), MINUTO)
    inject(DestroyRef).onDestroy(() => clearInterval(reloj))
  }

  protected estado = (t: Ticket) => ESTADOS[t.estado]
  protected prioridad = (t: Ticket) => PRIORIDADES[t.prioridad]
  protected categoria = (t: Ticket) => CATEGORIAS[t.categoria]

  protected cambiar(nombre: string, valor: string): void {
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { [nombre]: valor || null }, queryParamsHandling: 'merge' })
  }

  protected limpiar(): void {
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { vista: this.consulta().asignacion } })
  }

  protected actualizar(): void {
    this.hayNovedades.set(false)
    this.ahora.set(Date.now())
    this.bandeja.refrescar()
  }

  protected async guardarAlias(alias: string): Promise<void> {
    if (this.guardandoAlias()) return
    this.guardandoAlias.set(true)
    this.falloDeAlias.set(undefined)
    try {
      await this.equipo.nombrarme(alias)
      this.miAlias()?.editando.set(false)
    } catch (e) {
      this.falloDeAlias.set(traducir(e).mensaje)
    } finally {
      this.guardandoAlias.set(false)
    }
  }
}
