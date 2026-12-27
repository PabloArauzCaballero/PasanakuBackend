package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-230 · R-CTB-26: un caso lo cierra otra persona, y solo cuando el control ya da igual. */
class CU230CasoTest extends BaseDelControlContable {

    private static final String EXPLICACION = "Falto el asiento de una recarga de prueba.";

    private UUID quienExplica;
    private UUID otraPersona;

    @BeforeEach
    void personas() {
        var billeteras = new FixturaDeBilletera(dsl);
        quienExplica = billeteras.usuario();
        otraPersona = billeteras.usuario();
    }

    private void conUnCaso(BiConsumer<DSLContext, UUID> prueba) {
        coincidiendo(d -> {
            asiento(d, "1.1.01", "2.1.01", "10.00");
            correr(d, PRIMERA);
            correr(d, SEGUNDA);
            UUID caso = d.fetchSingle(
                            "SELECT id FROM nucleo_financiero.caso_contable WHERE clave = 'PERSONAS' AND moneda = 'BOB' AND estado = 'ABIERTO'")
                    .get(0, UUID.class);
            prueba.accept(d, caso);
        });
    }

    private void explicar(DSLContext d, UUID caso) {
        comoServicio(d, () -> {
            casos(d).explicar(caso, EXPLICACION, persona(quienExplica));
            return null;
        });
    }

    private void cerrar(DSLContext d, UUID caso, UUID quien) {
        comoServicio(d, () -> {
            casos(d).cerrar(caso, persona(quien));
            return null;
        });
    }

    private void devolver(DSLContext d, UUID caso, UUID quien) {
        comoServicio(d, () -> {
            casos(d).devolver(caso, "Falta decir cual asiento.", persona(quien));
            return null;
        });
    }

    private void corregir(DSLContext d) {
        asiento(d, "2.1.01", "1.1.01", "10.00");
        correr(d, SEGUNDA.plus(Duration.ofHours(23)));
    }

    private static void rechazaCon(String codigo, ThrowingCallable que) {
        assertThatThrownBy(que).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().toString())
                .contains(codigo));
    }

    private static String pasos(DSLContext d, UUID caso) {
        return String.join(
                " ",
                d.fetch(
                                "SELECT paso FROM nucleo_financiero.paso_caso_contable WHERE caso_contable_id = ? ORDER BY ocurrido_en",
                                caso)
                        .getValues("paso", String.class));
    }

    @Test
    @DisplayName("cuadre: se explica, se corrige y lo cierra otra persona: queda el recorrido y la alarma lo descuenta")
    void recorridoCompleto() {
        conUnCaso((d, caso) -> {
            int antes = (int) alarmaDelControl(d).get(0);
            explicar(d, caso);
            corregir(d);
            cerrar(d, caso, otraPersona);

            assertThat(pasos(d, caso)).isEqualTo("ABIERTO EXPLICADO CERRADO");
            assertThat(alarmaDelControl(d).get(0)).isEqualTo(antes - 1);
        });
    }

    @Test
    @DisplayName(
            "Dado un caso explicado por una persona · Cuando esa misma persona intenta cerrarlo · Entonces se rechaza con ES_LA_MISMA_PERSONA")
    void laMismaPersona() {
        conUnCaso((d, caso) -> {
            explicar(d, caso);
            corregir(d);
            rechazaCon("230-03", () -> casos(d).cerrar(caso, persona(quienExplica)));
            rechazaCon("230-03", () -> casos(d).devolver(caso, "Me la devuelvo yo.", persona(quienExplica)));
        });
    }

    @Test
    @DisplayName(
            "Dado un caso explicado y una diferencia que sigue · Cuando otra persona intenta cerrarlo · Entonces se rechaza con LA_DIFERENCIA_SIGUE")
    void sigueDistinto() {
        conUnCaso((d, caso) -> {
            explicar(d, caso);
            rechazaCon("230-04", () -> casos(d).cerrar(caso, persona(otraPersona)));
        });
    }

    @Test
    @DisplayName(
            "reintento: devuelto vuelve a abierto, la explicacion anterior no se pierde y se puede explicar de nuevo")
    void devuelto() {
        conUnCaso((d, caso) -> {
            explicar(d, caso);
            devolver(d, caso, otraPersona);
            explicar(d, caso);

            assertThat(pasos(d, caso)).isEqualTo("ABIERTO EXPLICADO DEVUELTO EXPLICADO");
            assertThat(d.fetch(
                            "SELECT nota FROM nucleo_financiero.paso_caso_contable WHERE caso_contable_id = ? AND nota IS NOT NULL",
                            caso))
                    .hasSize(3);
        });
    }

    @Test
    @DisplayName("reintento: explicar dos veces, o cerrar uno abierto o ya cerrado, avisa que cambio y no agrega pasos")
    void yaCambio() {
        conUnCaso((d, caso) -> {
            rechazaCon("230-02", () -> casos(d).cerrar(caso, persona(otraPersona)));
            explicar(d, caso);
            rechazaCon("230-02", () -> casos(d).explicar(caso, EXPLICACION, persona(otraPersona)));
            corregir(d);
            cerrar(d, caso, otraPersona);
            rechazaCon("230-02", () -> casos(d).cerrar(caso, persona(otraPersona)));
            assertThat(pasos(d, caso)).isEqualTo("ABIERTO EXPLICADO CERRADO");
            rechazaCon("230-01", () -> casos(d).cerrar(UUID.randomUUID(), persona(otraPersona)));
        });
    }

    @Test
    @DisplayName("cuadre: una diferencia que vuelve despues de cerrada abre un caso nuevo")
    void vuelve() {
        conUnCaso((d, caso) -> {
            explicar(d, caso);
            corregir(d);
            cerrar(d, caso, otraPersona);
            asiento(d, "1.1.01", "2.1.01", "3.00");
            correr(d, SEGUNDA.plus(Duration.ofHours(24)));
            correr(d, SEGUNDA.plus(Duration.ofHours(25)));
            assertThat(casosDe(d, "MASA", "PERSONAS")).containsExactly("CERRADO 10.00", "ABIERTO 3.00");
        });
    }

    /** Sin pasar por la aplicacion: la base sola. */
    @Test
    @DisplayName(
            "rechaza en la base (R-CTB-26): la misma persona, un cierre sin control en igual, un caso sin diferencia y editar su origen")
    void laBaseSola() {
        String cierre =
                """
                UPDATE nucleo_financiero.caso_contable SET estado = 'CERRADO', cerrado_en = now(), cerrado_por = '%s'
                 WHERE id = '%s'
                """;
        conUnCaso((d, caso) -> {
            explicar(d, caso);
            rechaza(d, cierre.formatted(otraPersona, caso), "todavía no da igual");
            corregir(d);
            rechaza(d, cierre.formatted(quienExplica, caso), "ck_caso_contable_cerrado");
            rechaza(
                    d,
                    "UPDATE nucleo_financiero.caso_contable SET diferencia_al_abrir = 0 WHERE id = '%s'"
                            .formatted(caso),
                    "no se edita");
            rechaza(
                    d,
                    """
                    INSERT INTO nucleo_financiero.caso_contable (id, control_contable_id, comparacion, clave, moneda,
                           diferencia_al_abrir, estado, abierto_en)
                    SELECT gen_random_uuid(), id, 'MASA', 'GRUPOS', 'BOB', 1, 'ABIERTO', now()
                      FROM nucleo_financiero.control_contable ORDER BY corrido_en DESC LIMIT 1
                    """,
                    "diferencia confirmada");
        });
    }

    private void rechaza(DSLContext d, String sql, String motivo) {
        d.execute("SAVEPOINT antes");
        assertThatThrownBy(() -> d.execute(sql))
                .satisfies(e -> assertThat(raizDe(e)).contains(motivo));
        d.execute("ROLLBACK TO SAVEPOINT antes");
    }
}
