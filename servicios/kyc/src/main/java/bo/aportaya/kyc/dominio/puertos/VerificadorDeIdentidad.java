package bo.aportaya.kyc.dominio.puertos;

import java.util.UUID;

/**
 * H3.S5.M1 · el puerto del proveedor automatico de verificacion de identidad.
 *
 * <p>Todavia no hay proveedor contratado: lo que se programa es el CONTRATO que el proveedor tendra que cumplir, y el
 * servicio se verifica contra dobles de ese contrato (regla 65). El adaptador por omision es
 * {@code VerificadorNoContratado}, que manda todo a la bandeja humana: sin proveedor el comportamiento es el de siempre,
 * nunca una aprobacion inventada.
 *
 * <p>El puerto recibe identificadores, no fotos ni numero de documento: el adaptador real pedira lo que necesite por el
 * almacen, con su propia bitacora de lectura (regla 90.2.7). Y NUNCA decide un rechazo: lo que no es claro lo mira una
 * persona (un rechazo automatico deja a alguien sin cuenta y sin explicacion).
 */
public interface VerificadorDeIdentidad {

    /**
     * @throws RuntimeException si el proveedor no contesta a tiempo o contesta algo ilegible: quien llama trata ese fallo
     *     como «a la bandeja», jamas como aprobacion
     */
    Veredicto verificar(SolicitudDeVerificacion solicitud);

    record SolicitudDeVerificacion(UUID verificacionId, UUID usuarioId) {}

    /** {@code referencia} es el identificador de la consulta en el proveedor (para auditarla), sin datos de personas. */
    record Veredicto(Resultado resultado, boolean esPep, String referencia) {

        public static Veredicto claro(String referencia) {
            return new Veredicto(Resultado.CLARO, false, referencia);
        }

        public static Veredicto dudoso(String referencia) {
            return new Veredicto(Resultado.DUDOSO, false, referencia);
        }

        public static Veredicto claroPeroPep(String referencia) {
            return new Veredicto(Resultado.CLARO, true, referencia);
        }

        /** No pudo asegurar que sea la misma persona, pero lo que encontro apunta a alguien expuesto politicamente. */
        public static Veredicto dudosoYQuizasPep(String referencia) {
            return new Veredicto(Resultado.DUDOSO, true, referencia);
        }
    }

    enum Resultado {
        /** Documento, selfie y prueba de vida coinciden sin reparos. */
        CLARO,
        /** Cualquier otra cosa: coincidencia baja, documento dudoso, prueba de vida fallida. */
        DUDOSO
    }
}
