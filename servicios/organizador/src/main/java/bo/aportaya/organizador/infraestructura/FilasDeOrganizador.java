package bo.aportaya.organizador.infraestructura;

import bo.aportaya.organizador.infraestructura.OrganizadorRepositorio.Organizador;
import bo.aportaya.organizador.infraestructura.OrganizadorRepositorio.Solicitud;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.Record;
import org.jooq.impl.DSL;

/** Columnas y mapeo de filas de {@code organizador} y {@code solicitud_organizador} para {@link OrganizadorRepositorio}. */
final class FilasDeOrganizador {

    private FilasDeOrganizador() {}

    static List<org.jooq.Field<?>> campos() {
        return List.of(
                DSL.field("id", UUID.class),
                DSL.field("usuario_id", UUID.class),
                DSL.field("estado", String.class),
                DSL.field("nivel", String.class),
                DSL.field("limite_grupos_simultaneos", Short.class),
                DSL.field("limite_monto_administrado", BigDecimal.class),
                DSL.field("moneda", String.class),
                DSL.field("grupos_activos", Short.class),
                DSL.field("monto_administrado_actual", BigDecimal.class),
                DSL.field("version", Integer.class));
    }

    static Solicitud aSolicitud(Record f) {
        return new Solicitud(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("estado", String.class),
                f.get("puntaje_reputacion_al_solicitar", BigDecimal.class));
    }

    static Organizador aOrganizador(Record f) {
        return new Organizador(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("estado", String.class),
                f.get("nivel", String.class),
                f.get("limite_grupos_simultaneos", Short.class),
                f.get("limite_monto_administrado", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("grupos_activos", Short.class),
                f.get("monto_administrado_actual", BigDecimal.class),
                f.get("version", Integer.class));
    }
}
