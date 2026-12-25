package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.aplicacion.PosiblesVinculos;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.NombreDePersona.Parecido;
import bo.aportaya.publicidad.socios.dominio.PosibleVinculo.Estado;
import bo.aportaya.publicidad.socios.infraestructura.BitacoraDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.PosiblesVinculosRepositorio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-PUB-35 · quien del equipo se llama como la duena de un negocio (CU-143, flujos 6a.5 a 6a.9). Datos SINTETICOS. */
class CU143PosibleVinculoTest extends BaseDeSocios {

    private static final String MOTIVO = "Comparada la cedula presentada con la declarada";

    private CoincidenciasDeSocio coincidencias;
    private PosiblesVinculos vinculos;
    private UUID operador;
    private UUID socio;
    private String documento;

    @BeforeEach
    void unNegocioConDuena() {
        coincidencias = new CoincidenciasDeSocio(
                tx, new CoincidenciasRepositorio(), partes, frenoRepo, enCumplimiento, metricas);
        vinculos = new PosiblesVinculos(
                tx,
                new PosiblesVinculosRepositorio(),
                coincidencias,
                accesos,
                new BitacoraDelSocio(),
                Reloj.delSistema());
        operador = usuario();
        socio = expedienteCompleto(operador);
        documento = String.valueOf(SECUENCIA.incrementAndGet() % 1_000_000_000L);
        declarar(socio, "Duena Verdadera Socios");
    }

    private void declarar(UUID negocio, String nombre) {
        cargar.declararBeneficiarios(
                negocio, List.of(beneficiario(nombre, documento, "100")), version(negocio), sesionDe(operador));
    }

    private UUID delEquipo(String nombres) {
        UUID u = usuario();
        accesos.nombres.put(u, nombres);
        return u;
    }

    private boolean interviene(UUID quien) {
        return coincidencias.intervino(socio, quien, sesionDe(quien));
    }

    private static UUID caso(UUID persona) {
        return UUID.fromString(uno("SELECT id FROM publicidad.posible_vinculo_negocio WHERE persona_id = ?", persona));
    }

    private PosiblesVinculos.Vista resolver(UUID persona, Estado decision, UUID quien) {
        return vinculos.resolver(caso(persona), decision, MOTIVO, sesionDe(quien));
    }

    private void rechaza(String codigo, UUID persona, Estado decision, UUID quien) {
        assertThatThrownBy(() -> resolver(persona, decision, quien))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo(codigo));
    }

    @Test
    @DisplayName(
            "Dado una persona del equipo que se llama igual que la dueña declarada · Cuando consulta antes que la dueña verdadera · Entonces cada una tiene su propio caso y ninguna decide hasta que Cumplimiento lo resuelva")
    void elHomonimoNoOcupaElLugarDeLaDuena() {
        UUID homonima = delEquipo("Duena Verdadera");
        UUID duena = delEquipo("Dueña VERDADERA");
        assertThat(interviene(homonima)).isTrue();
        assertThat(interviene(duena)).as("consulta despues de la homonima").isTrue();
        assertThat(caso(homonima)).isNotEqualTo(caso(duena));

        UUID oficial = usuario();
        resolver(homonima, Estado.OTRA_PERSONA, oficial);
        assertThat(interviene(homonima)).as("descartada, decide").isFalse();
        assertThat(interviene(duena)).as("lo de una no resuelve lo de la otra").isTrue();
        resolver(duena, Estado.MISMA_PERSONA, oficial);
        assertThat(interviene(duena)).isTrue();

        // Volver a declararla, con el mismo documento, no reabre lo resuelto.
        declarar(socio, "Verdadera Socios Duena");
        assertThat(interviene(homonima)).isFalse();
        assertThat(contar(
                        "SELECT count(*) FROM publicidad.posible_vinculo_negocio WHERE socio_comercial_id = ?", socio))
                .isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM comun.bitacora_evento WHERE entidad = 'posible_vinculo_negocio' AND actor_usuario_id = ?",
                        oficial))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "rechaza que la dueña confirmada decida en otro negocio que declare su documento, aunque escriban otro nombre")
    void laIdentidadEsElDocumento() {
        UUID duena = delEquipo("Duena Verdadera");
        interviene(duena);
        resolver(duena, Estado.MISMA_PERSONA, usuario());
        UUID otro = expedienteCompleto(operador);
        assertThat(coincidencias.intervino(otro, duena, sesionDe(duena))).isFalse();
        declarar(otro, "Nombre Mal Escrito");
        assertThat(coincidencias.intervino(otro, duena, sesionDe(duena))).isTrue();
    }

    @Test
    @DisplayName(
            "rechaza decidir a un nombre solo parecido recién cuando el caso confirma que es la dueña; antes no lo frena, y se ve que ya había decidido")
    void elParecidoNoFrena() {
        UUID parecida = delEquipo("Duenna Verdadera");
        assertThat(interviene(parecida)).isFalse();
        super.resolver(socio, "OBSERVAR", "Falta un dato de prueba", sesionDe(parecida));
        UUID oficial = usuario();
        assertThat(vinculos.listar(50, null, sesionDe(oficial)).items())
                .filteredOn(v -> v.caso().personaId().equals(parecida))
                .singleElement()
                .satisfies(v -> {
                    assertThat(v.caso().parecido()).isEqualTo(Parecido.PARECIDO);
                    assertThat(v.caso().yaDecidio()).isTrue();
                    assertThat(v.persona()).isEqualTo("Duenna Verdadera Socios");
                    assertThat(v.esSobreMi()).isFalse();
                });
        resolver(parecida, Estado.MISMA_PERSONA, oficial);
        assertThat(interviene(parecida)).isTrue();
        assertThat(vinculos.listar(50, null, sesionDe(oficial)).items())
                .noneMatch(v -> v.caso().personaId().equals(parecida));
        assertThat(vinculos.listar(50, null, sesionDe(parecida)).items())
                .as("quien es del caso se entera de como termino")
                .anySatisfy(v -> {
                    assertThat(v.esSobreMi()).isTrue();
                    assertThat(v.caso().estado()).isEqualTo(Estado.MISMA_PERSONA);
                });
    }

    @Test
    @DisplayName(
            "rechaza que resuelva el caso su persona, quien cargó el alta, alguien del negocio o quien se llama igual o parecido; también en la base")
    void quienNoResuelve() {
        UUID homonima = delEquipo("Duena Verdadera");
        interviene(homonima);
        UUID igual = delEquipo("Verdadera Duena");
        UUID parecida = delEquipo("Duenna Verdadera");
        UUID conAcceso = vinculado(socio, "VENTAS");
        for (UUID quien : List.of(homonima, operador, igual, parecida, conAcceso)) {
            rechaza("AP-CU143-15", homonima, Estado.OTRA_PERSONA, quien);
        }
        for (UUID quien : List.of(homonima, igual, parecida, conAcceso)) {
            assertThatThrownBy(() -> fixtura.execute(
                            "UPDATE publicidad.posible_vinculo_negocio SET estado = 'OTRA_PERSONA', resuelto_por = ?, motivo = ?, resuelto_en = now() WHERE id = ?",
                            quien,
                            MOTIVO,
                            caso(homonima)))
                    .hasMessageMatching("(?s).*(R-PUB-35|ck_posible_vinculo_negocio_resuelto).*");
        }
        assertThat(interviene(homonima)).isTrue();
        // Con el equipo entero trabado, alguien de afuera (el supervisor) los resuelve uno por uno y destraba al resto.
        UUID supervisor = usuario();
        resolver(igual, Estado.OTRA_PERSONA, supervisor);
        resolver(homonima, Estado.OTRA_PERSONA, igual);
        assertThat(interviene(homonima)).isFalse();
    }

    @Test
    @DisplayName("reintento: la misma decisión repetida contesta lo mismo; otra llega tarde y nada se reescribe")
    void unaSolaVez() {
        UUID homonima = delEquipo("Duena Verdadera");
        interviene(homonima);
        UUID oficial = usuario();
        resolver(homonima, Estado.OTRA_PERSONA, oficial);
        assertThat(resolver(homonima, Estado.OTRA_PERSONA, oficial).caso().estado())
                .isEqualTo(Estado.OTRA_PERSONA);
        rechaza("AP-CU143-17", homonima, Estado.MISMA_PERSONA, oficial);
        rechaza("AP-CU143-17", homonima, Estado.OTRA_PERSONA, usuario());
        assertThatThrownBy(() -> fixtura.execute(
                        "UPDATE publicidad.posible_vinculo_negocio SET motivo = 'Otro motivo de prueba' WHERE persona_id = ?",
                        homonima))
                .hasMessageContaining("R-PUB-35");
        assertThat(contar(
                        "SELECT count(*) FROM comun.bitacora_evento WHERE entidad = 'posible_vinculo_negocio' AND actor_usuario_id = ?",
                        oficial))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia: ocho consultas a la vez de la misma persona abren un solo caso, y ninguna la deja pasar")
    void unSoloCaso() {
        UUID homonima = delEquipo("Duena Verdadera");
        var todas = IntStream.range(0, 8)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> interviene(homonima)))
                .toList();
        assertThat(todas).allSatisfy(r -> assertThat(r.join()).isTrue());
        assertThat(contar("SELECT count(*) FROM publicidad.posible_vinculo_negocio WHERE persona_id = ?", homonima))
                .isEqualTo(1);
    }
}
