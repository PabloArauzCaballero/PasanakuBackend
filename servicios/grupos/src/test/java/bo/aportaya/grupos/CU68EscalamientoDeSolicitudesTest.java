package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.EscalamientoDeSolicitudes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D7 (decisiones de Pablo, 2026-12-08) contra PostgreSQL real: la solicitud de ingreso sin respuesta a las 48 h escala
 * al backoffice, una sola vez, y aparece en la lista de escaladas hasta que alguien la resuelve. Los tres niveles del
 * contrato: correcto (49 h escala), limite (48 h exactas escala, 47 h 59 min no; segunda corrida no mueve la fecha),
 * invalido (resuelta no escala; plazo 0 se rechaza; el rol sin permiso lo para el controlador, no esta clase).
 */
class CU68EscalamientoDeSolicitudesTest extends BaseDeCU68 {

    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-10T12:00:00Z");

    private EscalamientoDeSolicitudes escalamiento() {
        return new EscalamientoDeSolicitudes(new Datos(dsl), Reloj.delSistema(), 48);
    }

    private List<UUID> escalar(OffsetDateTime ahora) {
        return transaccion.execute(e ->
                escalamiento().escalarHasta(ahora, new Traza(UUID.randomUUID().toString())));
    }

    private List<CU68AceptarIngreso.FilaDeBandeja> escaladas() {
        var ctx = ContextoSesion.de(
                fixtura.usuario(), "SOPORTE", new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                e -> new CU68AceptarIngreso(new Datos(dsl), new Outbox("grupos")).escaladas(200, ctx, "10.0.0.8"));
    }

    private UUID solicitud(UUID grupo, String estado, String haceCuanto) {
        UUID id = UUID.randomUUID();
        boolean resuelta = !"PENDIENTE".equals(estado);
        dslFixtura.execute(
                """
                INSERT INTO grupos.solicitud_ingreso
                    (id, grupo_id, usuario_id, cupos_solicitados, estado, fecha_solicitud, revisada_por, fecha_resolucion)
                VALUES (?, ?, ?, 1, ?, ?::timestamptz - ?::interval, ?, ?::timestamptz)
                """,
                id,
                grupo,
                fixtura.usuario(),
                estado,
                AHORA,
                haceCuanto,
                resuelta ? fixtura.usuario() : null,
                resuelta ? AHORA : null);
        return id;
    }

    private OffsetDateTime escaladaEn(UUID id) {
        return dslFixtura
                .fetchOne("SELECT escalada_en FROM grupos.solicitud_ingreso WHERE id = ?", id)
                .get(0, OffsetDateTime.class);
    }

    @Test
    @DisplayName(
            "Dado una solicitud de ingreso pendiente con 49 horas o con 48 horas exactas sin respuesta del organizador · Cuando corre el trabajo de escalamiento · Entonces la solicitud queda escalada con su fecha de escalamiento · Y una pendiente de 47 horas 59 minutos o una ya resuelta no escala")
    void escalaLasVencidas() {
        UUID g = fixtura.grupoConformado(3);
        UUID de49 = solicitud(g, "PENDIENTE", "49 hours");
        UUID de48 = solicitud(g, "PENDIENTE", "48 hours");
        UUID de47 = solicitud(g, "PENDIENTE", "47 hours 59 minutes");
        UUID aprobadaVieja = solicitud(g, "APROBADA", "100 hours");

        var escaladas = escalar(AHORA);

        assertThat(escaladas).contains(de49, de48).doesNotContain(de47, aprobadaVieja);
        assertThat(escaladaEn(de49)).isEqualTo(AHORA);
        assertThat(escaladaEn(de48)).isEqualTo(AHORA);
        assertThat(escaladaEn(de47)).isNull();
        assertThat(escaladaEn(aprobadaVieja)).isNull();
    }

    @Test
    @DisplayName(
            "Dado una solicitud ya escalada · Cuando el trabajo de escalamiento corre otra vez · Entonces no se escala de nuevo ni cambia su fecha de escalamiento · Y la que aún no cumplía el plazo escala cuando lo cumple")
    void segundaVueltaNoDuplica() {
        UUID g = fixtura.grupoConformado(3);
        UUID vencida = solicitud(g, "PENDIENTE", "50 hours");
        UUID casi = solicitud(g, "PENDIENTE", "47 hours");

        assertThat(escalar(AHORA)).contains(vencida).doesNotContain(casi);
        OffsetDateTime primera = escaladaEn(vencida);

        assertThat(escalar(AHORA.plusMinutes(30))).doesNotContain(vencida);
        assertThat(escaladaEn(vencida)).isEqualTo(primera);

        assertThat(escalar(AHORA.plusHours(1).plusMinutes(1))).contains(casi).doesNotContain(vencida);
        assertThat(escaladaEn(vencida)).isEqualTo(primera);
    }

    @Test
    @DisplayName(
            "Dado solicitudes pendientes escaladas y no escaladas · Cuando backoffice consulta las escaladas · Entonces ve solo las pendientes escaladas · Y una solicitud resuelta sale de la lista")
    void listaDeEscaladas() {
        UUID g = fixtura.grupoConformado(3);
        UUID escalada = solicitud(g, "PENDIENTE", "60 hours");
        UUID reciente = solicitud(g, "PENDIENTE", "1 hour");
        escalar(AHORA);

        Set<UUID> ids = escaladas().stream()
                .map(CU68AceptarIngreso.FilaDeBandeja::id)
                .collect(java.util.stream.Collectors.toSet());
        assertThat(ids).contains(escalada).doesNotContain(reciente);
        var fila = escaladas().stream()
                .filter(f -> f.id().equals(escalada))
                .findFirst()
                .orElseThrow();
        assertThat(fila.estado()).isEqualTo("PENDIENTE");
        assertThat(fila.escaladaEn()).isEqualTo(AHORA);

        dslFixtura.execute(
                "UPDATE grupos.solicitud_ingreso SET estado='RECHAZADA', revisada_por=?, fecha_resolucion=now() WHERE id=?",
                fixtura.usuario(),
                escalada);
        assertThat(escaladas().stream().map(CU68AceptarIngreso.FilaDeBandeja::id))
                .doesNotContain(escalada);
    }

    @Test
    @DisplayName(
            "Dado un plazo de escalamiento menor a una hora · Cuando se arma el caso de uso · Entonces se rechaza el armado")
    void plazoInvalido() {
        assertThatThrownBy(() -> new EscalamientoDeSolicitudes(new Datos(dsl), Reloj.delSistema(), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
