package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.Asunto;
import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.EntradaSesion;
import bo.aportaya.cumplimiento.dominio.QuorumDeComite;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-94 por HTTP (carril A · H9.S1.M4): sesionar un comité sin duplicar el acta en el reintento. */
class CU94AccionesTest extends EscenarioDeAcciones {

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    private UUID presidente;
    private UUID oficial;
    private UUID tecnologia;
    private LocalDate hoy;
    private String comiteTipo;

    @BeforeEach
    void escenario() {
        hoy = LocalDate.now(ZoneOffset.UTC);
        presidente = fixtura.usuario();
        oficial = fixtura.usuario();
        tecnologia = fixtura.usuario();
        comiteTipo = "CUMPLIMIENTO";
        gobiernoFixtura.comite(comiteTipo, 3, "[\"DIRECTORIO\", \"CUMPLIMIENTO\", \"TECNOLOGIA\"]", "TRIMESTRAL");
    }

    private EntradaSesion sesion(String numero, String hash, boolean conQuorum) {
        var mesa = conQuorum
                ? List.of(
                        new QuorumDeComite.Asistente(presidente, "DIRECTORIO"),
                        new QuorumDeComite.Asistente(oficial, "CUMPLIMIENTO"),
                        new QuorumDeComite.Asistente(tecnologia, "TECNOLOGIA"))
                : List.of(new QuorumDeComite.Asistente(presidente, "DIRECTORIO"));
        var votos = List.of(
                new QuorumDeComite.Voto(0, presidente, "A_FAVOR", null),
                new QuorumDeComite.Voto(0, oficial, "A_FAVOR", null),
                new QuorumDeComite.Voto(0, tecnologia, "A_FAVOR", null));
        var asuntos = List.of(
                new Asunto(
                        "POLITICA",
                        UUID.randomUUID(),
                        "Politica de continuidad",
                        "POSPONER",
                        "Falta el anexo.",
                        List.of()),
                new Asunto(
                        "POLITICA",
                        UUID.randomUUID(),
                        "Manual de gobierno",
                        "RECHAZAR",
                        "No cubre el plazo.",
                        List.of()));
        return new EntradaSesion(
                comiteTipo,
                numero,
                hoy,
                mesa,
                votos,
                Map.<Integer, Set<UUID>>of(),
                asuntos,
                "[]",
                "[]",
                "[{\"asunto\":0,\"decision\":\"POSPONER\"},{\"asunto\":1,\"decision\":\"RECHAZAR\"}]",
                hash);
    }

    private int actas(String numero) {
        return contar("SELECT count(*)::int FROM cumplimiento.acta_comite WHERE numero = ?", numero);
    }

    @Test
    @DisplayName(
            "Dada una sesión con quórum y mesa completa · Cuando el comité la registra por primera vez · Entonces se levanta un acta nueva con el usuario de la sesión")
    void correcto() {
        var sesionado = operador(presidente);
        var r = transaccion.execute(t -> acciones().sesionarComite(sesion("A-1", HASH_A, true), sesionado));

        assertThat(r.esNuevo()).isTrue();
        assertThat(r.salida().asuntosPospuestos()).isEqualTo(1);
        assertThat(r.salida().asuntosResueltos()).isEqualTo(1);
        assertThat(actas("A-1")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada un acta ya levantada · Cuando se reintenta la misma sesión · Entonces devuelve el mismo acta marcada como existente y no crea otra")
    void reintentoNoDuplica() {
        var sesionado = operador(presidente);
        var primera = transaccion.execute(t -> acciones().sesionarComite(sesion("A-2", HASH_A, true), sesionado));
        var segunda = transaccion.execute(t -> acciones().sesionarComite(sesion("A-2", HASH_A, true), sesionado));

        assertThat(primera.esNuevo()).isTrue();
        assertThat(segunda.esNuevo()).isFalse();
        assertThat(segunda.salida().actaId()).isEqualTo(primera.salida().actaId());
        assertThat(segunda.salida().asuntosPospuestos()).isEqualTo(1);
        assertThat(segunda.salida().asuntosResueltos()).isEqualTo(1);
        assertThat(actas("A-2")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza con AP-CU94-05 el mismo número de acta con otro documento, y no crea un segundo acta")
    void mismoNumeroOtroDocumento() {
        var sesionado = operador(presidente);
        transaccion.execute(t -> acciones().sesionarComite(sesion("A-3", HASH_A, true), sesionado));

        rechazaCon(
                "AP-CU94-05",
                () -> transaccion.execute(t -> acciones().sesionarComite(sesion("A-3", HASH_B, true), sesionado)));
        assertThat(actas("A-3")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza con AP-CU94-01 una sesión sin quórum y no levanta acta")
    void sinQuorum() {
        var sesionado = operador(presidente);
        rechazaCon(
                "AP-CU94-01",
                () -> transaccion.execute(t -> acciones().sesionarComite(sesion("A-4", HASH_A, false), sesionado)));
        assertThat(actas("A-4")).isZero();
    }

    @Test
    @DisplayName("rechaza con AP-CU94-06 un comité que no existe")
    void comiteInexistente() {
        var sesionado = operador(presidente);
        var e = sesion("A-5", HASH_A, true);
        var otro = new EntradaSesion(
                "NO_EXISTE",
                e.numeroDeActa(),
                e.fechaSesion(),
                e.asistentes(),
                e.votos(),
                e.interesadosPorAsunto(),
                e.asuntos(),
                e.asistentesJson(),
                e.temasJson(),
                e.decisionesJson(),
                e.hashDocumento());
        rechazaCon("AP-CU94-06", () -> transaccion.execute(t -> acciones().sesionarComite(otro, sesionado)));
    }
}
