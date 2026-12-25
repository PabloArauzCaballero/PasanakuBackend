import { HttpClient } from '@angular/common/http'
import { computed, effect, inject, Injectable, untracked } from '@angular/core'
import { catchError, forkJoin, map, of, tap, type Observable } from 'rxjs'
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
  /** Texto y no arreglo: renovar el token repite los mismos permisos y no tiene que volver a preguntar. */
  private readonly alcance = computed(() => PARTES.filter((p) => this.sesion.puede(PERMISO_DE_PARTE[p])).join())

  /** Lo llama el shell una vez: pregunta al abrir la sesión y si cambian los permisos. */
  vigilar(): void {
    effect(() => {
      this.alcance()
      untracked(() => this.consultar().subscribe())
    })
  }

  consultar(grupoId?: string): Observable<boolean> {
    const partes = PARTES.filter((p) => this.sesion.puede(PERMISO_DE_PARTE[p]))
    if (!partes.length) return of(false)
    const quien = this.sesion.token()
    return forkJoin(partes.map((p) => this.existe(p, grupoId))).pipe(
      map((hay) => partes.filter((_, i) => hay[i])),
      // Si mientras tanto salió o entró otra persona, la respuesta ya no es suya.
      tap((simulables) => this.sesion.token() === quien && this.sesion.simulables.set(simulables)),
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
