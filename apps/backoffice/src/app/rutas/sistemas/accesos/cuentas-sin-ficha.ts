import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { DialogoDeActo } from '../compartido/dialogo-de-acto'
import { accionesDeFichas, tableroDeFichas, type CuentaSinFicha, type SolicitudDeFicha } from '../dominio/fichas-de-cuentas'

type Resolucion = { s: SolicitudDeFicha; modo: 'aprobacion' | 'rechazo' }

/** CU-08 · cuentas con cargo interno y sin ficha: una persona la propone y otra la aprueba. */
@Component({
  selector: 'ap-cuentas-sin-ficha',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, DialogoDeActo, Esqueleto],
  template: `
    <h2>Cuentas sin ficha</h2>
    @if (recurso.isLoading()) {
      <ap-esqueleto [lineas]="2" etiqueta="Cargando las cuentas sin ficha" />
    } @else if (recurso.error()) {
      <p role="alert">No se pudieron cargar las cuentas sin ficha.</p>
      <ap-boton variante="enlace" (pulsado)="recurso.reload()">Volver a intentar</ap-boton>
    } @else {
      @if (aviso()) { <ap-alerta tono="ok" titulo="Listo">{{ aviso() }}</ap-alerta> }
      @if (sinFicha().length === 0 && pendientes().length === 0) { <p class="nota">Todas las cuentas internas tienen su ficha.</p> }
      <ul>
        @for (s of pendientes(); track s.id) {
          <li>
            <span><strong>{{ s.usuarioNombre ?? 'Sin nombre registrado' }}</strong> · {{ s.departamento }} · {{ s.cargo }}
              <span class="nota">La pidió {{ s.pedidaPorNombre ?? 'alguien sin nombre registrado' }}: {{ s.motivo }}</span></span>
            <span class="acciones">
              <ap-boton variante="primario" tamano="sm" (pulsado)="resolver.set({ s, modo: 'aprobacion' })">Aprobar ficha</ap-boton>
              <ap-boton variante="fantasma" tamano="sm" (pulsado)="resolver.set({ s, modo: 'rechazo' })">Rechazar</ap-boton>
            </span>
          </li>
        }
        @for (c of sinFicha(); track c.usuarioId) {
          <li>
            <span><strong>{{ c.nombre }}</strong><span class="nota">{{ c.roles.join(', ') }}</span></span>
            <ap-boton variante="fantasma" tamano="sm" (pulsado)="proponer(c)">Proponer ficha<span class="solo-lector"> de {{ c.nombre }}</span></ap-boton>
          </li>
        }
      </ul>
    }
    @if (para(); as c) {
      <ap-dialogo-de-acto [atadura]="{ acto: 'ACTUALIZAR_USUARIO_INTERNO', recurso: c.usuarioId }" [titulo]="'Ficha de ' + c.nombre" textoDeConfirmar="Proponer ficha" [maximoDeMotivo]="160" [valido]="valida()" efecto="No se guarda todavía: otra persona la tiene que aprobar." [accion]="pedir" [abierto]="true" (abiertoChange)="!$event && para.set(null)" (completado)="alTerminar('Ficha propuesta. Falta que otra persona la apruebe.')">
        <ap-campo etiqueta="Departamento" [(valor)]="departamento" />
        <ap-campo etiqueta="Cargo" [(valor)]="cargo" />
      </ap-dialogo-de-acto>
    }
    @if (resolver(); as r) {
      <ap-dialogo-de-acto [atadura]="{ acto: r.modo === 'aprobacion' ? 'APROBAR_SOLICITUD_DE_ROL' : 'RECHAZAR_SOLICITUD_DE_ROL', recurso: r.s.id }" [titulo]="(r.modo === 'aprobacion' ? 'Aprobar' : 'Rechazar') + ' la ficha'" [textoDeConfirmar]="r.modo === 'aprobacion' ? 'Aprobar' : 'Rechazar'" [destructivo]="r.modo === 'rechazo'" [maximoDeMotivo]="160" [accion]="decidir(r)" [abierto]="true" (abiertoChange)="!$event && resolver.set(null)" (completado)="alTerminar(r.modo === 'aprobacion' ? 'La ficha quedó cargada.' : 'El pedido se descartó.')">
        <p>{{ r.s.usuarioNombre }} · {{ r.s.departamento }} · {{ r.s.cargo }}</p>
      </ap-dialogo-de-acto>
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); }
    h2 { margin: 0; font: var(--t-titulo-3); }
    p, ul { margin: 0; padding: 0; }
    ul { display: grid; gap: var(--s2); list-style: none; }
    li { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: var(--s2); overflow-wrap: anywhere; }
    .nota { display: block; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .acciones { display: flex; gap: var(--s2); }
    .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; }
  `,
})
export class CuentasSinFicha {
  private readonly acciones = accionesDeFichas()
  protected readonly recurso = tableroDeFichas()
  protected readonly sinFicha = computed(() => (this.recurso.hasValue() ? this.recurso.value().sinFicha.filter((c) => !this.conPedido().has(c.usuarioId)) : []))
  protected readonly pendientes = computed(() => (this.recurso.hasValue() ? this.recurso.value().pendientes : []))
  private readonly conPedido = computed(() => new Set(this.pendientes().map((s) => s.usuarioId)))
  protected readonly para = signal<CuentaSinFicha | null>(null)
  protected readonly resolver = signal<Resolucion | null>(null)
  protected readonly departamento = signal('')
  protected readonly cargo = signal('')
  protected readonly aviso = signal('')
  protected readonly valida = computed(() => [this.departamento(), this.cargo()].every((v) => v.trim().length > 0) && this.departamento().length <= 60 && this.cargo().length <= 80)

  protected proponer(cuenta: CuentaSinFicha): void {
    this.aviso.set('')
    this.departamento.set('')
    this.cargo.set('')
    this.para.set(cuenta)
  }

  protected readonly pedir = (evidenciaMfa: string, motivo: string) =>
    this.acciones.pedir(this.para()!.usuarioId, { departamento: this.departamento().trim(), cargo: this.cargo().trim(), motivo, evidenciaMfa })

  protected decidir({ s, modo }: Resolucion) {
    return (evidenciaMfa: string, motivo: string) => this.acciones.resolver(s.id, modo, { motivo, evidenciaMfa })
  }

  protected alTerminar(aviso: string): void {
    this.aviso.set(aviso)
    this.para.set(null)
    this.resolver.set(null)
    this.recurso.reload()
  }
}
