package bo.aportaya.cumplimiento.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-55 · el pedido de dar por terminado el aviso cuando los numeros no cierran solos (R-SEG-21), con los del momento. */
public record CierreDelAviso(
        UUID id,
        int declarados,
        int afectados,
        int avisados,
        int sinAvisar,
        String motivo,
        UUID pedidoPor,
        OffsetDateTime pedidoEn) {

    /** Quien confirma tiene que estar viendo los mismos numeros que quien lo pidio. */
    public boolean siguenIgual(ConteoDeAvisos ahora) {
        return declarados == ahora.declarados()
                && afectados == ahora.afectados()
                && avisados == ahora.conAviso()
                && sinAvisar == ahora.sinEntregar()
                && ahora.sePuedePedirElCierre();
    }

    /** Falso para el de una vez anterior, si el incidente se reabrio con mas gente. */
    public boolean esDeEstosAfectados(ConteoDeAvisos ahora) {
        return declarados == ahora.declarados() && afectados == ahora.afectados();
    }
}
