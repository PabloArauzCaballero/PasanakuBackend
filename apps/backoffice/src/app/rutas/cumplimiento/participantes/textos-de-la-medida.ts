import { httpResource } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { Boton } from '@aportaya/ui/boton/boton';
import type { ExpedienteDeMedida } from 'clientes/angular/identidad/model/expedienteDeMedida';
import { GATEWAY } from '../../../nucleo/gateway';
import { Sesion } from '../../../nucleo/sesion';
import { tieneAlguno } from '../compartido/acceso';
import { textosDeMedida as T } from '../textos-de-medida';
import { DialogoDeTexto, type PasoDeTexto } from './dialogo-de-texto';

const CERRADAS = ['FIRME', 'DESESTIMADA', 'REVOCADA', 'CUMPLIDA', 'PRESCRITO'];

/**
 * CU-134 · lo que la persona va a leer de una medida, y los pasos que faltan para avisarle. Se pide al abrirlo (la ficha
 * trae solo el resumen). Cada botón aparece con su permiso y en su momento; el servidor lo vuelve a validar.
 */
@Component({
  selector: 'ap-textos-de-la-medida',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, DialogoDeTexto],
  template: `
    @if (!abierto()) {
      <ap-boton tamano="sm" (pulsado)="abierto.set(true)">{{ T.ver }}</ap-boton>
    } @else if (detalle.error()) {
      <p role="alert">{{ T.falla }}</p>
      <ap-boton tamano="sm" (pulsado)="detalle.reload()">{{ T.reintentar }}</ap-boton>
    } @else if (detalle.hasValue()) {
      <ul>
        @for (t of textos(); track $index) {
          <li>
            <strong>{{ T.tipos[t.tipo] }}</strong> · {{ revision(t.revision) }}
            <p>{{ t.texto ?? T.general }}</p>
            @if (t.observacion) {
              <p>{{ t.observacion }}</p>
            }
          </li>
        } @empty {
          <li>{{ T.vacio }}</li>
        }
      </ul>
      <div class="acciones">
        @for (p of pasos(); track p) {
          <ap-boton tamano="sm" (pulsado)="paso.set(p)">{{ T[p] }}</ap-boton>
        }
      </div>
    } @else {
      <p role="status">{{ T.cargando }}</p>
    }
    @if (paso(); as p) {
      <ap-dialogo-de-texto
        [paso]="p"
        [expedienteId]="medida().expedienteId"
        (cerrado)="paso.set(null)"
        (hecho)="terminar()"
      />
    }
  `,
  styles: `
    :host {
      display: grid;
      gap: var(--s2);
      justify-items: start;
    }
    ul {
      margin: 0;
      padding-left: var(--s5);
    }
    p {
      margin: 0;
    }
    .acciones {
      display: flex;
      flex-wrap: wrap;
      gap: var(--s2);
    }
  `,
})
export class TextosDeLaMedida {
  readonly medida = input.required<ExpedienteDeMedida>();
  readonly cambio = output<void>();

  protected readonly T = T;
  private readonly sesion = inject(Sesion);
  private readonly gateway = inject(GATEWAY);
  protected readonly abierto = signal(false);
  protected readonly paso = signal<PasoDeTexto | null>(null);
  protected readonly detalle = httpResource<ExpedienteDeMedida>(() =>
    this.abierto()
      ? `${this.gateway}/identidad/medidas-cuenta/${encodeURIComponent(this.medida().expedienteId)}`
      : undefined,
  );
  protected readonly textos = computed(() =>
    this.detalle.hasValue() ? (this.detalle.value()?.textosParaLaPersona ?? []) : [],
  );
  protected readonly revision = (r: string | undefined) =>
    T.revisiones[(r ?? 'PENDIENTE') as keyof typeof T.revisiones];

  protected readonly pasos = computed<PasoDeTexto[]>(() => {
    const m = this.medida();
    if (m.resultadoDecision || CERRADAS.includes(m.estado)) return [];
    const propone = tieneAlguno(this.sesion, ['PARTICIPANTES_MEDIDA_PROPONER']);
    const decide = tieneAlguno(this.sesion, ['PARTICIPANTES_MEDIDA_DECIDIR']);
    const hechos = this.textos().filter((t) => t.tipo === 'HECHOS');
    const pendiente = hechos.some((t) => !t.revision);
    const aprobado = hechos.some((t) => t.revision === 'APROBADO');
    const pasos: PasoDeTexto[] = [];
    if (propone && !pendiente) pasos.push('escribir');
    if (decide && pendiente) pasos.push('aprobar', 'devolver');
    if (propone && aprobado && !pendiente && !m.fechaLimiteDescargo) pasos.push('avisar');
    return pasos;
  });

  protected terminar(): void {
    this.paso.set(null);
    this.detalle.reload();
    this.cambio.emit();
  }
}
