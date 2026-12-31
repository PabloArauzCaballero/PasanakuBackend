package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** La consulta de los envios fallidos contra la base real: que sale, en que orden, por paginas, y que no sale nunca. */
class EnviosFallidosRepositorioTest extends BaseDePruebaMensajeria {

    private static final String ERROR = "org.apache.kafka.common.errors.TimeoutException: clave=persona-de-prueba";

    private EnviosFallidos envios;

    @BeforeEach
    void sinRestos() {
        dsl.execute("DELETE FROM {0}", tabla());
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("dsl", dsl);
        envios = new EnviosFallidos(ESQUEMA, fabrica.getBeanProvider(DSLContext.class));
    }

    private static org.jooq.Table<?> tabla() {
        return DSL.table(DSL.name(ESQUEMA, "evento_dominio"));
    }

    private UUID fila(String estado, String error, int intentos, String cuando) {
        UUID caso = UUID.randomUUID();
        new Outbox(ESQUEMA)
                .emitir(
                        dsl,
                        new EventoDominio(
                                "prueba.envio", "prueba", caso, java.util.Map.of("n", "contenido-del-aviso"), caso));
        dsl.update(tabla())
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("ultimo_error", String.class), error)
                .set(DSL.field("intentos", Integer.class), intentos)
                .set(DSL.field("ocurrido_en", OffsetDateTime.class), OffsetDateTime.parse(cuando))
                .where(DSL.field("agregado_id").eq(caso))
                .execute();
        return dsl.fetchOne("SELECT id FROM {0} WHERE agregado_id = {1}", tabla(), DSL.val(caso))
                .get(0, UUID.class);
    }

    @Test
    @DisplayName("un envio fallido sale con su motivo en palabras y sin el contenido ni el texto del error")
    void correcto() {
        UUID fallido = fila("FALLIDO", ERROR, 10, "2026-12-01T10:00:00Z");

        var pagina = envios.pagina(null, 20);

        assertThat(pagina.hayMas()).isFalse();
        var envio = pagina.envios().getFirst();
        assertThat(pagina.envios()).hasSize(1);
        assertThat(envio.eventoId()).isEqualTo(fallido);
        assertThat(envio.tipo()).isEqualTo("prueba.envio");
        assertThat(envio.ocurridoEn().toInstant()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(envio.intentos()).isEqualTo(10);
        assertThat(envio.motivo()).isEqualTo("La cola de mensajes no respondió a tiempo o el destino no existe.");
        assertThat(pagina.toString()).doesNotContain("persona-de-prueba", "contenido-del-aviso", "kafka");
    }

    @Test
    @DisplayName("vacia: lo publicado y lo que nunca fallo no aparece")
    void limiteVacia() {
        fila("PUBLICADO", ERROR, 2, "2026-12-01T10:00:00Z");
        fila("PENDIENTE", null, 0, "2026-12-01T10:00:00Z");

        assertThat(envios.pagina(null, 20)).isEqualTo(new PaginaDeEnviosFallidos(List.of(), false));
    }

    @Test
    @DisplayName("por paginas: los mas viejos primero, con la misma fecha desempata el identificador, sin repetir")
    void limitePaginas() {
        var esperados = new ArrayList<UUID>();
        UUID nuevo = fila("PENDIENTE", ERROR, 1, "2026-12-03T10:00:00Z");
        esperados.add(fila("TOMADO", ERROR, 1, "2026-12-02T10:00:00Z"));
        esperados.add(fila("FALLIDO", ERROR, 1, "2026-12-02T10:00:00Z"));
        // PostgreSQL ordena los uuid por sus bytes: el texto en minusculas da el mismo orden.
        esperados.sort((a, b) -> a.toString().compareTo(b.toString()));
        esperados.add(nuevo);

        var primera = envios.pagina(null, 2);
        var ultima = envios.pagina(primera.envios().get(1).eventoId(), 2);

        assertThat(primera.hayMas()).isTrue();
        assertThat(ultima.hayMas()).isFalse();
        var vistos = new ArrayList<>(primera.envios());
        vistos.addAll(ultima.envios());
        assertThat(vistos).extracting(EnvioFallido::eventoId).containsExactlyElementsOf(esperados);
    }

    @Test
    @DisplayName("invalido: una marca que no existe devuelve una pagina vacia, no todo de nuevo")
    void invalidoMarcaDesconocida() {
        fila("FALLIDO", ERROR, 1, "2026-12-01T10:00:00Z");

        assertThat(envios.pagina(UUID.randomUUID(), 20)).isEqualTo(new PaginaDeEnviosFallidos(List.of(), false));
    }
}
