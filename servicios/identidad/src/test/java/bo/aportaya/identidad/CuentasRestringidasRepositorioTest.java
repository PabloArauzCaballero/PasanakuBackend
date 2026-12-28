package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.aplicacion.CuentasRestringidas;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** {@code identidad.cuenta_restringida}: quien no puede abrir su bandeja, dicho con cada cambio y repetido cada dia. */
class CuentasRestringidasRepositorioTest extends EscenarioDeCU134 {

    private static List<String> emitidos(UUID persona) {
        return siembra.fetch(
                        "SELECT payload->>'acceso' FROM identidad.evento_dominio WHERE tipo = 'identidad.cuenta_restringida' AND agregado_id = ? ORDER BY (payload->>'desde')",
                        persona)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName("una medida cautelar la restringe y desestimarla la libera, con los campos del pacto")
    void conCadaCambio() throws Exception {
        UUID analista = persona();
        UUID participante = persona();
        var vista = proponer(analista, participante, "CUENTA_COMPROMETIDA", "BLOQUEO_CAUTELAR", true);
        assertThat(emitidos(participante)).containsExactly("NINGUNO");

        UUID expediente = vista.expediente().id();
        avisar(expediente, analista);
        transaccion.execute(
                e -> medidas.descargo(expediente, "No fui yo: me robaron el telefono.", List.of(), como(participante)));
        decidir(persona(), expediente, "DESESTIMADA");
        assertThat(emitidos(participante)).containsExactly("NINGUNO", "COMPLETO");

        var json = new ObjectMapper();
        JsonNode pacto = json.readTree(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../contratos/pactos/identidad-notificaciones-cuenta-restringida.json")
                .normalize()));
        JsonNode carga = json.readTree(siembra.fetchValue(
                        "SELECT payload::text FROM identidad.evento_dominio WHERE tipo = 'identidad.cuenta_restringida' AND agregado_id = ? LIMIT 1",
                        participante)
                .toString());
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
    }

    @Test
    @DisplayName("con cada cambio sale tambien si puede sacar dinero, a la misma hora, con los campos del pacto y sin el motivo")
    void salidasDeDinero() throws Exception {
        UUID analista = persona();
        UUID participante = persona();
        UUID expediente = proponer(analista, participante, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true)
                .expediente()
                .id();
        avisar(expediente, analista);
        transaccion.execute(
                e -> medidas.descargo(expediente, "Presento mis comprobantes.", List.of(), como(participante)));
        decidir(persona(), expediente, "DESESTIMADA");
        var cargas = dsl.fetch(
                """
                SELECT s.payload::text, s.payload->>'habilitadas', s.agregado_tipo, s.payload->>'decididaEn' = r.payload->>'desde'
                  FROM identidad.evento_dominio s
                  JOIN identidad.evento_dominio r ON r.agregado_id = s.agregado_id AND r.tipo = 'identidad.cuenta_restringida'
                   AND r.payload->>'desde' = s.payload->>'decididaEn'
                 WHERE s.tipo = 'identidad.salidas_actualizadas' AND s.agregado_id = ?
                 ORDER BY s.payload->>'decididaEn'
                """,
                participante);
        assertThat(cargas.getValues(1, String.class)).containsExactly("false", "true");
        var json = new ObjectMapper();
        JsonNode pacto = json.readTree(
                Files.readString(Path.of("../../contratos/pactos/identidad-nucleo-financiero-salidas-actualizadas.json")));
        assertThat(cargas.getValues(2, String.class))
                .containsOnly(pacto.path("agregado").asText());
        assertThat(json.readTree(cargas.get(0).get(0, String.class)).fieldNames())
                .toIterable()
                .containsExactlyInAnyOrderElementsOf(
                        () -> pacto.path("campos").fieldNames());
    }

    @Test
    @DisplayName("suspendida entra a defenderse: no es lo mismo que no poder entrar")
    void suspendida() {
        UUID participante = persona();
        proponer(persona(), participante, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", true);
        assertThat(emitidos(participante)).containsExactly("RESTRINGIDO");
    }

    @Test
    @DisplayName("sin cautelar no se restringe a nadie mientras la medida no este firme")
    void sinCautelar() {
        UUID participante = persona();
        proponer(persona(), participante, "FRAUDE_CON_EVIDENCIA", "SUSPENSION_TEMPORAL", false);
        assertThat(emitidos(participante)).isEmpty();
    }

    @Test
    @DisplayName(
            "la repeticion diaria, con el rol real, incluye las restringidas de antes de este evento y a nadie mas")
    void repeticion() {
        UUID restringida = persona();
        UUID libre = persona();
        proponer(persona(), restringida, "CUENTA_COMPROMETIDA", "BLOQUEO_CAUTELAR", true);
        siembra.execute("DELETE FROM identidad.evento_dominio WHERE agregado_id = ?", restringida);

        repetir();

        assertThat(emitidos(restringida)).containsExactly("NINGUNO");
        assertThat(emitidos(libre)).isEmpty();
    }

    @Test
    @DisplayName(
            "la que volvio hace poco tambien se repite, con su acceso completo: si el primer aviso se perdio, su plazo no queda frenado")
    void lasQueVolvieron() {
        UUID hace6 = volvioHace(6);
        UUID hace8 = volvioHace(8);
        UUID otraVez = volvioHace(2);
        proponer(persona(), otraVez, "CUENTA_COMPROMETIDA", "BLOQUEO_CAUTELAR", true);
        UUID deBaja = volvioHace(1);
        siembra.execute("UPDATE identidad.usuario SET estado = 'BAJA_VOLUNTARIA' WHERE id = ?", deBaja);
        for (UUID u : List.of(hace6, hace8, otraVez, deBaja)) {
            siembra.execute("DELETE FROM identidad.evento_dominio WHERE agregado_id = ?", u);
        }

        repetir();
        repetir();

        assertThat(emitidos(hace6)).containsExactly("COMPLETO", "COMPLETO");
        assertThat(emitidos(hace8)).isEmpty();
        assertThat(emitidos(otraVez)).as("vale el estado de hoy").containsExactly("NINGUNO", "NINGUNO");
        assertThat(emitidos(deBaja)).isEmpty();
    }

    private UUID volvioHace(int dias) {
        UUID analista = persona();
        UUID participante = persona();
        UUID expediente = proponer(analista, participante, "CUENTA_COMPROMETIDA", "BLOQUEO_CAUTELAR", true)
                .expediente()
                .id();
        avisar(expediente, analista);
        transaccion.execute(
                e -> medidas.descargo(expediente, "No fui yo: me robaron el telefono.", List.of(), como(participante)));
        decidir(persona(), expediente, "DESESTIMADA");
        siembra.execute(
                "UPDATE identidad.expediente_medida_cuenta SET cerrada_en = now() - make_interval(days => ?) WHERE id = ?",
                dias,
                expediente);
        return participante;
    }

    /** Todas las tandas, de a una cuenta y con el rol real, como el trabajo diario. */
    private static void repetir() {
        var fuente = ComoElServicio.conRol("svc_identidad");
        var enElServicio = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        var cuentas = new CuentasRestringidas(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new Outbox("identidad"));
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        Optional<UUID> ultimo = Optional.of(new UUID(0, 0));
        while (ultimo.isPresent()) {
            UUID desde = ultimo.get();
            ultimo = enElServicio.execute(t -> cuentas.repetirTanda(desde, 1, java.time.Duration.ofDays(7), ctx));
        }
    }
}
