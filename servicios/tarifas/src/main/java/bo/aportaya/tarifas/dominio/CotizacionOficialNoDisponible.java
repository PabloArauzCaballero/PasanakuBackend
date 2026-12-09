package bo.aportaya.tarifas.dominio;

/**
 * La cotizacion oficial no se pudo obtener o no se pudo leer (D29): la pagina no respondio, respondio algo que no es lo
 * esperado o trae un valor que no cumple el contrato. Nunca se completa con un valor inventado: quien la recibe deja
 * constancia y alerta, y la ultima cotizacion buena sigue valiendo hasta que venza (regla 97.5.4).
 *
 * <p>El mensaje nombra la causa y nunca trae el cuerpo de la pagina.
 */
public class CotizacionOficialNoDisponible extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public CotizacionOficialNoDisponible(String motivo) {
        super(motivo);
    }

    public CotizacionOficialNoDisponible(String motivo, Throwable causa) {
        super(motivo, causa);
    }
}
