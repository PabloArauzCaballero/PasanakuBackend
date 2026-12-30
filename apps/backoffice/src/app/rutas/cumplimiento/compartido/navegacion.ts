import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { RouterLink, RouterLinkActive } from '@angular/router'
import { Sesion } from '../../../nucleo/sesion'
import { tieneAlguno } from './acceso'

/** Cada entrada lleva los MISMOS códigos que su ruta en `cumplimiento.routes.ts`: lo que no se puede abrir, no se ofrece. */
export const ENTRADAS_DE_CUMPLIMIENTO: readonly { ruta: string; texto: string; codigos: readonly string[] }[] = [
  { ruta: '/cumplimiento/verificaciones', texto: 'Identidad', codigos: ['VERIFICACION_RESOLVER'] },
  // P-25 (B-59): la cuenta destino la decide un operador con el mismo permiso de la cola de identidad.
  { ruta: '/cumplimiento/cuentas-destino', texto: 'Cuentas destino', codigos: ['VERIFICACION_RESOLVER'] },
  // CU-143: los documentos de un negocio que pueden traer una cédula los abre el mismo permiso que las fotos de la verificación.
  { ruta: '/cumplimiento/negocios', texto: 'Negocios', codigos: ['DOCUMENTO_IDENTIDAD_VER'] },
  // CU-143: las coincidencias en listas de un negocio las mira quien ve el cribado.
  { ruta: '/cumplimiento/coincidencias', texto: 'Coincidencias de negocios', codigos: ['CRIBADO_VER'] },
  { ruta: '/cumplimiento/alertas', texto: 'Alertas', codigos: ['CUMPLIMIENTO_ALERTAS'] },
  // CU-06: ver el cribado pide su permiso; decidir pide además CRIBADO_RESOLVER, y lo mira la pantalla.
  { ruta: '/cumplimiento/cribados', texto: 'Coincidencias con listas', codigos: ['CRIBADO_VER'] },
  { ruta: '/cumplimiento/casos', texto: 'Casos', codigos: ['CUMPLIMIENTO_CASOS'] },
  // CU-14 · R-BIL-64: el permiso de una sola devolución de un negocio frenado lo firman dos personas que deciden casos.
  { ruta: '/cumplimiento/devoluciones', texto: 'Devoluciones en revisión', codigos: ['CUMPLIMIENTO_CASOS_DECIDIR'] },
  // P-12: resolver un descargo es `INCUMPLIMIENTO_RESOLVER` (garantia 1.6.0); lo exige el servidor en cada lectura y escritura.
  { ruta: '/cumplimiento/descargos', texto: 'Descargos', codigos: ['INCUMPLIMIENTO_RESOLVER'] },
  { ruta: '/cumplimiento/descargos/sin-aviso', texto: 'Expedientes sin aviso', codigos: ['INCUMPLIMIENTO_RESOLVER'] },
  { ruta: '/cumplimiento/descargos/anulaciones', texto: 'Anulaciones', codigos: ['INCUMPLIMIENTO_RESOLVER'] },
  { ruta: '/cumplimiento/apelaciones', texto: 'Apelaciones', codigos: ['INCUMPLIMIENTO_RESOLVER'] },
  { ruta: '/cumplimiento/bloqueos', texto: 'Bloqueos de autoridad', codigos: ['BLOQUEO_AUTORIDAD_REGISTRAR', 'BLOQUEO_AUTORIDAD_LEVANTAR'] },
  // CU-07: un permiso propio; el que revela datos de una persona no alcanza.
  { ruta: '/cumplimiento/derechos', texto: 'Derechos sobre datos', codigos: ['DERECHOS_DATOS_ATENDER'] },
  { ruta: '/cumplimiento/participantes', texto: 'Participantes', codigos: ['PARTICIPANTES_LEER'] },
  { ruta: '/cumplimiento/participantes/sin-aviso', texto: 'Medidas sin aviso', codigos: ['PARTICIPANTES_LEER'] },
  { ruta: '/cumplimiento/uif/reportes', texto: 'Reportes UIF', codigos: ['CUMPLIMIENTO_REPORTAR', 'AUDITORIA_LEER'] },
  // CU-41 y CU-42: permiso propio; reportar y auditar no lo abren.
  { ruta: '/cumplimiento/uif/operaciones', texto: 'Formularios de operaciones', codigos: ['OPERACIONES_RELEVANTES_VER'] },
  { ruta: '/cumplimiento/uif/requerimientos', texto: 'Requerimientos', codigos: ['REQUERIMIENTO_AUTORIDAD_VER', 'OFICIAL_CUMPLIMIENTO', 'AUDITORIA_LEER'] },
  { ruta: '/cumplimiento/continuidad', texto: 'Continuidad', codigos: ['RESPONSABLE_RIESGOS', 'AUDITORIA_LEER'] },
  { ruta: '/cumplimiento/actas', texto: 'Actas de comité', codigos: ['OFICIAL_CUMPLIMIENTO', 'AUDITORIA_LEER'] },
  { ruta: '/cumplimiento/riesgos/eventos', texto: 'Eventos de riesgo', codigos: ['RESPONSABLE_RIESGOS', 'AUDITORIA_LEER'] },
  { ruta: '/cumplimiento/seguridad/incidentes', texto: 'Incidentes', codigos: ['RESPONSABLE_SEGURIDAD', 'OFICIAL_CUMPLIMIENTO', 'AUDITORIA_LEER'] },
]

@Component({
  selector: 'ap-navegacion-de-cumplimiento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, RouterLinkActive],
  template: `
    <nav aria-label="Cumplimiento">
      <ul>
        @for (e of entradas(); track e.ruta) {
          <li><a [routerLink]="e.ruta" routerLinkActive="activa" ariaCurrentWhenActive="page">{{ e.texto }}</a></li>
        }
      </ul>
    </nav>
  `,
  styles: `
    ul { display: flex; flex-wrap: wrap; gap: var(--s2); list-style: none; margin: 0; padding: 0; }
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); padding: 0 var(--s3); border-radius: var(--r-md); color: var(--text-2); text-decoration: none; }
    a.activa { background: var(--surface-2); color: var(--text); font-weight: 600; }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class NavegacionDeCumplimiento {
  private readonly sesion = inject(Sesion)
  protected readonly entradas = computed(() => ENTRADAS_DE_CUMPLIMIENTO.filter((e) => tieneAlguno(this.sesion, e.codigos)))
}
