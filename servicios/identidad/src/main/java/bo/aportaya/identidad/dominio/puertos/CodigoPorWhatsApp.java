package bo.aportaya.identidad.dominio.puertos;

/**
 * La pasarela que manda por WhatsApp un codigo de un solo uso y lo comprueba (ADR-100). El codigo es suyo: identidad no
 * lo genera, no lo ve y no lo guarda. Ninguna falla se lee como verificado.
 */
public interface CodigoPorWhatsApp {

    /** Apagado: nadie llama a {@link #enviar} ni a {@link #comprobar}. */
    boolean habilitado();

    /** Un solo intento: reintentar un envio a ciegas manda dos codigos. */
    Envio enviar(String telefonoE164);

    Comprobacion comprobar(String telefonoE164, String codigo);

    /**
     * @param esperarSegundos solo con {@code ESPERAR}
     * @param vigenciaSegundos solo con {@code ENVIADO}; 0 si la pasarela no lo dice
     */
    record Envio(Estado estado, long esperarSegundos, long vigenciaSegundos) {
        public enum Estado {
            ENVIADO,
            SIN_WHATSAPP,
            ESPERAR,
            /** El pedido salio y la respuesta no llego a tiempo: el mensaje puede llegar igual. */
            INCIERTO,
            NO_DISPONIBLE
        }

        public static Envio enviado(long vigenciaSegundos) {
            return new Envio(Estado.ENVIADO, 0, vigenciaSegundos);
        }

        public static Envio sinWhatsApp() {
            return new Envio(Estado.SIN_WHATSAPP, 0, 0);
        }

        public static Envio esperar(long segundos) {
            return new Envio(Estado.ESPERAR, segundos, 0);
        }

        public static Envio incierto() {
            return new Envio(Estado.INCIERTO, 0, 0);
        }

        public static Envio noDisponible() {
            return new Envio(Estado.NO_DISPONIBLE, 0, 0);
        }
    }

    enum Comprobacion {
        CORRECTO,
        INCORRECTO,
        /** Vencido, usado, de otro numero, sin intentos o perdido en un reinicio de la pasarela. */
        YA_NO_SIRVE,
        NO_DISPONIBLE
    }
}
