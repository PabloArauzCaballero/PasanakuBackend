import type { NombreDeIcono } from '@aportaya/ui/icono/icono'
import { ENTRADAS_DE_CUMPLIMIENTO } from '../rutas/cumplimiento/compartido/navegacion'
import type { Entrada, Pantalla, Requisito } from './menu'

// La entrada «Cumplimiento» del menú lateral (`menu.ts`), aparte para que el árbol entero no pase del tope de 200 líneas
// del verificador. Misma regla que el resto: la cadena copiada de `cumplimiento.routes.ts`; `menu-y-guardias.spec.ts` la vigila.
const CUMPLIMIENTO: Requisito = { permisos: ['ver:cumplimiento'] }
/** `requiereAlguno` de cumplimiento: el código vale como permiso o como rol. */
const pr = (...codigos: string[]): Requisito => ({ permisos: codigos, roles: codigos })
/** Cumplimiento comparte la lista de requisitos de cada pestaña con sus guardias. */
const cum = (ruta: string, texto: string, icono: NombreDeIcono): Pantalla => ({ ruta: `/cumplimiento/${ruta}`, texto, icono, requiere: [CUMPLIMIENTO, pr(...(ENTRADAS_DE_CUMPLIMIENTO.find((e) => e.ruta === `/cumplimiento/${ruta}`)?.codigos ?? []))] })

export const ENTRADA_DE_CUMPLIMIENTO: Entrada = {
  ruta: 'cumplimiento',
  texto: 'Cumplimiento',
  prefijos: ['/cumplimiento', '/acceso/recuperaciones-asistidas'],
  pantallas: [
    {
      // P-25 (B-59): la cuenta destino la decide el mismo permiso que la cola de identidad; se agrupa para no pasar
      // de ocho pestañas (A1, 2026-10-26).
      ruta: '/cumplimiento/verificaciones',
      texto: 'Verificaciones',
      icono: 'verificado',
      grupo: [cum('verificaciones', 'Verificación de identidad', 'verificado'), cum('cuentas-destino', 'Cuentas destino', 'banco'), cum('coincidencias', 'Coincidencias de negocios', 'escudo'), cum('negocios', 'Negocios', 'banco')],
    },
    {
      ruta: '/cumplimiento/alertas',
      texto: 'Alertas y coincidencias',
      icono: 'alerta',
      grupo: [cum('alertas', 'Alertas de monitoreo', 'alerta'), cum('cribados', 'Coincidencias con listas', 'persona')],
    },
    cum('casos', 'Casos de investigación', 'carpeta'),
    {
      // P-12: los descargos se agrupan con los bloqueos (dos decisiones con consecuencias sobre personas) para no pasar
      // de ocho pestañas; los casos quedan sueltos porque su ficha tiene migas propias (menu.spec).
      ruta: '/cumplimiento/bloqueos',
      texto: 'Bloqueos y descargos',
      icono: 'candado',
      grupo: [cum('bloqueos', 'Bloqueos de autoridad', 'candado'), cum('descargos', 'Descargos por resolver', 'balanza'), cum('apelaciones', 'Apelaciones por resolver', 'balanza'), cum('descargos/sin-aviso', 'Expedientes sin aviso', 'campana'), cum('descargos/anulaciones', 'Anulaciones por confirmar', 'balanza'), cum('devoluciones', 'Devoluciones en revisión', 'candado')],
    },
    {
      ruta: '/cumplimiento/uif/reportes',
      texto: 'Reportes y formularios',
      icono: 'enviar',
      grupo: [cum('uif/reportes', 'Reportes a la UIF', 'enviar'), cum('uif/operaciones', 'Formularios de operaciones', 'documento')],
    },
    cum('uif/requerimientos', 'Requerimientos de autoridad', 'balanza'),
    cum('actas', 'Actas de comité', 'documento'),
    {
      ruta: '/cumplimiento/riesgos/eventos',
      texto: 'Riesgo y seguridad',
      icono: 'escudo',
      grupo: [
        cum('riesgos/eventos', 'Eventos de riesgo operativo', 'advertencia'),
        cum('continuidad', 'Pruebas de continuidad', 'actividad'),
        cum('seguridad/incidentes', 'Incidentes de seguridad', 'candado'),
        cum('participantes', 'Participantes', 'persona'),
        cum('participantes/sin-aviso', 'Medidas sin aviso', 'campana'),
        // E17: la verifica soporte, que no tiene Configuración; va junto a la búsqueda de personas.
        { ruta: '/acceso/recuperaciones-asistidas', texto: 'Recuperar cuentas de personas', icono: 'llave', requiere: [{ permisos: ['RECUPERACION_PERSONA_VERIFICAR', 'RECUPERACION_PERSONA_APROBAR'] }] },
        // CU-07: acá, junto a las personas, para no pasar de ocho pestañas.
        cum('derechos', 'Derechos sobre datos', 'escudo'),
      ],
    },
  ],
}
