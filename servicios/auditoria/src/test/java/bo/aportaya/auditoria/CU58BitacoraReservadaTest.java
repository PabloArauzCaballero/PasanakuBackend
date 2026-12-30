package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.CU58EjecutarReporte;
import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.ConsultarHistorialDeReportes;
import bo.aportaya.auditoria.infraestructura.HistorialDeReportesRepositorio;
import bo.aportaya.auditoria.web.generado.modelo.EventoBitacora;
import bo.aportaya.plataforma.datos.Datos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-AUD-18 · lo reservado de la bitacora, con PostgreSQL real: quien no tiene el permiso no lo ve ni lo puede contar. */
class CU58BitacoraReservadaTest extends BaseDeAuditoria {

    private final OffsetDateTime desde = OffsetDateTime.now().minusMinutes(1);
    private final UUID actor = UUID.randomUUID();
    private ConsultarBitacora bitacora;

    @BeforeEach
    void preparar() {
        bitacora = FixturaDeCatalogosOperativos.bitacora(dsl);
        fixtura.usuarioConId(actor);
    }

    private UUID anotar(String entidad, String motivo, boolean reservada) {
        return (UUID) dslFixtura.fetchValue(
                """
                INSERT INTO comun.bitacora_evento
                    (entidad, entidad_id, accion, actor_usuario_id, origen, correlation_id, motivo, reservada, fecha_hora)
                VALUES (?, gen_random_uuid(), 'ACCESO_DATOS', ?, 'PANEL_ADMIN', gen_random_uuid(), ?, ?, clock_timestamp())
                RETURNING id
                """,
                entidad,
                actor,
                motivo,
                reservada);
    }

    /** Todas las de este actor, de a dos por pagina. */
    private List<UUID> leidas(String entidad, boolean veReservado) {
        var ids = new ArrayList<UUID>();
        OffsetDateTime antesDe = null;
        UUID antesDeId = null;
        do {
            var a = antesDe;
            var b = antesDeId;
            var p = transaccion.execute(s ->
                    bitacora.listar(entidad, null, actor, desde, null, 2, a, b, contexto(), "10.0.0.8", veReservado));
            assertThat(p.getTotalAproximado()).isEqualTo(p.getItems().size());
            p.getItems().stream().map(EventoBitacora::getId).forEach(ids::add);
            antesDe = p.getProximoAntesDe();
            antesDeId = p.getProximoAntesDeId();
        } while (antesDeId != null);
        return ids;
    }

    private boolean seEncuentra(UUID id, boolean veReservado) {
        return transaccion
                .execute(s -> bitacora.buscarPorId(id, contexto(), "10.0.0.8", veReservado))
                .isPresent();
    }

    @Test
    @DisplayName("rechaza mostrar lo reservado a quien no tiene el permiso: ni en la lista, ni filtrando, ni por id")
    void sinElPermiso() {
        UUID primera = anotar("documento", "comun", false);
        UUID marcada = anotar("documento", "marcada", true);
        UUID segunda = anotar("documento", "comun", false);
        UUID deAntes = anotar("cribado_contraparte", "sin la marca, escrita antes de que existiera", false);
        UUID deAntesDeOtroServicio = anotar("cuenta_billetera", "Cumplimiento elevo la debida diligencia", false);

        assertThat(leidas(null, false)).as("sin huecos entre paginas").containsExactly(segunda, primera);
        assertThat(leidas("documento", false)).containsExactly(segunda, primera);
        assertThat(leidas("cribado_contraparte", false)).isEmpty();
        assertThat(leidas("cuenta_billetera", false)).isEmpty();
        for (UUID id : List.of(marcada, deAntes, deAntesDeOtroServicio)) {
            assertThat(seEncuentra(id, false)).isFalse();
            assertThat(seEncuentra(id, true)).isTrue();
        }
        // Con el permiso se ven, menos los controles sobre personas al filtrar por quien los hizo: seria decir quien
        // fue.
        assertThat(leidas(null, true)).containsExactly(deAntesDeOtroServicio, segunda, marcada, primera);
    }

    @Test
    @DisplayName(
            "rechaza por privacidad: sin el permiso no viajan el numero de secuencia ni los hash de la cadena, que dejarian contar lo que falta")
    void sinHuecosQueContar() {
        UUID id = anotar("documento", "comun", false);
        var sin = transaccion
                .execute(s -> bitacora.buscarPorId(id, contexto(), "10.0.0.8", false))
                .orElseThrow();
        assertThat(sin.getSecuencia()).isNull();
        assertThat(sin.getHashAnterior()).isNull();
        assertThat(sin.getHashRegistro()).isNull();

        var con = transaccion
                .execute(s -> bitacora.buscarPorId(id, contexto(), "10.0.0.8", true))
                .orElseThrow();
        assertThat(con.getSecuencia()).isPositive();
        assertThat(con.getHashAnterior()).isNotBlank();
        assertThat(con.getHashRegistro()).isNotBlank();
    }

    @Test
    @DisplayName(
            "rechaza por privacidad: el historial de reportes no muestra las corridas de uno reservado a quien no tiene su permiso")
    void corridasDeReportesReservados() {
        String permiso = "CUMPLIMIENTO_REPORTAR";
        UUID definicion =
                reportes.definicionDeReporte("reservado " + UUID.randomUUID(), permiso, false, "SELECT 1", "[]");
        UUID corrida = transaccion
                .execute(t -> reportesCU.ejecutar(
                        new CU58EjecutarReporte.EntradaReporte(
                                definicion, Map.of(), Optional.empty(), Optional.empty(), Set.of(permiso)),
                        contexto()))
                .ejecucionId();
        var historial = new ConsultarHistorialDeReportes(new Datos(dsl), new HistorialDeReportesRepositorio());

        for (var permisos : List.of(Set.of("REPORTE_HISTORICO_PAGOS"), Set.of(permiso))) {
            var ultima = transaccion
                    .execute(t -> historial.ejecuciones(
                            List.of(), Optional.empty(), Optional.empty(), 1, contexto(), permisos))
                    .items();
            assertThat(ultima.stream().anyMatch(e -> e.ejecucionId().equals(corrida)))
                    .isEqualTo(permisos.contains(permiso));
        }
    }

    @Test
    @DisplayName(
            "cuadre R-AUD-18: lo que escribe el servicio de cumplimiento nace reservado aunque no lo diga; lo de otro, no")
    void naceReservada() {
        for (String servicio : new String[] {"svc_cumplimiento", "svc_nucleo_financiero"}) {
            UUID id = UUID.randomUUID();
            transaccionDelDueno.executeWithoutResult(t -> {
                dslFixtura.execute("SELECT set_config('role', ?, true)", servicio);
                dslFixtura.execute(
                        """
                        INSERT INTO comun.bitacora_evento
                            (id, entidad, entidad_id, accion, actor_usuario_id, origen, correlation_id, fecha_hora)
                        VALUES (?, 'algo_nuevo', gen_random_uuid(), 'ACCESO_DATOS', ?, 'PANEL_ADMIN', gen_random_uuid(), now())
                        """,
                        id,
                        actor);
            });
            assertThat(seEncuentra(id, false)).as(servicio).isEqualTo(!"svc_cumplimiento".equals(servicio));
        }
    }

    @Test
    @DisplayName(
            "rechaza dar BITACORA_RESERVADA_LEER fuera de los tres cargos de Cumplimiento, y la siembra pide segundo factor")
    void quienLoRecibe() throws IOException {
        String siembra = Files.readString(Path.of("../../sql/60_semillas/10-roles-y-permisos.sql"));
        transaccionDelDueno.executeWithoutResult(t -> {
            // La base de pruebas no trae la siembra de roles: se corre entera y se deshace con la transaccion.
            t.setRollbackOnly();
            dslFixtura.execute("SET LOCAL search_path TO identidad, public");
            dslFixtura.execute(siembra);
            var cargos = dslFixtura.fetch(
                    """
                    SELECT r.codigo, p.requiere_mfa,
                           EXISTS (SELECT 1 FROM identidad.rol_permiso x JOIN identidad.permiso a ON a.id = x.permiso_id
                                    WHERE x.rol_id = r.id AND a.codigo = 'AUDITORIA_LEER') AS audita
                      FROM identidad.permiso p
                      JOIN identidad.rol_permiso rp ON rp.permiso_id = p.id
                      JOIN identidad.rol r ON r.id = rp.rol_id
                     WHERE p.codigo = 'BITACORA_RESERVADA_LEER'
                    """);
            assertThat(cargos.getValues("codigo", String.class))
                    .containsExactlyInAnyOrder("OFICIAL_CUMPLIMIENTO", "SUPERVISOR_CUMPLIMIENTO", "COMPLIANCE_MANAGER");
            assertThat(cargos.getValues("requiere_mfa", Boolean.class)).containsOnly(true);
            assertThat(cargos.getValues("audita", Boolean.class)).containsOnly(true);
        });
    }
}
