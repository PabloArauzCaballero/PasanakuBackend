package bo.aportaya.plataforma.dominio;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Puerto: quien manda la plata afuera, para retiros y entregas (condicion 175). Todo adaptador hereda
 * {@code ContratoDelBancoPagador}.
 *
 * <p>Reglas de quien lo usa: guarda y confirma la salida ANTES de {@link #pedir}, y lo llama fuera de toda transaccion. Sin
 * respuesta, el resultado es desconocido: se consulta o se repite con la MISMA clave, y nunca se abre otro pedido. Una clave
 * nueva solo despues de una {@link Estado#RECHAZADA}. Un aviso del banco no cambia nada por si mismo: hace consultar.
 *
 * <p>No contestar y contestar algo que no se puede creer (otra firma, otra referencia) salen como {@link ErrorDeNegocio}. Nunca
 * como un rechazo.
 */
public interface BancoPagador {

    /** Con la misma clave, el banco hace una sola operacion: la primera. */
    void pedir(Salida salida);

    /** Lo que el banco sabe de esa clave, o vacio si no la conoce. */
    Optional<Respuesta> consultar(UUID clave);

    /** {@code destino} es el id de la cuenta verificada: su numero lo resuelve el adaptador y no pasa por aca. */
    record Salida(UUID clave, Dinero importe, UUID destino) {
        public Salida {
            Objects.requireNonNull(clave, "clave");
            Objects.requireNonNull(importe, "importe");
            Objects.requireNonNull(destino, "destino");
        }
    }

    /**
     * Quien consulta compara clave, importe y moneda con lo que pidio: si no coinciden, no se le cree. Una PAGADA despues de una
     * RECHAZADA, o al reves, es una contradiccion: no cambia el estado y la ve una persona.
     *
     * @param motivo solo con RECHAZADA.
     * @param pagadaEn solo con PAGADA.
     */
    record Respuesta(
            UUID clave,
            String referenciaDelBanco,
            Dinero importe,
            Estado estado,
            Optional<MotivoDeRechazo> motivo,
            Optional<OffsetDateTime> pagadaEn) {
        public Respuesta {
            Objects.requireNonNull(clave, "clave");
            Objects.requireNonNull(importe, "importe");
            if ((estado == Estado.RECHAZADA) != motivo.isPresent()
                    || (estado == Estado.PAGADA) != pagadaEn.isPresent()) {
                throw new IllegalArgumentException("El estado del banco no trae lo que le corresponde");
            }
        }

        public boolean esDe(Salida salida) {
            return clave.equals(salida.clave()) && importe.equals(salida.importe());
        }
    }

    enum Estado {
        EN_CURSO,
        PAGADA,
        RECHAZADA
    }

    enum MotivoDeRechazo {
        /** Cuenta cerrada, inexistente o que no recibe: repetir no sirve. */
        DESTINO_NO_RECIBE,
        /** El banco no pudo ahora: se puede volver a intentar, con clave nueva. */
        TRANSITORIO,
        /**
         * El banco no lo explico. Hoy los retiros la aplican solos, como a cualquier rechazo: se libera lo retenido y se puede pedir de
         * nuevo. Con un banco real la tiene que decidir una persona: falta hacerlo antes de contratarlo.
         */
        SIN_EXPLICAR
    }
}
