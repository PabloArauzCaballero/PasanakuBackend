import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import type { Seccion as NombreDeSeccion } from '../layout/icono-de-seccion'
import { PERMISO_DE_PARTE } from '../rutas/operacion/pagos-simulados/dominio/partes'
import { PERMISOS_DE_PERSONAL } from '../rutas/sistemas/personal-y-accesos'
import { ENTRADA_DE_CUMPLIMIENTO } from './menu-cumplimiento'

/** Una condición de acceso: alcanza con **uno** de sus permisos (`Sesion.puede`) o con que el rol sea uno de sus `roles`.
 * La misma forma que las guardias (`requierePermiso`, `requiereAlguno`, `soloRolesDeSistemas`), como dato: el menú pregunta sin navegar. */
export type Requisito = { readonly permisos?: readonly string[]; readonly roles?: readonly string[] }
/** Lo que el menú necesita de la sesión. `Sesion` lo cumple tal cual. */
export type Credenciales = { puede(permiso: string): boolean; rol(): string | null; haySimulador?(): boolean }

/**
 * Una pestaña de sección. `ruta` es absoluta (una pestaña puede vivir en otra rama de URL: «Admisiones a grupos» es
 * `/admisiones` y vive en Operación; «Catálogo de datos» es `/tablero/...` y vive en Configuración). `requiere` es la **cadena entera** de guardias que la ruta
 * atraviesa (sección y pantalla): todas tienen que cumplirse. Una pestaña con `grupo` no tiene ruta propia: lleva a la
 * primera de su grupo que la sesión puede abrir y despliega las demás como subpestañas.
 */
export type Pantalla = {
  readonly ruta: string
  readonly texto: string
  readonly icono: NombreDeIcono
  readonly requiere?: readonly Requisito[]
  readonly grupo?: readonly Pantalla[]
  /** Solo existe donde el servidor tiene el simulador (local/test): en los demás ambientes el menú es como si no estuviera. */
  readonly simulador?: true
}
/** Una entrada del menú lateral. Con `pantallas` va a la primera que la sesión puede abrir (y se oculta si no abre ninguna);
 * sin ellas, a `destino` si cumple `requiere`. `prefijos`: URLs de la sección que no son pestaña (fichas, raíces, enlaces). */
export type Entrada = {
  readonly ruta: NombreDeSeccion
  readonly texto: string
  readonly prefijos: readonly string[]
  readonly destino?: string
  readonly requiere?: readonly Requisito[]
  readonly pantallas?: readonly Pantalla[]
}
export type Grupo = { titulo: string | null; icono: NombreDeSeccion; entradas: readonly Entrada[] }

// La cadena de cada sección, copiada de `app.routes.ts` y de cada `*.routes.ts`. `menu-y-guardias.spec.ts` navega con
// el router real y falla si una pestaña visible rebota o una oculta abre: así esta copia no puede divergir en silencio.
const p = (...permisos: string[]): Requisito => ({ permisos })
const OPERACION = p('ver:operacion')
const CONTABILIDAD = p('ver:contabilidad')
const PUBLICIDAD = p('ver:publicidad')
const CONFIGURACION = p('ver:configuracion')
/** `ver:sistemas` y rol PLATAFORMA o SEGURIDAD, o el de catálogo que identidad agrega a `permisos` (`guardia-rol-sistemas.ts`: el `rol` del token real es siempre `OPERADOR`). */
const SISTEMAS = [p('ver:sistemas'), { roles: ['PLATAFORMA', 'SEGURIDAD'], permisos: ['ADMIN_PLATAFORMA', 'RESPONSABLE_SEGURIDAD', 'SYSTEMS_ADMIN'] }] as const
const sis = (ruta: string, texto: string, icono: NombreDeIcono): Pantalla => ({ ruta: `/sistemas/${ruta}`, texto, icono, requiere: SISTEMAS })
/** Una pantalla de «Personal y accesos»: la rama `/sistemas` la abre `ver:sistemas` y cada pantalla, el permiso que el servidor le exige. */
const per = (ruta: keyof typeof PERMISOS_DE_PERSONAL, texto: string, icono: NombreDeIcono): Pantalla => ({ ruta: `/sistemas/${ruta}`, texto, icono, requiere: [p('ver:sistemas'), p(...PERMISOS_DE_PERSONAL[ruta]!)] })

/**
 * El árbol del menú: seis entradas (sin «Inicio» desde 2026-10-28: se vuelve con el logo) y hasta ocho pestañas por
 * sección (A1, 2026-10-26: antes eran diez entradas y hasta catorce pestañas, con duplicados). Lo que salió del menú **sigue respondiendo por URL**: ni una ruta ni un
 * permiso cambió. El porqué de cada recorte está en `docs/trabajo/2026-10-26-backoffice-listados-y-navegacion/franjas/a.md`.
 *
 * **El menú oculta por comodidad**; el permiso real lo exige `canMatch` en cada ruta y lo verifica el servidor.
 */
export const MENU: readonly Grupo[] = [
  {
    titulo: null,
    icono: 'tablero',
    entradas: [
      {
        ruta: 'operacion',
        texto: 'Operación',
        prefijos: ['/operacion', '/admisiones', '/grupos'],
        pantallas: [
          { ruta: '/operacion/recargas', texto: 'Recargas y retiros', icono: 'moneda', grupo: [ // La plata que entra (CU-10, CU-173, CU-174) y la que espera para salir (CU-11).
              { ruta: '/operacion/recargas', texto: 'Recargas de saldo', icono: 'moneda', requiere: [OPERACION, p('RECARGA_VER')] },
              { ruta: '/operacion/pagos-sin-aplicar', texto: 'Pagos sin aplicar', icono: 'moneda', requiere: [OPERACION, p('TESORERIA_OPERAR', 'AUDITORIA_LEER')] },
              { ruta: '/operacion/retiros-pendientes', texto: 'Retiros pendientes', icono: 'reloj', requiere: [OPERACION, p('AUDITORIA_LEER')] },
              { ruta: '/operacion/pagos-simulados', texto: 'Pagos simulados', icono: 'interruptor', simulador: true, requiere: [OPERACION, p(...Object.values(PERMISO_DE_PARTE))] }] },
          { ruta: '/operacion/entregas', texto: 'Entregas', icono: 'entrega', grupo: [ // Del pozo al pago (CU-22 + CU-28); agrupadas: máx. ocho pestañas.
              { ruta: '/operacion/entregas', texto: 'Entregas automáticas', icono: 'entrega', requiere: [OPERACION, p('ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR')] },
              { ruta: '/operacion/entregas-detenidas', texto: 'Entregas detenidas', icono: 'advertencia', requiere: [OPERACION, p('ENTREGA_EJECUTAR', 'ENTREGA_AUTORIZAR', 'AUDITORIA_LEER')] },
              { ruta: '/operacion/desembolsos', texto: 'Desembolsos', icono: 'entrega', requiere: [OPERACION, p('ENTREGA_EJECUTAR', 'AUDITORIA_LEER')] },
              { ruta: '/operacion/repartos', texto: 'Pagos al terminar un grupo', icono: 'grupo', requiere: [OPERACION, p('TESORERIA_OPERAR')] }] },
          { ruta: '/operacion/reversos', texto: 'Reversos', icono: 'deshacer', grupo: [ // Lo que espera la segunda firma, y lo ya hecho.
              { ruta: '/operacion/por-autorizar', texto: 'Por autorizar', icono: 'deshacer', requiere: [OPERACION, p('REVERSO_AUTORIZAR')] },
              { ruta: '/operacion/reversos', texto: 'Historial de reversos', icono: 'deshacer', requiere: [OPERACION, p('AUDITORIA_LEER')] }] },
          { ruta: '/operacion/reclamos', texto: 'Reclamos', icono: 'mensaje', requiere: [OPERACION, p('RECLAMO_VER')] },
          // Custodia y cierre diario siguen en Operación: los abre `ver:operacion` (sus permisos de conciliar y cerrar). En la entrada
          // Contabilidad le mostraban esa sección a roles sin `ver:contabilidad` (el administrador de plataforma).
          { ruta: '/operacion/custodia', texto: 'Conciliación de custodia', icono: 'banco', requiere: [OPERACION, p('AUDITORIA_LEER')] },
          { ruta: '/operacion/cierres-diarios', texto: 'Cierres diarios', icono: 'reloj', requiere: [OPERACION, p('AUDITORIA_LEER')] },
          // Los grupos y quién entra: a un grupo (CU-68). Agrupadas para no pasar de ocho pestañas.
          { ruta: '/admisiones', texto: 'Grupos y admisiones', icono: 'grupo', grupo: [
              { ruta: '/admisiones', texto: 'Admisiones a grupos', icono: 'personaMas', requiere: [p('ver:admisiones')] },
              // Al final: Operación sigue abriendo en Admisiones, donde está la decisión del día (menu.spec).
              { ruta: '/grupos', texto: 'Grupos', icono: 'grupo', requiere: [p('ver:grupos')] },
          ] },
          { ruta: '/operacion/solicitudes-escaladas', texto: 'Solicitudes escaladas', icono: 'bandera', requiere: [OPERACION, p('SOLICITUD_INGRESO_VER')] },
        ],
      },
      { ruta: 'soporte', texto: 'Soporte', prefijos: ['/soporte'], pantallas: [ // CU-161
          { ruta: '/soporte/tickets', texto: 'Tickets', icono: 'mensaje', requiere: [p('ver:soporte'), p('TICKET_ATENDER')] },
          { ruta: '/soporte/respuestas', texto: 'Respuestas guardadas', icono: 'documento', requiere: [p('ver:soporte'), p('TICKET_ATENDER')] },
        ] },
      ENTRADA_DE_CUMPLIMIENTO,
      {
        ruta: 'contabilidad',
        texto: 'Contabilidad',
        prefijos: ['/contabilidad'],
        pantallas: [
          { ruta: '/contabilidad', texto: 'Períodos contables', icono: 'calendario', requiere: [CONTABILIDAD] },
          { ruta: '/contabilidad/asientos', texto: 'Libro de asientos', icono: 'libro', requiere: [CONTABILIDAD, p('CONTABILIDAD_LIBRO_LEER')] },
          { ruta: '/contabilidad/control', texto: 'Control de asientos', icono: 'balanza', requiere: [CONTABILIDAD, p('CONTABILIDAD_LIBRO_LEER')] },
          { ruta: '/contabilidad/presupuesto', texto: 'Presupuesto', icono: 'grafico', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_PRESUPUESTO')] },
          { ruta: '/contabilidad/compras', texto: 'Compras y cuentas por pagar', icono: 'recibo', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR')] },
          { ruta: '/contabilidad/cobros', texto: 'Cuentas por cobrar', icono: 'moneda', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_COBRAR')] },
          { ruta: '/contabilidad/estados', texto: 'Estados financieros', icono: 'balanza', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_REPORTES')] },
          { ruta: '/contabilidad/diferencias', texto: 'Diferencias del libro', icono: 'advertencia', requiere: [CONTABILIDAD, p('AUDITORIA_LEER')] },
        ],
      },
      {
        ruta: 'publicidad',
        texto: 'Publicidad',
        prefijos: ['/publicidad'],
        pantallas: [
          { ruta: '/publicidad/anunciantes', texto: 'Anunciantes', icono: 'megafono', requiere: [PUBLICIDAD, p('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_ADMINISTRAR')] },
          { ruta: '/publicidad/socios', texto: 'Socios', icono: 'banco', requiere: [PUBLICIDAD, p('PUBLICIDAD_ANUNCIANTES')] },
          { ruta: '/publicidad/anuncios', texto: 'Anuncios', icono: 'imagen', requiere: [PUBLICIDAD, p('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_ADMINISTRAR')] },
          { ruta: '/publicidad/campanas', texto: 'Campañas', icono: 'bandera', requiere: [PUBLICIDAD, p('PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_ADMINISTRAR')] },
          { ruta: '/publicidad/moderacion', texto: 'Moderación', icono: 'imagen', requiere: [PUBLICIDAD, p('PUBLICIDAD_MODERAR')] },
          { ruta: '/publicidad/chat', texto: 'Denuncias del chat', icono: 'mensaje', requiere: [PUBLICIDAD, p('CONVERSACIONES_MODERAR')] },
          { ruta: '/publicidad/avisos', texto: 'Avisos al teléfono', icono: 'campana', requiere: [PUBLICIDAD, p('PUSH_CAMPANA_GESTIONAR', 'PUSH_CAMPANA_APROBAR')] },
          { ruta: '/publicidad/liquidacion', texto: 'Liquidación', icono: 'recibo', requiere: [PUBLICIDAD, p('PUBLICIDAD_ANUNCIANTES')] },
        ],
      },
      {
        ruta: 'enlaces',
        texto: 'Enlaces y QR',
        prefijos: ['/enlaces'],
        pantallas: [
          { ruta: '/enlaces', texto: 'Enlaces cortos', icono: 'enlace', requiere: [p('ver:enlaces')] },
          { ruta: '/enlaces/paginas', texto: 'Páginas de enlaces', icono: 'enlace', requiere: [p('ver:enlaces')] },
        ],
      },
    ],
  },
  // Última a propósito: es la sección a la que se vuelve, no por la que se empieza.
  {
    titulo: 'Plataforma',
    icono: 'plataforma',
    entradas: [
      {
        ruta: 'sistemas',
        texto: 'Sistemas',
        prefijos: ['/sistemas'],
        pantallas: [
          sis('servicios', 'Servicios y SLO', 'servidor'),
          sis('despliegues', 'Despliegues', 'interruptor'),
          sis('base-de-datos', 'Base de datos', 'baseDeDatos'),
          sis('respaldos', 'Respaldos', 'nube'),
          {
            ruta: '/sistemas/proveedores',
            texto: 'Integraciones',
            icono: 'enlace',
            grupo: [sis('proveedores', 'Proveedores', 'paquete'), sis('outbox', 'Outbox por servicio', 'bandeja'), sis('webhooks', 'Webhooks', 'enlace')],
          },
          // Metadata real de endpoints y flujos (fuera del menú desde A1); en grupo para no pasar de ocho pestañas.
          {
            ruta: '/sistemas/operaciones',
            texto: 'Endpoints y flujos',
            icono: 'libro',
            grupo: [sis('operaciones', 'Operaciones del sistema', 'lista'), sis('flujos', 'Mapa de flujos', 'relacion')],
          },
          sis('bitacora', 'Registro del sistema', 'historial'),
        ],
      },
      // Sección propia desde GU-09 (2026-11-24): la abren los permisos de gobierno de personal, no el rol de Sistemas.
      {
        ruta: 'personal',
        texto: 'Personal y accesos',
        prefijos: ['/sistemas/usuarios-internos', '/sistemas/roles-internos', '/sistemas/permisos-internos', '/sistemas/accesos', '/sistemas/cuentas-de-servicio'],
        pantallas: [
          per('usuarios-internos', 'Usuarios internos', 'persona'),
          per('roles-internos', 'Roles internos', 'grupo'),
          per('permisos-internos', 'Permisos internos', 'llave'),
          per('accesos', 'Revisión de accesos', 'candado'), per('cuentas-de-servicio', 'Cuentas de servicio', 'llave'),
        ],
      },
      {
        ruta: 'configuracion',
        texto: 'Configuración',
        prefijos: ['/configuracion'],
        pantallas: [
          { ruta: '/configuracion/tarifario', texto: 'Tarifario', icono: 'etiqueta', requiere: [CONFIGURACION, p('TARIFARIO_PUBLICAR', 'AUDITORIA_LEER')] },
          { ruta: '/configuracion/parametros-financieros', texto: 'Parámetros financieros', icono: 'moneda', requiere: [CONFIGURACION, p('TARIFARIO_ADMINISTRAR')] },
          { ruta: '/configuracion/mensajeria', texto: 'Mensajería', icono: 'correo', requiere: [CONFIGURACION, p('AUDITORIA_LEER')] },
          { ruta: '/configuracion/reportes', texto: 'Reportes', icono: 'documento', requiere: [CONFIGURACION, p('AUDITORIA_LEER')] },
          sis('catalogos-operativos', 'Catálogos operativos', 'engranaje'),
          { ruta: '/acceso/recuperaciones', texto: 'Recuperaciones de acceso', icono: 'llave', requiere: [p('SEGURIDAD_ACCESO_RESTABLECER')] },
          { ruta: '/tablero/catalogo-de-datos', texto: 'Catálogo de datos', icono: 'baseDeDatos', requiere: [p('TABLERO_SISTEMAS_VER')] },
        ],
      },
    ],
  },
]
