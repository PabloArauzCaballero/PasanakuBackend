import { HttpClient } from '@angular/common/http'
import { computed, effect, inject, Injectable, untracked } from '@angular/core'
import { catchError, forkJoin, map, of, tap, type Observable } from 'rxjs'
import type { SimuladorDePagos as SimuladorDePagosDelServidor } from 'clientes/angular/aportes/model/simuladorDePagos'
import type { SimulacionesDisponibles } from 'clientes/angular/nucleo-financiero/model/simulacionesDisponibles'
import { GATEWAY } from '../../../../nucleo/gateway'
import { Sesion } from '../../../../nucleo/sesion'
import { crearSondaDelSimulador } from './pagos-simulados'
import { PERMISO_DE_PARTE, type ParteSimulable } from './partes'

const PARTES = Object.keys(PERMISO_DE_PARTE) as ParteSimulable[]
const NINGUNA: SimulacionesDisponibles = { recargas: false, retiros: false }

/**
 * ¿Qué se puede simular en este ambiente y con esta sesión? Lo contesta el SERVIDOR (R18-01). Las cuotas se sondean con su
 * lista, que fuera de local/test no existe (404); recargas y retiros, con `verSimulaciones`: su lista es de otras personas y
 * cada lectura deja rastro, así que no se abre solo para saber si existe. Sin respuesta es «no». No se pregunta por lo que el
 * permiso no alcanza. El resultado vive en `Sesion.simulables`, que el menú lee y que se vacía al salir.
 */
@Injectable({ providedIn: 'root' })
export class SimuladorDePagos {
  private readonly sesion = inject(Sesion)
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)
  private readonly cuotas = crearSondaDelSimulador()
  /** Cambia con la persona o con lo que puede: ahí se vuelve a preguntar, y no cuando solo se renueva el token. */
  private readonly quienPregunta = computed(() => [this.sesion.sujeto(), this.sesion.puede('RECARGA_VER'), ...this.alcanza()].join('|'))

  /**
   * Lo llama el shell una vez, para el menú. Pregunta solo con operaciones que contestan 200 en todos los ambientes:
   * averiguarlo con un 404 dejaría un error en la consola de quien no fue a simular nada.
   */
  vigilar(): void {
    effect(() => {
      this.quienPregunta()
      untracked(() => {
        if (this.sesion.abierta() && this.alcanza().length) this.preguntar(this.cuotasParaElMenu()).subscribe()
      })
    })
  }

  consultar(grupoId?: string): Observable<boolean> {
    if (!this.alcanza().length) return of(false)
    return this.preguntar(this.abre('cuotas') ? this.cuotas(grupoId) : of(false))
  }

  /** Si mientras tanto salió o entró otra persona, la respuesta ya no es suya. El token no sirve para saberlo: se renueva. */
  private preguntar(cuotas: Observable<boolean>): Observable<boolean> {
    const quien = this.sesion.sujeto()
    const alcanza = this.alcanza()
    return forkJoin({ cuotas, ordenes: this.ordenes() }).pipe(
      map((r) => alcanza.filter((p) => (p === 'cuotas' ? r.cuotas : r.ordenes[p]))),
      tap((simulables) => {
        if (this.sesion.abierta() && this.sesion.sujeto() === quien) this.sesion.simulables.set(simulables)
      }),
      map((simulables) => simulables.length > 0),
    )
  }

  private cuotasParaElMenu(): Observable<boolean> {
    if (!this.abre('cuotas') || !this.sesion.puede('RECARGA_VER')) return of(false)
    return this.http.get<SimuladorDePagosDelServidor>(`${this.gateway}/aportes/simulador-de-pagos`).pipe(
      map((r) => r.disponible),
      catchError(() => of(false)),
    )
  }

  private ordenes(): Observable<SimulacionesDisponibles> {
    if (!this.abre('recargas') && !this.abre('retiros')) return of(NINGUNA)
    return this.http.get<SimulacionesDisponibles>(`${this.gateway}/billetera/simulaciones`).pipe(catchError(() => of(NINGUNA)))
  }

  private abre(parte: ParteSimulable): boolean {
    return this.sesion.puede(PERMISO_DE_PARTE[parte])
  }

  private alcanza(): ParteSimulable[] {
    return PARTES.filter((p) => this.abre(p))
  }
}
