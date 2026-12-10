package bo.aportaya.entregas.dominio.puertos;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.time.Duration;

/**
 * La ventana de enfriamiento de una cuenta destino recien verificada (regla 91.3.3, R-BIL-09), tal como la afirma el
 * REGISTRO central de parametros de {@code tarifas} (F3.S8.M2): entregas no la lee de un {@code .yml}.
 *
 * <p>FALLA CERRADO: sin parametro cargado, con el registro caido, con el circuito abierto o con un valor que no es
 * positivo, {@link #vigente()} lanza {@link ParametroSinCargar} con el codigo que falta. Nunca un valor por defecto:
 * sin enfriamiento, verificar y cobrar en el mismo minuto vuelve a ser posible (regla 90.3.4).
 */
@FunctionalInterface
public interface EnfriamientoDeCuentas {

    /** El codigo del catalogo de parametros financieros que fija esta ventana (unidad DIAS, admite fraccion). */
    String CODIGO = "ENFRIAMIENTO_DE_CUENTA_DESTINO";

    /** La ventana vigente, siempre positiva, o {@link ParametroSinCargar}. */
    Duration vigente();

    /** Una ventana fija: la usan las pruebas, con el valor declarado SINTETICO. */
    static EnfriamientoDeCuentas fijo(Duration ventana) {
        return () -> ventana;
    }

    /** El parametro no esta disponible: la operacion que lo usa no avanza. */
    class ParametroSinCargar extends ErrorDeDominio {
        private static final long serialVersionUID = 1L;

        public ParametroSinCargar(String motivo) {
            super("El parametro financiero " + CODIGO + " no esta disponible en el registro central: " + motivo
                    + ". Cargalo y aprobalo en el backoffice (Parametros financieros).");
        }
    }
}
