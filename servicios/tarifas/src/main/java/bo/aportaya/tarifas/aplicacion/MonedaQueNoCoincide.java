package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;

/**
 * Un campo {@code moneda} opcional de la entrada que contradice la moneda que el caso de uso ya conoce por su fuente
 * real: la {@code moneda_base} del tarifario base (CU-34) o la del consolidado del mes (CU-35).
 *
 * <p>Es un error del formulario, no una regla del caso de uso: sale como {@code 400 AP-VAL-01} con el error en el
 * campo, el mismo sobre que usa la plataforma para un campo que no cumple el contrato (lo traduce
 * {@code web.ValidacionDeMoneda}). El caso de uso lo lanza ANTES de escribir nada.
 *
 * <p>El mensaje nombra solo codigos ISO-4217: nada de importes ni de personas.
 */
public class MonedaQueNoCoincide extends ErrorDeDominio {

    private static final long serialVersionUID = 1L;

    private final String campo;

    public MonedaQueNoCoincide(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String campo() {
        return campo;
    }
}
