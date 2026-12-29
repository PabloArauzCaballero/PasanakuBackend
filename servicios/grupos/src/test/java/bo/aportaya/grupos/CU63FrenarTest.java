package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.FrenarVotacion;
import bo.aportaya.grupos.dominio.VotacionParaFrenar;
import bo.aportaya.grupos.dominio.VotacionParaFrenar.Freno;
import bo.aportaya.grupos.infraestructura.AcuerdoRepositorio;
import bo.aportaya.grupos.infraestructura.CalendarioDelGrupoRepositorio;
import bo.aportaya.grupos.infraestructura.FrenoDeVotacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 195 · Soporte o Riesgos frenan una votacion por abuso. Con el rol real del servicio. */
class CU63FrenarTest extends BaseDeCU63 {

    private static final String MOTIVO = "Presionan a una persona para que se vaya";

    private FrenarVotacion frenar;
    private UUID operador;
    private UUID grupo;
    private UUID acuerdo;

    @BeforeEach
    void abrir() {
        frenar = new FrenarVotacion(
                new Datos(dsl),
                new AcuerdoRepositorio(),
                new FrenoDeVotacionRepositorio(),
                new CalendarioDelGrupoRepositorio(),
                new Outbox("grupos"),
                Reloj.delSistema());
        operador = fixtura.usuario();
        grupo = fixtura.grupoConformado(3);
        acuerdo = proponer(grupo, "DISOLUCION", new BigDecimal("0.900"), Optional.empty());
    }

    private ContextoSesion comoOperador() {
        return ContextoSesion.de(
                operador, "SOPORTE", new Traza(UUID.randomUUID().toString()));
    }

    private Freno frenarla(String motivo) {
        return transaccion.execute(e -> frenar.frenar(acuerdo, motivo, comoOperador()));
    }

    private List<VotacionParaFrenar> buscar(String texto, boolean soloAbiertas) {
        return transaccion.execute(e -> frenar.buscar(texto, soloAbiertas, comoOperador()));
    }

    private List<String> avisos(String tipo) {
        return dslFixtura
                .fetch(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        tipo,
                        acuerdo)
                .map(r -> r.get(0, String.class));
    }

    private String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    @Test
    @DisplayName(
            "Dada una votación abierta que ya tiene votos · Cuando Soporte o Riesgos la frenan con un motivo · Entonces queda CANCELADO, sin aplicar nada, con el motivo, quién y cuándo")
    void frenaConVotos() {
        votar(acuerdo, fixtura.participantesConCupo(grupo, 3).get(0), "A_FAVOR");

        Freno freno = frenarla("  " + MOTIVO + " ");

        assertThat(freno.motivo()).isEqualTo(MOTIVO);
        assertThat(freno.frenadoPor()).isEqualTo(operador);
        assertThat(estadoDelAcuerdo(acuerdo)).isEqualTo("CANCELADO");
        var fila = dslFixtura.fetchOne(
                "SELECT motivo, frenado_por, frenado_en FROM grupos.freno_acuerdo WHERE acuerdo_id = ?", acuerdo);
        assertThat(fila.get("motivo")).isEqualTo(MOTIVO);
        assertThat(fila.get("frenado_por")).isEqualTo(operador);
        assertThat(fila.get("frenado_en")).isNotNull();
    }

    @Test
    @DisplayName(
            "Dada una votación frenada · Cuando se avisa al grupo · Entonces cada integrante recibe un solo aviso, sin el motivo ni nombres")
    void avisaUnaVez() {
        List<UUID> participantes = fixtura.participantesConCupo(grupo, 3);
        Freno primero = frenarla(MOTIVO);
        Freno segundo = frenarla("Otro motivo, de otra persona que tambien la vio");

        assertThat(segundo).isEqualTo(primero);
        assertThat(avisos("grupos.acuerdo_resuelto")).hasSize(1);
        assertThat(avisos("grupos.votacion_frenada")).singleElement().satisfies(aviso -> {
            assertThat(aviso)
                    .doesNotContain(MOTIVO)
                    .doesNotContain(operador.toString())
                    .doesNotContain(proponente.toString())
                    .contains("DISOLUCION");
            for (UUID participante : participantes) {
                assertThat(aviso).contains(usuarioDe(participante).toString());
            }
        });
    }

    @Test
    @DisplayName(
            "Dada una votación frenada · Cuando el evento sale hacia notificaciones · Entonces lleva exactamente los campos del pacto")
    void cumpleElPacto() throws Exception {
        frenarla(MOTIVO);

        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        var pacto = json.readTree(java.nio.file.Files.readString(
                java.nio.file.Path.of("../../contratos/pactos/grupos-notificaciones-votacion-frenada.json")));
        var aviso = json.readTree(avisos("grupos.votacion_frenada").getFirst());
        assertThat(aviso.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(() -> pacto.path("campos")
                .fieldNames());
    }

    private UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("rechaza frenar una que ya termino (AP-CU63-11) o que no existe (AP-CU63-01), sin dejar constancia")
    void yaTermino() {
        transaccion.execute(e -> acordar.cancelar(acuerdo, contexto()));

        assertThatThrownBy(() -> frenarla(MOTIVO))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU63-11"));
        assertThatThrownBy(() -> transaccion.execute(e -> frenar.frenar(UUID.randomUUID(), MOTIVO, comoOperador())))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU63-01"));
        assertThat(dslFixtura.fetch("SELECT 1 FROM grupos.freno_acuerdo WHERE acuerdo_id = ?", acuerdo))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza por R-GRP-25 editar o borrar la constancia, una sin motivo y que la lea una persona del grupo")
    void laConstanciaNoSeEdita() {
        frenarla(MOTIVO);

        assertThatThrownBy(() -> dsl.execute("UPDATE grupos.freno_acuerdo SET motivo = 'otra cosa distinta'"))
                .hasMessageContaining("permission denied");
        assertThatThrownBy(() -> dsl.execute("DELETE FROM grupos.freno_acuerdo"))
                .hasMessageContaining("permission denied");
        // Ni el dueño de la tabla: el sello es un disparador.
        assertThat(rechazaLaBase("UPDATE grupos.freno_acuerdo SET motivo = 'otra cosa distinta'"))
                .contains("append-only");
        // Una constancia por votación, la escriba quien la escriba.
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO grupos.freno_acuerdo (acuerdo_id, motivo, frenado_por, frenado_en)
                        VALUES ('%s', 'Una segunda constancia de lo mismo', '%s', now())
                        """
                                .formatted(acuerdo, operador)))
                .contains("uq_freno_acuerdo_acuerdo_id");
        UUID otro = proponer(fixtura.grupoConformado(3), "DISOLUCION", new BigDecimal("0.900"), Optional.empty());
        String sinMotivo =
                """
                INSERT INTO grupos.freno_acuerdo (acuerdo_id, motivo, frenado_por, frenado_en)
                VALUES ('%s', '              x', '%s', now())
                """;
        assertThat(rechazaLaBase(sinMotivo.formatted(otro, operador))).contains("ck_freno_acuerdo_motivo");
        Integer loQueVeLaPersona = transaccion.execute(
                e -> new Datos(dsl).conContexto(contexto(), d -> d.fetch("SELECT 1 FROM grupos.freno_acuerdo")
                        .size()));
        assertThat(loQueVeLaPersona).isZero();
    }

    @Test
    @DisplayName(
            "Dada una votación de un grupo · Cuando Soporte la busca por nombre, código o identificador · Entonces la encuentra, y ya frenada solo si pide todas")
    void seEncuentra() {
        var g = dslFixtura.fetchOne("SELECT nombre, codigo_publico FROM grupos.grupo WHERE id = ?", grupo);
        String nombre = g.get("nombre", String.class);
        for (String texto : List.of(
                nombre.toUpperCase(java.util.Locale.ROOT),
                g.get("codigo_publico", String.class),
                grupo.toString(),
                acuerdo.toString())) {
            assertThat(buscar(texto, true))
                    .as(texto)
                    .extracting(VotacionParaFrenar::acuerdoId)
                    .contains(acuerdo);
        }
        assertThat(buscar("%%%", true)).isEmpty();
        votar(acuerdo, fixtura.participantesConCupo(grupo, 3).get(0), "A_FAVOR");
        frenarla(MOTIVO);

        assertThat(buscar(acuerdo.toString(), true)).isEmpty();
        assertThat(buscar(acuerdo.toString(), false)).singleElement().satisfies(v -> {
            assertThat(v.estado()).isEqualTo("CANCELADO");
            assertThat(v.votos()).isEqualTo(1);
            assertThat(v.freno().orElseThrow().frenadoPor()).isEqualTo(operador);
        });
    }
}
