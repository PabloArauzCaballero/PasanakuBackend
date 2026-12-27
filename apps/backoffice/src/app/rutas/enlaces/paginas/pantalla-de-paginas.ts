import { ChangeDetectionStrategy, Component, computed, effect, inject, signal, untracked } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { BarraDeLotes } from '../../publicidad/barra-de-lotes'
import { traducirError } from '../../publicidad/dominio/lotes-por-cursor'
import { accionesDePagina, lotesDePaginas, type ResumenDePagina } from '../dominio/cu186-paginas'
import { textosPaginas } from './textos-de-paginas'

const t = textosPaginas

/** CU-186 · La lista de páginas de enlaces, con el alta (solo el nombre: el contenido se arma en la ficha). */
@Component({
  selector: 'ap-pantalla-de-paginas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, BarraDeLotes, Boton, CabeceraDePagina, Campo, ChipEstado, Dialogo, ErrorDeEnvio, Fecha, ListadoDeDatos, RouterLink],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/enlaces">← Enlaces cortos</a>
      <ap-cabecera-de-pagina eyebrow="Enlaces y QR" [titulo]="t.titulo" [descripcion]="t.proposito">
        @if (puedeGestionar) { <ap-boton acciones icono="mas" variante="primario" (pulsado)="abrirAlta()">{{ t.nueva }}</ap-boton> }
      </ap-cabecera-de-pagina>
      <ap-listado [titulo]="t.lista" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" nombreDeRegistros="páginas" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" (reintentar)="lotes.recargar()">
        <ap-barra-de-lotes accionesDeListado [hayMas]="lotes.hayMas()" [cargando]="lotes.cargandoMas()" [error]="lotes.errorDeMas()" (cargarMas)="lotes.cargarMas()" />
        <ng-template #celda let-p let-columna="columna">
          @switch (columna.clave) {
            @case ('publicada') {
              <ap-chip-estado [tono]="p.publicada ? 'ok' : 'apagado'">{{ p.publicada ? t.publicada : t.sinPublicar }}</ap-chip-estado>
              @if (p.porAprobar) { <ap-chip-estado tono="aviso">{{ t.porAprobar }}</ap-chip-estado> }
            }
            @case ('actualizadoEn') { <ap-fecha [iso]="p.actualizadoEn" /> }
            @default { {{ p[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-p><ap-acciones-de-fila [fila]="p.nombre" [ver]="true" textoVer="Abrir" (verPulsado)="abrir(p.paginaId)" /></ng-template>
      </ap-listado>
    </section>
    <ap-dialogo [titulo]="t.nueva" [textoDeConfirmar]="t.crear" [(abierto)]="alta" [cargando]="guardando()" [hayCambiosSinGuardar]="!!nombre()" (confirmar)="crear()" (cancelar)="alta.set(false)">
      <ap-campo [etiqueta]="t.nombre" [ayuda]="t.ayudaNombre" [(valor)]="nombre" [error]="errorDeNombre()" />
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class PantallaDePaginas {
  private readonly router = inject(Router)
  private readonly acciones = accionesDePagina()
  protected readonly t = t
  protected readonly lotes = lotesDePaginas()
  protected readonly puedeGestionar = inject(Sesion).puede('ENLACES_GESTIONAR')
  protected readonly porId = (p: ResumenDePagina) => p.paginaId
  protected readonly alta = signal(false)
  protected readonly nombre = signal('')
  protected readonly intentado = signal(false)
  protected readonly guardando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly errorDeNombre = computed(() => (this.intentado() && this.nombre().trim().length < 3 ? t.nombreCorto : undefined))

  protected readonly listado = crearListado<ResumenDePagina>({
    filas: this.lotes.filas,
    camposDeBusqueda: ['nombre', 'codigo'],
    filtros: [{ nombre: 'pendiente', etiqueta: 'Aprobación', valor: (p) => (p.porAprobar ? 'si' : 'no'), opciones: [{ valor: 'si', texto: t.porAprobar }] }],
    valorParaOrden: (p, clave) => (p as unknown as Record<string, unknown>)[clave],
  })
  protected readonly columnas: Columna<ResumenDePagina>[] = [
    { clave: 'nombre', titulo: 'Nombre', ordenable: true },
    { clave: 'publicada', titulo: 'Situación' },
    { clave: 'codigo', titulo: 'Código' },
    { clave: 'actualizadoEn', titulo: 'Último cambio', ordenable: true },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
    const pendiente = computed(() => this.listado.selectores()[0]?.valor ?? '')
    effect(() => {
      const valor = pendiente()
      untracked(() => this.lotes.recargar({ pendiente: valor }))
    })
  }

  protected abrirAlta(): void {
    this.nombre.set('')
    this.intentado.set(false)
    this.error.set(null)
    this.alta.set(true)
  }

  protected async crear(): Promise<void> {
    this.intentado.set(true)
    if (this.guardando() || this.errorDeNombre()) return
    this.guardando.set(true)
    try {
      const pagina = await this.acciones.crear(this.nombre().trim())
      this.alta.set(false)
      this.abrir(pagina.paginaId)
    } catch (e) {
      this.error.set(traducirError(e))
    } finally {
      this.guardando.set(false)
    }
  }

  protected abrir(id: string): void {
    void this.router.navigate(['/enlaces/paginas', id])
  }
}
