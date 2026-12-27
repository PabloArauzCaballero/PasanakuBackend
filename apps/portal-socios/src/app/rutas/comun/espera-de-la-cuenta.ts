/** ¿La cuenta del negocio cambió hace poco y todavía no recibe retiros? Con la fecha ya pasada, no hay nada que esperar. */
export const cuentaEnEspera = (c: { bloqueadoHasta?: string | null }, ahora = Date.now()): boolean => !!c.bloqueadoHasta && Date.parse(c.bloqueadoHasta) > ahora
