package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Un retiro sin terminar, como lo ve Tesoreria: sin cuenta ni destino, y sin nombres de personas. */
public record RetiroPendiente(
        UUID ordenId,
        boolean deNegocio,
        String estado,
        Dinero neto,
        OffsetDateTime solicitadoEn,
        Optional<OffsetDateTime> noAntesDe,
        Optional<UUID> propuestaPor,
        boolean liberado,
        Optional<String> nombreDelNegocio) {

    /** Que le falta para salir solo: el de un negocio pedido antes de encender el despacho necesita dos firmas. */
    public enum Liberacion {
        NO_HACE_FALTA,
        FALTA_PROPONER,
        PROPUESTA,
        LIBERADA
    }

    public boolean liberacionPropuesta() {
        return propuestaPor.isPresent();
    }

    /** @param salenDesde desde cuando los de negocio salen solos; vacio: ninguno sale sin liberarlo. */
    public Liberacion liberacion(Optional<OffsetDateTime> salenDesde) {
        if (liberado) {
            return Liberacion.LIBERADA;
        }
        boolean saleSolo = !deNegocio
                || !"AUTORIZADA".equals(estado)
                || salenDesde.filter(d -> !solicitadoEn.isBefore(d)).isPresent();
        if (saleSolo) {
            return Liberacion.NO_HACE_FALTA;
        }
        return liberacionPropuesta() ? Liberacion.PROPUESTA : Liberacion.FALTA_PROPONER;
    }

    /** Desde donde seguir la lista. */
    public record Cursor(OffsetDateTime solicitadoEn, UUID ordenId) {}
}
