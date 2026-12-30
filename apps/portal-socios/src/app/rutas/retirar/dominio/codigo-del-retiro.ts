import { map, of, switchMap, type Observable } from 'rxjs'
import type { LigaduraDeRetiro } from 'clientes/angular/identidad'
import { crearApiDelSocio } from '../../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../../nucleo/errores'
import type { Plano } from '../../../nucleo/plano'

type Ligadura = Plano<LigaduraDeRetiro>

/**
 * El segundo factor de UN retiro: su desafío, y la evidencia que sale de verificar el código. El desafío lleva la `ligadura`
 * (billetera, cuenta del negocio, monto, moneda y clave; `identidad.yaml`, `LigaduraDeRetiro`), así que el código confirma ese
 * retiro y ningún otro. La evidencia se reusa mientras no se sepa cómo terminó. Va en el contexto de inyección del flujo.
 */
export class CodigoDelRetiro {
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  private desafioId: string | null = null
  private confirma: string | null = null
  private evidencia: string | null = null

  /** Con la evidencia ya emitida no hace falta otro código. */
  verificado(): boolean {
    return this.evidencia !== null
  }

  /** Lo que se abrió confirma otra cosa que esta (la cuenta de destino cambió en el medio). */
  confirmaOtraCosa(ligadura: Ligadura): boolean {
    return this.confirma !== null && this.confirma !== JSON.stringify(ligadura)
  }

  soltar(): void {
    this.desafioId = this.confirma = this.evidencia = null
  }

  abrir(ligadura: Ligadura): Observable<string> {
    this.confirma = JSON.stringify(ligadura)
    return this.api.abrirDesafio({ proposito: 'RETIRO', ligadura }, this.clave.valor(this.confirma)).pipe(
      map((d) => {
        this.clave.cerrar()
        return (this.desafioId = d.desafioId)
      }),
    )
  }

  /** La evidencia que ya había, o la que sale de este código. */
  evidenciaDe(ligadura: Ligadura, codigo: string): Observable<string> {
    if (this.evidencia) return of(this.evidencia)
    return (this.desafioId ? of(this.desafioId) : this.abrir(ligadura)).pipe(
      switchMap((id) => this.api.verificarDesafio(id, codigo)),
      map((v) => (this.evidencia = v.evidencia)),
    )
  }

  /** Falló el código o su desafío. */
  fallo(e: ErrorTraducido): void {
    this.clave.cerrar(e)
  }
}
