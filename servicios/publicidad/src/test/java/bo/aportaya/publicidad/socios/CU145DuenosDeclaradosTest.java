package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 190 · quien es o fue dueno declarado de un negocio, por documento o por nombre. PostgreSQL real con el rol real; kyc e
 * identidad son dobles declarados (sus tres niveles, en {@link DoblesDeSocios}).
 */
class CU145DuenosDeclaradosTest extends BaseDeSocios {

    private final UUID consulta = usuario();

    private boolean vinculado(UUID socio, UUID persona) {
        return vinculos.vinculado(socio, persona, 12, "10.0.0.7", sesionDe(consulta));
    }

    /** El negocio de la fixtura declara a «Persona Duena», documento 1000001. */
    private UUID socio() {
        return expedienteCompleto(usuario());
    }

    private void declarar(UUID socio, BeneficiarioFinal... duenos) {
        cargar.declararBeneficiarios(socio, List.of(duenos), version(socio), sesionDe(usuario()));
    }

    private void noSePuedeSaber(UUID socio, UUID persona) {
        assertThatThrownBy(() -> vinculado(socio, persona)).isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
            assertThat(e.estado()).isEqualTo(503);
            assertThat(e.codigo()).isEqualTo("AP-CU143-08");
        });
    }

    private List<String> rastroDe(UUID persona) {
        return fixtura.fetch(
                        """
                        SELECT to_jsonb(r)::text FROM comun.registro_acceso_datos r
                         WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
                        """,
                        consulta,
                        persona)
                .map(f -> f.get(0, String.class));
    }

    @Test
    @DisplayName(
            "Dado un negocio con un dueño declarado "
                    + "· Cuando se pregunta por esa persona, aunque ya la hayan sustituido · Entonces es parte del negocio por su documento, y otra persona no")
    void porDocumento() {
        UUID socio = socio();
        UUID duena = usuario();
        documentosEnKyc.documentos.put(duena, "1000001");
        UUID otra = usuario();
        documentosEnKyc.documentos.put(otra, "2000002");
        assertThat(vinculado(socio, duena)).isTrue();
        assertThat(vinculado(socio, otra)).isFalse();

        declarar(socio, beneficiario("Alguien Nuevo", "3000003", "100"));
        assertThat(vinculado(socio, duena)).as("ya no figura, pero fue dueña").isTrue();
        assertThat(documentosEnKyc.pedidos.getLast()).containsExactlyInAnyOrder("1000001", "3000003");
    }

    @Test
    @DisplayName(
            "Dado un dueño declarado con un dígito cambiado en su documento "
                    + "· Cuando se pregunta por alguien con el mismo nombre · Entonces es parte del negocio; con un nombre solo parecido, no")
    void porNombre() {
        UUID socio = socio();
        UUID mismoNombre = usuario();
        documentosEnKyc.documentos.put(mismoNombre, "1000002");
        accesos.nombres.put(mismoNombre, List.of("PERSONA", "Dueña"));
        UUID parecido = usuario();
        documentosEnKyc.documentos.put(parecido, "4000004");
        accesos.nombres.put(parecido, List.of("Persona", "Duenas"));

        assertThat(vinculado(socio, mismoNombre)).isTrue();
        assertThat(vinculado(socio, parecido)).isFalse();
    }

    @Test
    @DisplayName(
            "Dada una persona sin documento que se pueda comparar "
                    + "· Cuando se pregunta si es parte del negocio · Entonces decide el nombre, y no se la da por ajena sin mirarlo")
    void sinDocumentoComparable() {
        UUID socio = socio();
        UUID sinDocumento = usuario();
        assertThat(vinculado(socio, sinDocumento)).isFalse();
        accesos.nombres.put(sinDocumento, List.of("Persona", "Duena"));
        assertThat(vinculado(socio, sinDocumento)).isTrue();
    }

    @Test
    @DisplayName("rechaza contestar que no si kyc o identidad no responden (503), y no deja escrita una respuesta")
    void dependenciaCaida() {
        UUID socio = socio();
        UUID persona = usuario();
        documentosEnKyc.documentos.put(persona, "2000002");
        documentosEnKyc.caido = true;
        noSePuedeSaber(socio, persona);
        documentosEnKyc.caido = false;
        accesos.caida = true;
        noSePuedeSaber(socio, persona);
        assertThat(rastroDe(persona)).isEmpty();

        documentosEnKyc.documentos.put(persona, "1000001");
        assertThat(vinculado(socio, persona)).as("el documento ya alcanza").isTrue();
    }

    @Test
    @DisplayName("rechaza a tiempo si kyc se queda colgado: antes de los 2 segundos que espera quien pregunta")
    void kycColgado() {
        UUID socio = socio();
        UUID persona = usuario();
        var soltar = new CountDownLatch(1);
        documentosEnKyc.demora = () -> {
            try {
                soltar.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        long desde = System.nanoTime();
        try {
            noSePuedeSaber(socio, persona);
            assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - desde)).isBetween(1_400L, 2_000L);
            accesos.nombres.put(persona, List.of("Persona", "Duena"));
            assertThat(vinculado(socio, persona))
                    .as("el nombre alcanza aunque kyc no conteste")
                    .isTrue();
        } finally {
            soltar.countDown();
        }
    }

    @Test
    @DisplayName("Dado un negocio con más dueños declarados de los que entran en un pedido "
            + "· Cuando se pregunta por el último de la lista · Entonces se compara con todos y es parte del negocio")
    void muchosDuenos() {
        UUID socio = socio();
        for (int tanda = 0; tanda < 6; tanda++) {
            int base = 5_000_000 + tanda * 100;
            declarar(
                    socio,
                    IntStream.range(0, 4)
                            .mapToObj(n -> beneficiario("Socio " + (char) ('A' + n) + "xx", "" + (base + n), "25"))
                            .toArray(BeneficiarioFinal[]::new));
        }
        UUID persona = usuario();
        documentosEnKyc.documentos.put(persona, "5000502");
        assertThat(vinculado(socio, persona)).isTrue();
        assertThat(documentosEnKyc.pedidos.getLast()).hasSize(25);
    }

    @Test
    @DisplayName(
            "Dada una persona que ya es parte por su vínculo y otra que no lo es "
                    + "· Cuando se pregunta por cada una · Entonces queda una fila de rastro por respuesta, sin nombres ni documentos, y por la primera no se consulta a kyc")
    void rastro() {
        UUID socio = socio();
        UUID legal = UUID.fromString(
                uno("SELECT representante_legal_id::text FROM publicidad.socio_comercial WHERE id = ?", socio));
        assertThat(vinculado(socio, legal)).isTrue();
        assertThat(documentosEnKyc.pedidos).isEmpty();
        UUID ajena = usuario();
        assertThat(vinculado(socio, ajena)).isFalse();

        assertThat(rastroDe(legal)).singleElement().asString().contains("VINCULADO", socio.toString(), "10.0.0.7");
        assertThat(rastroDe(ajena))
                .singleElement()
                .asString()
                .contains("NO_VINCULADO")
                .doesNotContain("1000001", "Duena");
    }

    @Test
    @DisplayName(
            "rechaza (R-PUB-35) editar o borrar un representante anterior; cada reemplazo deja una fila y repetirlo, ninguna")
    void representantesAnteriores() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        UUID primero = UUID.fromString(
                uno("SELECT representante_legal_id::text FROM publicidad.socio_comercial WHERE id = ?", socio));
        UUID segundo = usuario();
        identidad.niveles.put(segundo, "INTERMEDIO");
        designar(socio, segundo, sesionDe(operador));
        designar(socio, segundo, sesionDe(operador));

        String filas = "SELECT count(*) FROM publicidad.representante_legal_anterior WHERE socio_comercial_id = ?";
        assertThat(contar(filas, socio)).isEqualTo(1);
        assertThat(uno(
                        "SELECT representante_id::text FROM publicidad.representante_legal_anterior WHERE socio_comercial_id = ?",
                        socio))
                .isEqualTo(primero.toString());
        for (String cambio : List.of(
                "UPDATE publicidad.representante_legal_anterior SET reemplazado_en = now()",
                "DELETE FROM publicidad.representante_legal_anterior")) {
            assertThatThrownBy(() -> dsl.execute(cambio)).as("el servicio").isInstanceOf(RuntimeException.class);
            assertThatThrownBy(() -> fixtura.execute(cambio))
                    .as("ni la duena de la base")
                    .isInstanceOf(RuntimeException.class);
        }
        assertThat(contar(filas, socio)).isEqualTo(1);
    }
}
