import type { Entrada, Requisito } from './menu'

// Las entradas «Contabilidad» y «Publicidad» del menú lateral (`menu.ts`), aparte para que el árbol entero no pase del tope de
// 200 líneas. Misma regla que el resto: la cadena copiada de sus rutas; `menu-y-guardias.spec.ts` la vigila.
const p = (...permisos: string[]): Requisito => ({ permisos })
const CONTABILIDAD = p('ver:contabilidad')
const PUBLICIDAD = p('ver:publicidad')

export const ENTRADA_DE_CONTABILIDAD: Entrada = {
  ruta: 'contabilidad',
  texto: 'Contabilidad',
  prefijos: ['/contabilidad'],
  pantallas: [
    { ruta: '/contabilidad', texto: 'Períodos contables', icono: 'calendario', requiere: [CONTABILIDAD] },
    { ruta: '/contabilidad/asientos', texto: 'Libro de asientos', icono: 'libro', requiere: [CONTABILIDAD, p('CONTABILIDAD_LIBRO_LEER')] },
    { ruta: '/contabilidad/control', texto: 'Control del libro', icono: 'balanza', grupo: [
        { ruta: '/contabilidad/control', texto: 'Control de asientos', icono: 'balanza', requiere: [CONTABILIDAD, p('CONTABILIDAD_LIBRO_LEER')] },
        { ruta: '/contabilidad/diferencias', texto: 'Diferencias del libro', icono: 'advertencia', requiere: [CONTABILIDAD, p('AUDITORIA_LEER')] },] },
    { ruta: '/contabilidad/devoluciones', texto: 'Devoluciones', icono: 'deshacer', grupo: [ // Lo que se devolvió, y lo que no se pudo; agrupadas: máx. ocho pestañas.
        { ruta: '/contabilidad/devoluciones', texto: 'Reversos y reembolsos', icono: 'deshacer', requiere: [CONTABILIDAD, p('CONTABILIDAD_LIBRO_LEER')] },
        { ruta: '/contabilidad/restituciones', texto: 'Restituciones', icono: 'balanza', requiere: [CONTABILIDAD, p('TESORERIA_OPERAR', 'CONTABILIDAD_LIBRO_LEER', 'RESTITUCION_ASUMIR')] },
        { ruta: '/contabilidad/anulacion-de-facturas', texto: 'Anular facturas', icono: 'recibo', requiere: [CONTABILIDAD, p('FACTURA_ANULACION_PEDIR', 'FACTURA_ANULACION_APROBAR')] }] },
    { ruta: '/contabilidad/presupuesto', texto: 'Presupuesto', icono: 'grafico', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_PRESUPUESTO')] },
    { ruta: '/contabilidad/compras', texto: 'Compras y gastos', icono: 'recibo', grupo: [
        { ruta: '/contabilidad/compras', texto: 'Compras y cuentas por pagar', icono: 'recibo', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR', 'CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE')] },
        { ruta: '/contabilidad/rendiciones', texto: 'Rendición de gastos', icono: 'moneda', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_RENDIR_GASTOS', 'CONTABILIDAD_ERP_APROBAR_GASTOS', 'CONTABILIDAD_ERP_REPORTES')] },
        { ruta: '/contabilidad/contratos', texto: 'Contratos', icono: 'calendario', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_CONTRATOS', 'CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_REPORTES')] },] },
    { ruta: '/contabilidad/cobros', texto: 'Cobros y banco', icono: 'moneda', grupo: [
        { ruta: '/contabilidad/cobros', texto: 'Cuentas por cobrar', icono: 'moneda', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_COBRAR')] },
        { ruta: '/contabilidad/banco', texto: 'Cruce con el banco', icono: 'banco', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_EXTRACTO', 'CONTABILIDAD_ERP_REPORTES')] },
        { ruta: '/contabilidad/flujo-de-caja', texto: 'Flujo de caja', icono: 'grafico', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_REPORTES')] },] },
    { ruta: '/contabilidad/estados', texto: 'Estados y libros', icono: 'balanza', grupo: [
        { ruta: '/contabilidad/estados', texto: 'Estados financieros', icono: 'balanza', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_REPORTES')] },
        { ruta: '/contabilidad/libros', texto: 'Compras y ventas', icono: 'libro', requiere: [CONTABILIDAD, p('CONTABILIDAD_ERP_REPORTES')] },] },
  ],
}

export const ENTRADA_DE_PUBLICIDAD: Entrada = {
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
}
