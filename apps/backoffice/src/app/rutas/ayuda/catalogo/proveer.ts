import type { Provider } from '@angular/core'
import { ALMACEN_DE_PROGRESO } from '@aportaya/tutoriales/almacen'
import { BITACORA_DE_TUTORIALES, BitacoraEnMemoria } from '@aportaya/tutoriales/bitacora'
import { IDENTIDAD_DE_TUTORIALES, type IdentidadDeQuienAprende } from '@aportaya/tutoriales/identidad'
import { PRESENTACION_DEL_CENTRO } from '@aportaya/tutoriales/centro/textos'
import { CARGADORES_DE_TUTORIALES, RUTAS_DEL_PRODUCTO } from '@aportaya/tutoriales/registro'
import { AlmacenRemoto } from '../../../nucleo/tutoriales/almacen-remoto'
import { Sesion } from '../../../nucleo/sesion'

/**
 * Las rutas raíz del backoffice, contra las que se valida que ningún tutorial apunte a
 * una pantalla que no existe. Sale de `app.routes.ts`; la prueba del catálogo falla si
 * alguna vez dejan de coincidir.
 */
export const RUTAS_CONOCIDAS: readonly string[] = ['/tablero', '/ingreso', '/operacion', '/cumplimiento', '/sistemas', '/contabilidad', '/publicidad', '/ayuda']

/**
 * Todo lo que hay que enchufar para que los tutoriales funcionen. Un solo lugar, para
 * que encender el almacén remoto el día que exista el endpoint sea cambiar una línea.
 *
 * **Este archivo es lo único de tutoriales que viaja en el arranque**, y a propósito no
 * importa ningún tutorial: el `import()` de abajo se resuelve recién cuando alguien
 * pide ayuda.
 */
export function proveerTutoriales(): Provider[] {
  return [
    { provide: CARGADORES_DE_TUTORIALES, useValue: () => import('./catalogo').then((m) => m.CATALOGO_DE_TUTORIALES), multi: true },
    { provide: RUTAS_DEL_PRODUCTO, useValue: RUTAS_CONOCIDAS },
    // ADR-045 (dec6): `identidad` ya expone el progreso (`/identidad/tutoriales/progreso`), así que el avance
    // viaja con la cuenta y no con el navegador. `AlmacenLocal` sigue siendo el almacén de las pruebas.
    { provide: ALMACEN_DE_PROGRESO, useClass: AlmacenRemoto },
    { provide: BITACORA_DE_TUTORIALES, useClass: BitacoraEnMemoria },
    identidadDelOperador(),
    {
      provide: PRESENTACION_DEL_CENTRO,
      useValue: {
        titulo: 'Centro de tutoriales',
        guia: { ruta: '/ayuda/procedimientos', texto: 'Ver guía de procedimientos' },
        proposito: 'Aprender a usar el backoffice haciéndolo, sobre las pantallas de verdad. Ningún tutorial toca datos ni confirma operaciones.',
      },
    },
  ]
}

/**
 * **Quién aprende, para el motor: el operador con sesión abierta.** Es el único lugar
 * donde el backoffice se distingue del sitio público, que provee un visitante anónimo
 * contra el mismo token. Se exporta aparte porque las pruebas lo necesitan tal cual.
 */
export function identidadDelOperador(): Provider {
  return {
    provide: IDENTIDAD_DE_TUTORIALES,
    useFactory: (sesion: Sesion): IdentidadDeQuienAprende => ({
      sujeto: () => sesion.sujeto(),
      puede: (permiso) => sesion.puede(permiso),
    }),
    deps: [Sesion],
  }
}
