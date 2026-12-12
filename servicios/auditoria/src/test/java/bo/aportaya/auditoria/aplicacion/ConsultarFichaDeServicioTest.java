package bo.aportaya.auditoria.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.dominio.DisponibilidadDelServicio;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import bo.aportaya.auditoria.dominio.SaludDeServicio;
import bo.aportaya.auditoria.infraestructura.SondaDeSalud;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The service card against the REAL generated catalogue packaged in the resources, with hand-written doubles for the
 * probe, the SLO register and the incidents (no network, no database, no mocks).
 */
class ConsultarFichaDeServicioTest {

    private static final CatalogoDeServiciosVigente CATALOGO = new CatalogoDeServiciosVigente(new ObjectMapper());

    private final List<String> leidos = new ArrayList<>();
    private int preguntas;

    @Test
    @DisplayName("catalogo · trae los 17 servicios, kyc, inversiones y conversaciones incluidos")
    void diecisiete() {
        assertThat(CATALOGO.ids()).hasSize(17).contains("kyc", "inversiones", "conversaciones");
        var kyc = CATALOGO.servicio("kyc").orElseThrow();
        assertThat(kyc.esquema()).isEqualTo("kyc");
        assertThat(kyc.rolDeBase()).isEqualTo("svc_kyc");
        assertThat(kyc.stack()).contains("Outbox → Kafka");
        assertThat(kyc.contrato().ruta()).isEqualTo("servicios/kyc/src/main/resources/openapi/kyc.yaml");
    }

    @Test
    @DisplayName("ficha · ARRIBA con 97 % en 30 d contra 99,5 %: presupuesto -500 y SLO incumplido")
    void sloIncumplido() {
        var ficha = consulta(Map.of("kyc", new DisponibilidadDelServicio("kyc", 1_000, 970, Optional.empty())))
                .de("kyc", null)
                .orElseThrow();

        assertThat(ficha.salud()).map(SaludDeServicio::estado).contains(SaludDeServicio.Estado.ARRIBA);
        assertThat(ficha.presupuestoRestante()).map(BigDecimal::toPlainString).contains("-500.0");
        assertThat(ficha.sloIncumplido()).contains(true);
        assertThat(ficha.incidentes()).extracting(IncidenteOperativo::codigo).containsExactly("INC-1");
        assertThat(leidos).containsExactly("kyc");
    }

    @Test
    @DisplayName("ficha · presupuesto en cero (limite): agotado pero no incumplido")
    void presupuestoCero() {
        var ficha = consulta(Map.of("kyc", new DisponibilidadDelServicio("kyc", 1_000, 995, Optional.empty())))
                .de("kyc", null)
                .orElseThrow();
        assertThat(ficha.presupuestoRestante()).map(BigDecimal::signum).contains(0);
        assertThat(ficha.sloIncumplido()).contains(false);
    }

    @Test
    @DisplayName("ficha · sin nada medido: ni cumple ni incumple, el SLO queda sin dato")
    void sinMedicion() {
        var ficha = consulta(Map.of()).de("inversiones", null).orElseThrow();
        assertThat(ficha.disponibilidad()).isEmpty();
        assertThat(ficha.sloIncumplido()).isEmpty();
    }

    @Test
    @DisplayName("ficha · un id que no esta en el catalogo: vacio, sin sondear ni leer incidentes")
    void desconocido() {
        assertThat(consulta(Map.of()).de("no-existe", null)).isEmpty();
        assertThat(preguntas).isZero();
        assertThat(leidos).isEmpty();
    }

    private ConsultarFichaDeServicio consulta(Map<String, DisponibilidadDelServicio> medido) {
        SondaDeSalud sonda = new SondaDeSalud("", "http://%s", Duration.ofSeconds(1)) {
            @Override
            public List<SaludDeServicio> consultar() {
                preguntas++;
                return List.of(new SaludDeServicio("kyc", SaludDeServicio.Estado.ARRIBA, Optional.of(7L)));
            }
        };
        var registro = new RegistroDeDisponibilidad(null, null) {
            @Override
            public Map<String, DisponibilidadDelServicio> enLaVentana(Instant ahora) {
                return medido;
            }
        };
        var salud = new SaludDeServicios(
                sonda, registro, () -> Instant.parse("2026-12-12T15:00:00Z"), new BigDecimal("99.5"));
        var incidentes = new IncidentesDelServicio(null, null, 5) {
            @Override
            public List<IncidenteOperativo> recientes(String servicio, ContextoSesion ctx) {
                leidos.add(servicio);
                return List.of(new IncidenteOperativo(
                        UUID.fromString("00000000-0000-0000-0000-000000000001"),
                        "INC-1",
                        "Sintetico: readiness intermitente",
                        "SEV2",
                        servicio,
                        "RESUELTO",
                        OffsetDateTime.parse("2026-12-10T10:00:00Z"),
                        Optional.of(OffsetDateTime.parse("2026-12-10T11:00:00Z")),
                        0));
            }
        };
        return new ConsultarFichaDeServicio(CATALOGO, salud, incidentes);
    }
}
