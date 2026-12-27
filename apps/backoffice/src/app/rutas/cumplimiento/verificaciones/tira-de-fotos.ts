import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { CaraDelExpediente, type ExpedienteEnRevision } from 'clientes/angular/kyc'
import { Sesion } from '../../../nucleo/sesion'
import { crearPedirContenido, motivosDeLectura, type MotivoDeLectura } from '../dominio/cu02-expedientes'
import { caraEnPalabras } from '../dominio/cu02-presentacion'
import { textosCumplimiento } from '../textos'

/**
 * Las cinco caras del expediente —anverso, reverso, selfie y los dos perfiles—, **una al
 * lado de la otra**, con su nombre en palabras. Qué cara está cargada lo dice la pestaña que
 * la aloja (`ap-vista-fotos-del-expediente`); acá solo el botón y las fotos.
 *
 * Juntas y no de a una: aprobar es cotejar la cara contra el documento, y cotejar es
 * mirar las dos a la vez. Antes cada foto reemplazaba a la anterior en el mismo
 * hueco, así que la decisión se tomaba de memoria.
 *
 * Las fotos se piden **al abrir**, nunca al listar: cada foto de una cédula es un dato
 * personal sensible y cada lectura queda registrada. Una grilla que precarga todas las
 * caras de toda la cola es una filtración cómoda.
 *
 * Se piden como **binario**, no como enlace. El almacén no es público —red interna, sin
 * puerto ni dominio (ADR-034)— así que la URL prefirmada apunta a `minio:9000`, que el
 * navegador no resuelve: las tres fotos salían rotas. Los bytes los sirve el servicio
 * dueño tras validar permiso, y acá se vuelven un `blob:` que se revoca al salir —si no,
 * cada apertura deja una cédula viva en la memoria de la pestaña.
 */
@Component({
  selector: 'ap-tira-de-fotos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, GrupoRadio],
  template: `
    @if (!puedeVer()) {
      <ap-alerta tono="info">{{ t.sinDocumentoPorCargo }}</ap-alerta>
    } @else {
      @if (opciones().length > 1 && !abierto()) {
        <ap-grupo-radio [etiqueta]="t.paraQue" [opciones]="opciones()" [(elegido)]="elegido" />
      }
      <p class="fotos">
        <ap-boton variante="fantasma" [icono]="abierto() ? 'ojoCerrado' : 'imagen'" [deshabilitado]="expediente().fotos.length === 0 || !motivo()" (pulsado)="alternar()">
          {{ abierto() ? t.ocultarFotos : t.verFotos }}
        </ap-boton>
      </p>
    }

    @if (abierto()) {
      <div class="tira">
        @for (cara of caras; track cara) {
          <figure>
            <figcaption>{{ nombre(cara) }}</figcaption>
            @if (url()[cara]; as u) {
              <img [src]="u" [alt]="t.fotoDe + ' ' + expediente().nombreCompleto + ' — ' + nombre(cara)" />
            } @else if (fallo()[cara]) {
              <!-- Una foto que no llega lo dice y ofrece reintentar. Quedarse «cargando»
                   para siempre hace que quien revisa espere por algo que nunca va a venir. -->
              <button type="button" class="hueco fallo" (click)="pedir(cara)">{{ t.fotoFallo }}</button>
            } @else if (expediente().fotos.includes(cara)) {
              <p class="hueco">{{ t.cargandoFoto }}</p>
            } @else {
              <p class="hueco">{{ t.faltante }}</p>
            }
          </figure>
        }
      </div>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: var(--s3); }
    .fotos { display: flex; align-items: center; gap: var(--s2); flex-wrap: wrap; margin: 0; color: var(--text-2); font-size: .875rem; }
    /* Las tres juntas; en pantalla angosta se apilan solas y no rompen el ancho. */
    .tira { display: grid; grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr)); gap: var(--s3); }
    figure { margin: 0; display: flex; flex-direction: column; gap: var(--s1); }
    figcaption { font-size: .75rem; color: var(--text-2); letter-spacing: .04em; }
    .hueco { margin: 0; padding: var(--s4); text-align: center; color: var(--text-3); font-size: .8125rem;
             border: var(--borde-fino) dashed var(--border); border-radius: var(--r-md); }
    .fallo { width: 100%; font: inherit; color: var(--aviso-texto); background: none; cursor: pointer; }
    .fallo:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    img { width: 100%; border-radius: var(--r-md); border: var(--borde-fino) solid var(--border); }
  `,
})
export class TiraDeFotos {
  readonly expediente = input.required<ExpedienteEnRevision>()

  protected readonly t = textosCumplimiento.verificaciones
  // Tipado explícito: así la variable del `@for` es una cara del contrato y no `unknown`,
  // tanto contra el doble `clientes/angular/kyc.ts` como contra el cliente generado.
  protected readonly caras = Object.values(CaraDelExpediente) as CaraDelExpediente[]
  protected readonly abierto = signal(false)
  protected readonly url = signal<Partial<Record<CaraDelExpediente, string>>>({})
  protected readonly fallo = signal<Partial<Record<CaraDelExpediente, boolean>>>({})
  protected readonly nombre = caraEnPalabras

  private readonly sesion = inject(Sesion)
  /** Solo para explicar: quién ve el documento lo decide el servidor en cada foto. */
  protected readonly puedeVer = computed(() => this.sesion.puede('DOCUMENTO_IDENTIDAD_VER'))
  protected readonly opciones = computed(() => motivosDeLectura(this.expediente()).map((valor) => ({ valor, texto: this.t.motivos[valor] })))
  protected readonly elegido = signal<string | null>(null)
  /** Con una sola razón posible (el alta que espera decisión) no se pregunta. */
  protected readonly motivo = computed(() => {
    const posibles = motivosDeLectura(this.expediente())
    return posibles.length === 1 ? posibles[0] : posibles.find((m) => m === this.elegido())
  })

  private readonly pedirContenido = crearPedirContenido()

  constructor() {
    // Un `blob:` vive hasta que se lo revoca, aunque la pantalla ya no esté: sin esto,
    // recorrer la cola deja una cédula por foto abierta en la memoria de la pestaña.
    inject(DestroyRef).onDestroy(() => this.soltar())
  }

  private soltar(): void {
    for (const url of Object.values(this.url())) {
      if (url) URL.revokeObjectURL(url)
    }
    this.url.set({})
    this.fallo.set({})
  }

  /**
   * Al abrir pide **solo las caras que existen**: pedir una que no está cargada
   * devuelve 422 y llenaría la bitácora de lecturas que nunca leyeron nada.
   */
  protected alternar(): void {
    const seAbre = !this.abierto()
    this.abierto.set(seAbre)
    // Al cerrar se sueltan: una foto que ya no se mira no tiene por qué seguir en memoria.
    if (!seAbre) {
      this.soltar()
      return
    }
    for (const cara of this.caras) {
      if (!this.expediente().fotos.includes(cara) || this.url()[cara]) continue
      this.pedir(cara)
    }
  }

  protected pedir(cara: CaraDelExpediente): void {
    const motivo: MotivoDeLectura | undefined = this.motivo()
    if (!motivo) return
    this.fallo.update((actual) => ({ ...actual, [cara]: false }))
    this.pedirContenido(this.expediente().verificacionId, cara, motivo).subscribe({
      next: (bytes) => this.url.update((actual) => ({ ...actual, [cara]: URL.createObjectURL(bytes) })),
      error: () => this.fallo.update((actual) => ({ ...actual, [cara]: true })),
    })
  }
}
