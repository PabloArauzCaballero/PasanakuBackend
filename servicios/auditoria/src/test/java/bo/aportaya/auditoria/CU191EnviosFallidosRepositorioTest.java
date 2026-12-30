package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU191ListarEnviosFallidos;
import bo.aportaya.auditoria.dominio.EnvioFallido;
import bo.aportaya.auditoria.infraestructura.EnviosFallidosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-191 · los envios que no salieron, leidos con {@code svc_auditoria} y PostgreSQL real. Datos sinteticos. */
class CU191EnviosFallidosRepositorioTest extends BaseDeAuditoria {

    private static final OffsetDateTime VIEJO = OffsetDateTime.parse("2001-01-01T00:00:00Z");

    private final CU191ListarEnviosFallidos envios =
            new CU191ListarEnviosFallidos(new Datos(dsl), new EnviosFallidosRepositorio());

    private static final ContextoSesion QUIEN = ContextoSesion.de(OPERADOR, "ADMIN_PLATAFORMA", new Traza("prueba"));

    /** {@code dsl} de la base ya entra como {@code svc_auditoria}; los datos los pone el dueño. */
    private static <T> T comoServicio(Supplier<T> hacer) {
        return transaccion.execute(t -> hacer.get());
    }

    private static UUID envio(String esquema, String estado, String error, int minuto) {
        UUID id = UUID.randomUUID();
        dslFixtura
                .insertInto(org.jooq.impl.DSL.table(org.jooq.impl.DSL.name(esquema, "evento_dominio")))
                .columns(
                        org.jooq.impl.DSL.field("id"),
                        org.jooq.impl.DSL.field("tipo"),
                        org.jooq.impl.DSL.field("agregado"),
                        org.jooq.impl.DSL.field("agregado_id"),
                        org.jooq.impl.DSL.field("payload", org.jooq.JSONB.class),
                        org.jooq.impl.DSL.field("correlation_id"),
                        org.jooq.impl.DSL.field("ocurrido_en"),
                        org.jooq.impl.DSL.field("estado"),
                        org.jooq.impl.DSL.field("ultimo_error"))
                .values(
                        id,
                        "prueba.envio",
                        "prueba",
                        UUID.randomUUID(),
                        org.jooq.JSONB.valueOf("{\"dato\":\"reservado\"}"),
                        UUID.randomUUID(),
                        VIEJO.plusMinutes(minuto),
                        estado,
                        error)
                .execute();
        return id;
    }

    @Test
    @DisplayName(
            "cuadre · lista los fallidos de varios servicios en orden, por páginas, sin lo ya publicado ni el error crudo")
    void listaPorPaginas() {
        UUID primero = envio("aportes", "FALLIDO", "Topic x not present in metadata for juan@ejemplo.test", 1);
        UUID segundo = envio("erp", "PENDIENTE", "algo raro", 2);
        envio("erp", "PUBLICADO", "se recupero", 3);
        envio("entregas", "PENDIENTE", null, 4);

        var una = comoServicio(
                () -> envios.pagina(VIEJO, new UUID(0, 0), 1, QUIEN).envios());
        var otra = comoServicio(
                () -> envios.pagina(una.get(0).ocurridoEn(), una.get(0).eventoId(), 1, QUIEN)
                        .envios());

        assertThat(una).extracting(EnvioFallido::eventoId).containsExactly(primero);
        assertThat(una.get(0).agotado()).isTrue();
        assertThat(una.get(0).motivo()).doesNotContain("juan").startsWith("La cola de mensajes no respondió");
        assertThat(otra).extracting(EnvioFallido::eventoId).containsExactly(segundo);
    }

    @Test
    @DisplayName("rechaza que el servicio lea el contenido de un aviso ajeno (CU-191)")
    void sinContenido() {
        assertThatThrownBy(() -> comoServicio(() -> dsl.fetch("SELECT payload FROM aportes.evento_dominio LIMIT 1")))
                .hasMessageContaining("permission denied");
    }

    @Test
    @DisplayName("cuadre · la lista de servicios coincide con los outbox de la base")
    void todosLosOutbox() {
        List<String> enLaBase = dslFixtura
                .fetch(
                        "SELECT table_schema FROM information_schema.tables WHERE table_name = 'evento_dominio' ORDER BY 1")
                .getValues(0, String.class);

        assertThat(EnviosFallidosRepositorio.ESQUEMAS).containsExactlyElementsOf(enLaBase);
    }
}
