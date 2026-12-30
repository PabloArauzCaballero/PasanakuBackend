import { ChangeDetectionStrategy, Component, OnInit, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { tareasDeReclamo, type TareaDeReclamo } from '../dominio/cu52-tareas'
import { ResolucionDeTarea } from './resolucion-de-tarea'
import { TarjetaDeTarea } from './tarjeta-de-tarea'
import { textosDeTareas } from './textos-de-tareas'

/** CU-52 · R-CON-09 — las devoluciones rechazadas que esperan a alguien, arriba de la bandeja. */
@Component({
  selector: 'ap-tareas-de-reclamo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ResolucionDeTarea, TarjetaDeTarea],
  template: `
    <section class="tareas" aria-labelledby="tareas-de-reclamo-titulo">
      <h2 id="tareas-de-reclamo-titulo">{{ t.titulo }}</h2>
      <p class="suave">{{ t.explica }}</p>
      @if (hecho()) { <ap-alerta tono="ok">{{ hecho() }}</ap-alerta> }
      @if (error()) {
        <ap-alerta tono="error">{{ t.errorTitulo }} {{ error() }}</ap-alerta>
        <div><ap-boton variante="fantasma" (pulsado)="cargar()">{{ t.reintentar }}</ap-boton></div>
      }
      @if (cargando()) {
        <p role="status">{{ t.cargando }}</p>
      } @else if (!error() && !tareas().length) {
        <p><strong>{{ t.vacio }}</strong> {{ t.vacioExplica }}</p>
      }
      @if (tareas().length) {
        <ul>
          @for (x of tareas(); track x.tareaId) {
            <li><ap-tarjeta-de-tarea [tarea]="x" [ocupado]="ocupada() === x.tareaId" [error]="fallo()?.id === x.tareaId ? fallo()!.mensaje : undefined" (tomar)="tomar(x)" (cerrar)="porCerrar.set(x)" /></li>
          }
        </ul>
      }
      @if (hayMas() && !cargando()) { <div><ap-boton variante="fantasma" (pulsado)="cargar(true)">{{ t.mas }}</ap-boton></div> }
    </section>
    @if (porCerrar(); as x) { <ap-resolucion-de-tarea [tarea]="x" (resuelta)="alResolver(x)" (cerrar)="porCerrar.set(null)" /> }
  `,
  styles: `
    .tareas { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    h2 { margin: 0; font: var(--t-titulo-2); color: var(--text); }
    p { margin: 0; }
    .suave { color: var(--text-2); font: var(--t-cuerpo-chico); }
    ul { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 20rem), 1fr)); gap: var(--s4); margin: 0; padding: 0; list-style: none; }
    li { display: grid; min-width: 0; }
  `,
})
export class TareasDeReclamo implements OnInit {
  protected readonly t = textosDeTareas
  private readonly api = tareasDeReclamo()
  protected readonly tareas = signal<readonly TareaDeReclamo[]>([])
  protected readonly hayMas = signal(false)
  protected readonly cargando = signal(true)
  protected readonly error = signal('')
  protected readonly hecho = signal('')
  protected readonly ocupada = signal('')
  protected readonly fallo = signal<{ id: string; mensaje: string } | null>(null)
  protected readonly porCerrar = signal<TareaDeReclamo | null>(null)

  ngOnInit(): void {
    void this.cargar()
  }

  /** `seguir`: la página que continúa después de la última fila; sin eso, desde el principio. */
  protected async cargar(seguir = false): Promise<void> {
    this.cargando.set(true)
    this.error.set('')
    try {
      const p = await this.api.pedir(seguir ? this.tareas().at(-1) : undefined)
      this.tareas.update((antes) => (seguir ? [...antes, ...p.items] : p.items))
      this.hayMas.set(p.hayMas)
    } catch (e) {
      this.error.set((e as ErrorTraducido).mensaje)
    } finally {
      this.cargando.set(false)
    }
  }

  protected async tomar(x: TareaDeReclamo): Promise<void> {
    if (this.ocupada()) return
    this.ocupada.set(x.tareaId)
    this.fallo.set(null)
    this.hecho.set('')
    try {
      const tomada = await this.api.tomar(x.tareaId)
      this.tareas.update((l) => l.map((y) => (y.tareaId === x.tareaId ? tomada : y)))
      this.hecho.set(this.t.tomada(x.codigo))
    } catch (e) {
      this.fallo.set({ id: x.tareaId, mensaje: (e as ErrorTraducido).mensaje })
    } finally {
      this.ocupada.set('')
    }
  }

  protected alResolver(x: TareaDeReclamo): void {
    this.porCerrar.set(null)
    this.tareas.update((l) => l.filter((y) => y.tareaId !== x.tareaId))
    this.hecho.set(this.t.resuelta(x.codigo))
  }
}
