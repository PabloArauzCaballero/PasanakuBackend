package bo.aportaya.entregas.dominio;

/**
 * CU-18 · el rechazo que un operador revisa: por que fue y sobre que datos. Sin quien lo decidio, y sin nada que parezca un numero de
 * cuenta o de documento.
 *
 * @param entidad nula, como {@code tipo} y {@code moneda}, en las decisiones anteriores a guardar esos datos
 */
public record RechazoPrevio(String motivo, String entidad, String tipo, String moneda) {}
