package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo.EntradaDisolucion;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo.SalidaDisolucion;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * tanda2-l3l5 H1.S2.M14 · la mitad PRODUCTORA del pacto
 * {@code contratos/pactos/garantia-transparencia-disolucion-cerrada.json}: el evento que deja en el outbox el cierre REAL
 * de una disolucion (caso de uso real, PostgreSQL real) se compara contra el MISMO archivo que lee la mitad consumidora
 * ({@code PactoDisolucionCerradaTest} de transparencia).
 */
class DisolucionCerradaPactoContratoTest extends BaseDeGarantia {

    private static final ObjectMapper JSON = new ObjectMapper();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID grupoId, List<UUID> participantes, ContextoSesion gestor) {}

    private Caso caso(int cuantosParticipantes) {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        var participantes = new java.util.ArrayList<UUID>();
        participantes.add(escenario.participanteId());
        for (int i = 1; i < cuantosParticipantes; i++) {
            participantes.add(fixtura.otroParticipante(escenario.grupoId()));
        }
        return new Caso(escenario.grupoId(), List.copyOf(participantes), contextoDe(fixtura.usuario()));
    }

    private static JsonNode pacto() throws IOException {
        String archivo = "contratos/pactos/garantia-transparencia-disolucion-cerrada.json";
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
    }

    private static Set<String> claves(JsonNode nodo) {
        Set<String> s = new TreeSet<>();
        nodo.fieldNames().forEachRemaining(s::add);
        return s;
    }

    private SalidaDisolucion disolver(Caso c) {
        var posiciones = c.participantes().stream()
                .map(p -> new CuadreDeDisolucion.Posicion(
                        p, Dinero.de("1000.00", Moneda.BOB), Dinero.de("0.00", Moneda.BOB)))
                .toList();
        return transaccion.execute(t -> disolucionCU.iniciar(
                new EntradaDisolucion(
                        c.grupoId(),
                        "ACUERDO",
                        "Todos de acuerdo",
                        Dinero.de("3000.00", Moneda.BOB),
                        Dinero.de("0.00", Moneda.BOB),
                        Dinero.de("3000.00", Moneda.BOB),
                        posiciones),
                c.gestor()));
    }

    @Test
    @DisplayName("correcto · el evento del cierre tiene EXACTAMENTE los campos del pacto y el grupo es el disuelto")
    void productorCumpleElPacto() throws IOException {
        JsonNode pacto = pacto();
        Caso c = caso(3);
        SalidaDisolucion salida = disolver(c);

        transaccion.execute(t -> disolucionCU.cerrar(salida.disolucionId(), c.gestor()));

        var fila = dslFixtura.fetchOne(
                """
                SELECT tipo, agregado, agregado_id, payload::text AS cuerpo
                  FROM garantia.evento_dominio WHERE tipo = 'garantia.disolucion_cerrada' AND agregado_id = ?""",
                salida.disolucionId());
        JsonNode cuerpo = JSON.readTree(fila.get("cuerpo", String.class));

        assertThat(fila.get("tipo", String.class)).isEqualTo(pacto.get("tipo").asText());
        assertThat("aportaya." + fila.get("tipo", String.class))
                .isEqualTo(pacto.get("topico").asText());
        assertThat(fila.get("agregado", String.class))
                .isEqualTo(pacto.get("agregado").asText());
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("campos")));
        assertThat(claves(cuerpo)).isEqualTo(claves(pacto.get("ejemplo")));
        pacto.get("consumidorExige")
                .forEach(f -> assertThat(cuerpo.hasNonNull(f.asText())).isTrue());
        assertThat(UUID.fromString(cuerpo.get("grupoId").asText())).isEqualTo(c.grupoId());
        assertThat(UUID.fromString(cuerpo.get("disolucionId").asText())).isEqualTo(salida.disolucionId());
        assertThat(OffsetDateTime.parse(cuerpo.get("momento").asText())).isNotNull();
    }

    @Test
    @DisplayName("invalido · cerrar una disolucion que no esta lista no emite el evento (no hay sello sin cierre)")
    void cerrarDosVecesNoEmiteDosEventos() {
        Caso c = caso(3);
        SalidaDisolucion salida = disolver(c);
        transaccion.execute(t -> disolucionCU.cerrar(salida.disolucionId(), c.gestor()));

        try {
            transaccion.execute(t -> disolucionCU.cerrar(salida.disolucionId(), c.gestor()));
        } catch (RuntimeException esperado) {
            // el segundo cierre se rechaza (AP-CU67-04): lo que importa es que no deje otro evento
        }

        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.disolucion_cerrada' AND agregado_id = ?",
                        salida.disolucionId()))
                .isEqualTo(1);
    }
}
