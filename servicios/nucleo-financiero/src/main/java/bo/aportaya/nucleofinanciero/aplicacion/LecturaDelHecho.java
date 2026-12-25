package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;

/** Lo que se lee del evento antes de asentarlo, para saber que bloquear. Lo ilegible se rechaza (AP-CU24-07). */
final class LecturaDelHecho {

    private LecturaDelHecho() {}

    static UUID origen(EventoRecibido evento) {
        try {
            return UUID.fromString(
                    evento.carga().path("asiento").path("origenId").asText());
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El evento no dice de que hecho es.");
        }
    }

    /** Vacio en los eventos anteriores al campo. */
    static Optional<UUID> grupo(EventoRecibido evento) {
        var grupo = evento.carga().path("grupoId");
        try {
            return grupo.isTextual() ? Optional.of(UUID.fromString(grupo.asText())) : Optional.empty();
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El evento no trae un grupo valido.");
        }
    }

    static Moneda moneda(EventoRecibido evento) {
        try {
            return Moneda.valueOf(evento.carga()
                    .path("asiento")
                    .path("partidas")
                    .path(0)
                    .path("moneda")
                    .asText());
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El evento no trae una moneda valida.");
        }
    }

    /** Sin el campo es el primero: es de antes de que una entrega pudiera pagarse otra vez, o de un hecho que ocurre una vez. */
    static int numeroDePago(EventoRecibido evento) {
        var numero = evento.carga().path("numeroDePago");
        if (numero.isMissingNode()) {
            return 1;
        }
        if (!numero.canConvertToInt() || !numero.isIntegralNumber() || numero.intValue() < 1) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El evento no trae un numero de pago valido.");
        }
        return numero.intValue();
    }
}
