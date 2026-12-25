import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { accionesDeCredenciales } from './dominio/credenciales'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { PersonaSinRol, PlantillaDeAcceso } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.credenciales
const ROLES = (['ADMIN', 'VENTAS', 'ATENCION'] as const).map((valor) => ({ valor, texto: textosSocios.plantillas[valor] }))

/**
 * CU-145 · Las personas vinculadas al negocio sin rol, que no pueden entrar. El rol se elige: nunca viene uno puesto. Un solo
 * paso les da el rol y, si hace falta, les manda el enlace; el servidor aplica las mismas reglas que al invitar.
 */
@Component({
  selector: 'ap-personas-sin-rol',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ErrorDeEnvio, Fecha, ListaDeOpciones],
  template: `
    @if (aviso()) { <div role="status"><ap-alerta tono="ok">{{ aviso() }}</ap-alerta></div> }
    @if (personas().length) {
      <h3>{{ t.sinRol }}</h3>
      <p class="nota">{{ t.explicacionSinRol }}</p>
      <ul>
        @for (p of personas(); track p.representanteId) {
          <li>
            <div class="quien"><strong>{{ p.nombre }}</strong><span class="nota">{{ p.correoEnmascarado }} · vinculada desde <ap-fecha [iso]="p.desde" /></span></div>
            <ap-lista-de-opciones class="rol" [etiqueta]="t.elegirRol(p.nombre)" [opciones]="roles" [textoVacio]="t.sinElegir" [valor]="elegidos()[p.representanteId] ?? ''" (valorChange)="elegir(p, $event)" [error]="falta() === p.representanteId ? t.faltaElegirRol : ''" [deshabilitado]="!!ocupado()" />
            <ap-boton variante="primario" [cargando]="ocupado() === p.representanteId" [deshabilitado]="!!ocupado()" (pulsado)="asignar(p)">{{ t.darAcceso }}</ap-boton>
          </li>
        }
      </ul>
      <ap-error-de-envio [error]="rechazo()" />
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    :host:empty { display: none; }
    h3 { font: var(--t-cuerpo-fuerte); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); overflow-wrap: anywhere; }
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; flex-wrap: wrap; align-items: end; gap: var(--s2) var(--s4); padding: var(--s3) 0; border-bottom: var(--borde-fino) solid var(--border); }
    .quien { display: grid; min-width: 0; flex: 1 1 14rem; align-self: center; }
    .rol { flex: 0 1 14rem; min-width: 0; }
  `,
})
export class PersonasSinRol {
  readonly socioId = input.required<string>()
  readonly personas = input.required<PersonaSinRol[]>()
  /** Hubo un intento, salga bien o no: la lista de arriba se vuelve a pedir. */
  readonly intentado = output<boolean>()

  private readonly acciones = accionesDeCredenciales()
  protected readonly t = t
  protected readonly roles = ROLES
  protected readonly elegidos = signal<Record<string, string>>({})
  protected readonly falta = signal<string | null>(null)
  protected readonly ocupado = signal<string | null>(null)
  protected readonly aviso = signal<string | null>(null)
  protected readonly rechazo = signal<Rechazo | null>(null)

  protected elegir(p: PersonaSinRol, rol: string): void {
    this.elegidos.update((e) => ({ ...e, [p.representanteId]: rol }))
    this.falta.set(null)
  }

  protected async asignar(p: PersonaSinRol): Promise<void> {
    if (this.ocupado()) return
    const rol = this.elegidos()[p.representanteId] as PlantillaDeAcceso | undefined
    this.aviso.set(null)
    this.rechazo.set(null)
    this.falta.set(rol ? null : p.representanteId)
    if (!rol) return
    this.ocupado.set(p.representanteId)
    let listo = false
    try {
      const u = await this.acciones.asignarRol(this.socioId(), p, rol)
      this.aviso.set(t.rolAsignado(p.nombre, u.invitacionEnviada))
      listo = true
    } catch (e) {
      this.rechazo.set(traducirRechazo(e))
    } finally {
      this.ocupado.set(null)
      this.intentado.emit(listo)
    }
  }
}
