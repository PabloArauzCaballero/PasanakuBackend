package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-245 · un reverso autorizado que no movio plata, y cuanto falta segun sus actos autorizados. */
public record Restitucion(
        UUID reversoId,
        UUID transaccionOriginalId,
        String tipoDeTransaccion,
        String tipoDeReverso,
        String motivo,
        Dinero monto,
        Dinero falta,
        OffsetDateTime desde,
        boolean acuerdoAlDia) {

    public boolean cerrada() {
        return falta.esCero();
    }
}
