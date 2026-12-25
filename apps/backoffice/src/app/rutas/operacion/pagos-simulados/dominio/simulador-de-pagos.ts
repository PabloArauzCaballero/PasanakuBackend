import { HttpClient } from '@angular/common/http'
import { computed, effect, inject, Injectable, untracked } from '@angular/core'
import { catchError, forkJoin, map, of, tap, type Observable } from 'rxjs'
import type { SimuladorDePagos as SimuladorDePagosDelServidor } from 'clientes/angular/aportes/model/simuladorDePagos'
import { GATEWAY } from '../../../../nucleo/gateway'
import { Sesion } from '../../../../nucleo/sesion'
import { urlDeOrdenes } from './ordenes-simuladas'
import { crearSondaDelSimulador } from './pagos-simulados'
import { PERMISO_DE_PARTE, type ParteSimulable } from './partes'

const PARTES = Object.keys(PERMISO_DE_PARTE) as ParteSimulable[]

/**
 * ¿Qué se puede simular en este ambiente y con esta sesión? Lo contesta el SERVIDOR (R18-01): cada parte se sondea con
 * su propia lista, que fuera de local/test no existe (404). Solo un 200 dice «sí»; 404, 403, 5xx o sin red dicen «no».
 * No se pregunta por lo que el permiso no alcanza. El resultado vive en `Sesion.simulables`, que el menú lee y que se
 * vacía al salir.
 */
@Injectable({ providedIn: 'root' })
export class SimuladorDePagos {
  private readonly sesion = inject(Sesion)
  private readonly http = inject(HttpClient)
  private readonly gateway = inject(GATEWAY)
  private readonly cuotas = crearSondaDelSimulador()
  private readonly preguntaAlAbrir = computed(() => this.sesion.puede(PERMISO_DE_PARTE.cuotas) && this.sesion.puede('RECARGA_VER'))

  /**
   * Lo llama el shell una vez, para el menú. Pregunta con `verSimuladorDePagos`, que contesta 200 en todos los ambientes:
   * averiguarlo con un 404 dejaría un error en la consola de quien no fue a simular nada. Hoy informa solo las cuotas;
   * recargas y retiros se suman cuando `nucleo-financiero` los publique. La ruta sí sondea cada lista.
   */
  vigilar(): void {
    effect(() => {
      if (this.preguntaAlAbrir()) untracked(() => this.preguntarParaElMenu())
    })
  }

  private preguntarParaElMenu(): void {
    const quien = this.sesion.sujeto()
    this.http.get<SimuladorDePagosDelServidor>(`${this.gateway}/aportes/simulador-de-pagos`).subscribe({
      next: ({ disponible }) => this.anotar(quien, disponible ? ['cuotas'] : []),
      error: () => undefined, // sin respuesta no hay entrada en el menú (fail-closed)
    })
  }

  /** Si mientras tanto salió o entró otra persona, la respuesta ya no es suya. El token no sirve para saberlo: se renueva. */
  private anotar(quien: string | null, simulables: readonly ParteSimulable[]): void {
    if (this.sesion.abierta() && this.sesion.sujeto() === quien) this.sesion.simulables.set(simulables)
  }

  consultar(grupoId?: string): Observable<boolean> {
    const partes = PARTES.filter((p) => this.sesion.puede(PERMISO_DE_PARTE[p]))
    if (!partes.length) return of(false)
    const quien = this.sesion.sujeto()
    return forkJoin(partes.map((p) => this.existe(p, grupoId))).pipe(
      map((hay) => partes.filter((_, i) => hay[i])),
      tap((simulables) => this.anotar(quien, simulables)),
      map((simulables) => simulables.length > 0),
    )
  }

  private existe(parte: ParteSimulable, grupoId?: string): Observable<boolean> {
    if (parte === 'cuotas') return this.cuotas(grupoId)
    return this.http.get(urlDeOrdenes(this.gateway, parte), { params: { limite: 1 } }).pipe(
      map(() => true),
      catchError(() => of(false)),
    )
  }
}
