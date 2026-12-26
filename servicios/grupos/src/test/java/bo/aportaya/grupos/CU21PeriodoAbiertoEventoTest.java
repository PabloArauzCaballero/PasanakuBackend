package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.AperturaDePeriodos;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R8-01 · la mitad productora del pacto {@code contratos/pactos/grupos-aportes-periodo-abierto.json}: cada apertura de un
 * periodo deja UN {@code grupos.periodo_abierto} en el outbox, en la misma transaccion, con todo lo que el consumidor exige.
 * Sobre PostgreSQL real con el rol {@code svc_grupos}; datos sinteticos. El MISMO pacto lo lee {@code PactoPeriodoAbiertoTest}
 * de {@code aportes}. No cubre el broker ni el relevo.
 */
class CU21PeriodoAbiertoEventoTest extends BaseDeInicio {

    private static final String PACTO = "contratos/pactos/grupos-aportes-periodo-abierto.json";
    private static final String TIPO = "grupos.periodo_abierto";

    private AperturaDePeriodos apertura;

    @BeforeEach
    void prepararApertura() {
        apertura = new AperturaDePeriodos(
                new Datos(dsl), new CalendarioDelGrupoRepositorio(), Reloj.delSistema(), new Outbox("grupos"));
    }

    @Test
    @DisplayName("Dado el caso correcto de un grupo de 4 cupos con 3 ocupados · Cuando el organizador lo inicia · "
            + "Entonces se emite un solo grupos.periodo_abierto del periodo 1, con todos los campos que el pacto exige, "
            + "estado ABIERTO y los 3 cupos OCUPADO reales con su titular y Bs 500.00")
    void alIniciarEmiteElDelPeriodoUno() throws IOException {
        UUID grupo = iniciado(LocalDate.now().plusDays(7));
        UUID uno = periodo(grupo, 1);

        assertThat(eventos(uno)).isEqualTo(1);
        JsonNode carga = carga(uno);
        for (JsonNode exigido : pacto().get("consumidorExige")) {
            String ruta = exigido.asText().replace(" (no vacio)", "").replace("[]", "");
            JsonNode nodo = carga;
            for (String paso : ruta.split("\\.")) {
                nodo = nodo.isArray() ? nodo.get(0).get(paso) : nodo.get(paso);
            }
            assertThat(nodo).as(ruta).isNotNull();
        }
        assertThat(carga.get("periodoId").asText()).isEqualTo(uno.toString());
        assertThat(carga.get("grupoId").asText()).isEqualTo(grupo.toString());
        assertThat(carga.get("numero").asInt()).isEqualTo(1);
        assertThat(carga.get("estado").asText()).isEqualTo("ABIERTO");
        assertThat(carga.get("cupos")).hasSize(3);
        assertThat(contar(
                        """
                        SELECT count(*)::int
                          FROM grupos.evento_dominio e, jsonb_array_elements(e.payload -> 'cupos') c
                          JOIN grupos.cupo k ON k.id = (c ->> 'cupoId')::uuid
                         WHERE e.agregado_id = ? AND e.tipo = ?
                           AND k.estado = 'OCUPADO' AND k.participante_id = (c ->> 'participanteId')::uuid
                           AND c -> 'montoEsperado' ->> 'monto' = '500.00' AND c -> 'montoEsperado' ->> 'moneda' = 'BOB'
                        """,
                        uno,
                        TIPO))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("Dado un grupo iniciado · Cuando la apertura corre el dia del periodo 2 y otra vez el mismo dia · "
            + "Entonces queda un solo grupos.periodo_abierto del periodo 2 (limite: la segunda vuelta no emite)")
    void laAperturaPorFechaEmiteUnaVez() {
        UUID grupo = iniciado(LocalDate.now());
        UUID dos = periodo(grupo, 2);
        LocalDate dia2 = fechaInicio(grupo, 2);

        abrir(dia2);
        abrir(dia2);

        assertThat(eventos(dos)).isEqualTo(1);
        assertThat(carga(dos).get("numero").asInt()).isEqualTo(2);
        assertThat(carga(dos).get("estado").asText()).isEqualTo("ABIERTO");
        // ADR-098 · cada cupo dice de que persona es, para contar personas y no participantes.
        assertThat(conSuPersona(dos)).isEqualTo(3);
    }

    @Test
    @DisplayName("Dado el caso invalido de un periodo 2 cuya fecha no llego · Cuando corre la apertura · "
            + "Entonces no se abre ni se emite nada para el")
    void sinAperturaNoHayEvento() {
        UUID grupo = iniciado(LocalDate.now());
        UUID dos = periodo(grupo, 2);

        abrir(fechaInicio(grupo, 2).minusDays(1));

        assertThat(eventos(dos)).isZero();
    }

    // --- armado -------------------------------------------------------------------------------------------------

    private UUID iniciado(LocalDate fechaInicio) {
        UUID grupo = grupoAbierto(4, del1Al(3), Set.of());
        dslFixtura.execute("UPDATE grupos.grupo SET fecha_inicio = ? WHERE id = ?", fechaInicio, grupo);
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, UUID.randomUUID(), de(organizador));
        });
        return grupo;
    }

    private int conSuPersona(UUID periodo) {
        return contar(
                """
                SELECT count(*)::int
                  FROM grupos.evento_dominio e, jsonb_array_elements(e.payload -> 'cupos') c
                  JOIN grupos.participante pa ON pa.id = (c ->> 'participanteId')::uuid
                 WHERE e.agregado_id = ? AND e.tipo = ? AND pa.usuario_id = (c ->> 'usuarioId')::uuid
                """,
                periodo,
                TIPO);
    }

    private void abrir(LocalDate hoy) {
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return apertura.abrirHasta(hoy, new Traza(UUID.randomUUID().toString()));
        });
    }

    private int eventos(UUID periodo) {
        return contar(
                "SELECT count(*)::int FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ?", periodo, TIPO);
    }

    private JsonNode carga(UUID periodo) {
        String json = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ? LIMIT 1",
                        periodo,
                        TIPO)
                .get(0, String.class);
        try {
            return new ObjectMapper().readTree(json);
        } catch (IOException ilegible) {
            throw new IllegalStateException(ilegible);
        }
    }

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return new ObjectMapper().readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
    }

    private UUID periodo(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne("SELECT id FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short) numero)
                .get(0, UUID.class);
    }

    private LocalDate fechaInicio(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne("SELECT fecha_inicio FROM grupos.periodo WHERE grupo_id = ? AND numero = ?", grupo, (short)
                        numero)
                .get(0, LocalDate.class);
    }
}
