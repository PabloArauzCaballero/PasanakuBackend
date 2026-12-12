package bo.aportaya.garantia.dominio.puertos;

import java.math.BigDecimal;
import java.util.List;

/**
 * El registro central de parametros financieros, tal como lo afirma {@code tarifas} (F3.S8.M2, regla 98.1: garantia
 * no lo lee de un {@code .yml} ni de su base). Contrato que garantia consume: {@code GET
 * /tarifas/parametros/{codigo}/vigente}.
 *
 * <p>FALLA CERRADO: un parametro sin cargar, un registro que no responde o un circuito abierto es
 * {@link ParametroSinCargar} con el codigo que falta. Nunca se devuelve un valor por defecto: es dinero de personas.
 */
public interface RegistroDeParametros {

    /** Una version vigente: el nivel solo si el parametro es por nivel; la moneda solo si es un monto. */
    record Vigente(String nivel, BigDecimal valor, String moneda) {}

    /** Las versiones vigentes del parametro (al menos una) o {@link ParametroSinCargar}. */
    List<Vigente> vigentes(String codigo);

    /** El registro no tiene el parametro (o no se pudo preguntar): la operacion que lo usa no avanza. */
    class ParametroSinCargar extends bo.aportaya.plataforma.dominio.ErrorDeDominio {
        private static final long serialVersionUID = 1L;

        private final String codigo;

        public ParametroSinCargar(String codigo, String motivo) {
            super("El parametro financiero " + codigo + " no esta disponible en el registro central: " + motivo
                    + ". Cargalo y aprobalo en el backoffice (Parametros financieros).");
            this.codigo = codigo;
        }

        public String codigo() {
            return codigo;
        }
    }
}
