/**
 * Conteos (reseñas, ventas, sugerencias) con el separador de miles del país (es-BO): «123.456.789». NO es dinero:
 * los importes van con `ap-monto` (`@aportaya/tokens/dinero`). Vive en un `formatear*` porque es el único lugar donde
 * `verificar_frontend.py` admite `Intl.NumberFormat`.
 */
const CONTEO = new Intl.NumberFormat('es-BO', { maximumFractionDigits: 0 })
export const formatearConteo = (n: number): string => CONTEO.format(n)
