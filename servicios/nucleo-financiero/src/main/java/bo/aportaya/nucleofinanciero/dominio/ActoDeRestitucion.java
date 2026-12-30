package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** CU-245 · un paso para cerrar una restitucion: quien lo pidio, con que constancia, quien lo resolvio y su asiento. */
public record ActoDeRestitucion(
        UUID id,
        UUID reversoId,
        Tipo tipo,
        Dinero monto,
        String motivo,
        String comprobante,
        Optional<LocalDate> recibidoEn,
        Optional<Integer> toleranciaDias,
        Optional<UUID> corrigeId,
        Estado estado,
        UUID solicitadoPor,
        OffsetDateTime solicitadoEn,
        Optional<UUID> resueltoPor,
        Optional<OffsetDateTime> resueltoEn,
        Optional<String> motivoRechazo,
        Optional<UUID> asientoId,
        List<Cuota> cuotas) {

    public enum Tipo {
        RECUPERADA,
        ACUERDO,
        PAGO,
        ASUMIDA,
        CORRECCION;

        /** Volvio plata: lleva la fecha en que se recibio. */
        public boolean esCobro() {
            return this == RECUPERADA || this == PAGO;
        }

        /** Los pasos con los que se le cobra a alguien: dar por perdido o corregir no le cobran a nadie. */
        public boolean cobra() {
            return esCobro() || this == ACUERDO;
        }
    }

    public enum Estado {
        SOLICITADO,
        AUTORIZADO,
        RECHAZADO
    }

    public record Cuota(LocalDate venceEn, BigDecimal monto) {}

    public boolean pendiente() {
        return estado == Estado.SOLICITADO;
    }
}
