import { ChangeDetectionStrategy, Component, computed, DestroyRef, inject, input, signal } from '@angular/core';
import { Alerta } from '@aportaya/ui/alerta/alerta';
import { Boton } from '@aportaya/ui/boton/boton';
import { map } from 'rxjs';
import { Sesion } from '../../../nucleo/sesion';
import { DialogoDeActo } from '../../sistemas/compartido/dialogo-de-acto';
import { tieneAlguno } from '../compartido/acceso';
import { accionesDeParticipantes, type CampoRevelable } from '../dominio/cu134-acciones';
import { textosAcciones } from '../textos-acciones-participantes';

const T = textosAcciones.revelar;
const NOMBRE: Record<CampoRevelable, string> = { TELEFONO: 'teléfono', CORREO: 'correo' };

/**
 * CU-134 · revelar el teléfono o el correo completo de un participante, con segundo factor y justificación (R-SEG-12).
 * El valor vive solo en memoria de esta pantalla: no se guarda, no se registra, se pierde al salir y se borra cuando
 * vence la revelación (lo que dura lo dice el servidor); para verlo de nuevo hay que volver a pedirlo.
 */
@Component({
  selector: 'ap-revelar-dato',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, DialogoDeActo],
  template: `
    @if (habilitado()) {
      <div class="acciones">
        <ap-boton tamano="sm" icono="candado" (pulsado)="campo.set('TELEFONO')">{{
          T.telefono
        }}</ap-boton>
        @if (tieneCorreo()) {
          <ap-boton tamano="sm" icono="candado" (pulsado)="campo.set('CORREO')">{{
            T.correo
          }}</ap-boton>
        }
      </div>
    }
    @if (revelado(); as r) {
      <ap-alerta tono="aviso" [titulo]="T.revelado(nombre(r.campo))"
        >{{ r.valor }} <span class="vence">{{ T.seBorra(minutos()) }}</span></ap-alerta
      >
    }
    @if (vencido()) {
      <p class="vencido" role="status">{{ T.vencido }}</p>
    }
    @if (campo(); as c) {
      <ap-dialogo-de-acto
        [titulo]="T.titulo(nombre(c))"
        [textoDeConfirmar]="T.confirmar"
        [efecto]="T.efecto"
        [etiquetaDeMotivo]="T.motivo"
        [minimoDeMotivo]="10"
        [maximoDeMotivo]="300"
        [accion]="accion(c)"
        [atadura]="{ acto: 'REVELAR_DATO_DE_PARTICIPANTE', recurso: usuarioId() }"
        [abierto]="true"
        (abiertoChange)="!$event && campo.set(null)"
      />
    }
  `,
  styles: `
    .acciones {
      display: flex;
      flex-wrap: wrap;
      gap: var(--s2);
    }
    .vence { display: block; margin-top: var(--s1); font: var(--t-ayuda); }
    .vencido { margin: 0; color: var(--text-2); }
  `,
})
export class RevelarDato {
  readonly usuarioId = input.required<string>();
  readonly tieneCorreo = input(false);

  protected readonly T = T;
  private readonly sesion = inject(Sesion);
  private readonly api = accionesDeParticipantes();
  protected readonly campo = signal<CampoRevelable | null>(null);
  protected readonly revelado = signal<{ campo: CampoRevelable; valor: string } | null>(null);
  protected readonly minutos = signal(0);
  protected readonly vencido = signal(false);
  private vencimiento: ReturnType<typeof setTimeout> | undefined;
  protected readonly habilitado = computed(() =>
    tieneAlguno(this.sesion, ['DATOS_SENSIBLES_LEER']),
  );
  protected readonly nombre = (c: CampoRevelable) => NOMBRE[c];

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.vencimiento));
  }

  protected accion(campo: CampoRevelable) {
    return (evidencia: string, motivo: string) =>
      this.api.revelar(this.usuarioId(), campo, motivo, evidencia).pipe(
        map((dato) => {
          this.mostrar(campo, dato.valor, dato.vigenciaSegundos);
          return dato;
        }),
      );
  }

  private mostrar(campo: CampoRevelable, valor: string, segundos: number): void {
    clearTimeout(this.vencimiento);
    this.vencido.set(false);
    this.revelado.set({ campo, valor });
    this.minutos.set(Math.ceil(segundos / 60));
    this.vencimiento = setTimeout(() => {
      this.revelado.set(null);
      this.vencido.set(true);
    }, segundos * 1000);
  }
}
