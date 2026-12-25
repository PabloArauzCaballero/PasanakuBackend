package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos;
import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.PropuestaDePolitica;
import bo.aportaya.notificaciones.infraestructura.PropuestaDePoliticaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-181 · el descanso y el tope se cambian entre dos (R-NOT-10), con el rol {@code svc_notificaciones}. */
class CU181PoliticaDeDosTest extends BaseDeCampanas {

    /** Lo que R5 pudo hacer con una sola persona: un minuto de descanso y treinta avisos por dia. */
    private static final PoliticaDeMarketing SIN_LIMITES =
            new PoliticaDeMarketing(LocalTime.of(12, 0), LocalTime.of(12, 1), 30, 1, false);

    private CambiarPoliticaDeAvisos politica;

    @BeforeEach
    void armarPolitica() {
        politica = new CambiarPoliticaDeAvisos(
                datos, campanas, new PropuestaDePoliticaRepositorio(), new Outbox("notificaciones"), reloj);
    }

    private <T> T enTransaccion(Supplier<T> paso) {
        return new TransactionTemplate(transacciones).execute(t -> paso.get());
    }

    private PropuestaDePolitica propuesta(ContextoSesion quien) {
        return enTransaccion(() -> politica.proponer(SIN_LIMITES, UUID.randomUUID(), quien))
                .pendiente()
                .orElseThrow();
    }

    private int filas(String tabla) {
        return fixtura.fetchCount(org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("notificaciones", tabla)));
    }

    private int rige() {
        return enTransaccion(() -> politica.ver(autora)).politica().maximoEnvios();
    }

    @Test
    @DisplayName(
            "Dado un cambio de horario o de tope · Cuando lo aprueba otra persona · Entonces rige desde ese momento y la política anterior no se borra")
    void dosPersonas() {
        var p = propuesta(autora);
        assertThat(rige()).as("propuesto no es vigente").isEqualTo(2);

        var despues = enTransaccion(() -> politica.aprobar(p.id(), revisor));
        assertThat(despues.politica().maximoEnvios()).isEqualTo(30);
        assertThat(despues.politica().provisoria()).isFalse();
        assertThat(despues.pendiente()).isEmpty();
        assertThat(filas("politica_marketing")).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un cambio de horario o de tope · Cuando lo quiere aprobar quien lo pidió · Entonces responde MISMA_PERSONA y sigue rigiendo lo de antes")
    void unaSola() {
        var p = propuesta(revisor);
        assertThatThrownBy(() -> enTransaccion(() -> politica.aprobar(p.id(), revisor)))
                .hasMessageContaining("otra persona");
        assertThat(rige()).isEqualTo(2);
        assertThat(filas("politica_marketing")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R-NOT-10 · la base no deja regir una politica de una sola persona, ni otra que la aprobada")
    void laBaseTambien() {
        var p = propuesta(autora);
        String directa =
                """
                INSERT INTO notificaciones.politica_marketing
                    (descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, definida_por, aprobada_por,
                     propuesta_id, vigente_desde)
                VALUES ('12:00', '12:01', ?, 1, false, ?, ?, ?, now())
                """;
        UUID autor = autora.usuarioId();
        UUID otro = revisor.usuarioId();
        // Sin propuesta; con la propuesta sin aprobar; y firmada por la misma persona.
        assertThatThrownBy(() -> en(dsl -> dsl.execute(directa, 30, null, null, null)))
                .hasStackTraceContaining("R-NOT-10");
        assertThatThrownBy(() -> en(dsl -> dsl.execute(directa, 30, autor, otro, p.id())))
                .hasStackTraceContaining("R-NOT-10");
        assertThatThrownBy(
                        () -> en(
                                dsl -> dsl.execute(
                                        "UPDATE notificaciones.propuesta_politica_marketing SET estado = 'APROBADA', revisada_por = propuesta_por, revisada_en = now()")))
                .hasStackTraceContaining("ck_propuesta_politica_cuatro_ojos");
        // Cambiar lo propuesto despues de que alguien lo leyo.
        assertThatThrownBy(() -> en(
                        dsl -> dsl.execute("UPDATE notificaciones.propuesta_politica_marketing SET ventana_dias = 90")))
                .hasStackTraceContaining("R-NOT-10");
        assertThat(rige()).isEqualTo(2);

        enTransaccion(() -> politica.aprobar(p.id(), revisor));
        // Aprobada, pero con otro numero.
        assertThatThrownBy(() -> en(dsl -> dsl.execute(directa, 29, autor, otro, p.id())))
                .hasStackTraceContaining("R-NOT-10");
    }

    @Test
    @DisplayName("Dado un cambio que espera aprobación · Cuando se pide otro · Entonces responde YA_HAY_UN_CAMBIO")
    void deAUno() {
        UUID clave = UUID.randomUUID();
        enTransaccion(() -> politica.proponer(SIN_LIMITES, clave, autora));
        enTransaccion(() -> politica.proponer(SIN_LIMITES, clave, autora));
        assertThat(filas("propuesta_politica_marketing"))
                .as("el reintento no agrega")
                .isEqualTo(1);
        assertThatThrownBy(() -> enTransaccion(() -> politica.proponer(SIN_LIMITES, UUID.randomUUID(), revisor)))
                .hasMessageContaining("Ya hay un cambio");
        assertThatThrownBy(() -> enTransaccion(() -> politica.proponer(SIN_LIMITES, clave, revisor)))
                .hasMessageContaining("Ya hay un cambio");
    }

    @Test
    @DisplayName(
            "Dado un cambio que espera aprobación · Cuando se lo descarta · Entonces no rige, no se puede aprobar después y se puede pedir otro")
    void descartar() {
        var p = propuesta(autora);
        enTransaccion(() -> politica.rechazar(p.id(), autora));
        assertThatThrownBy(() -> enTransaccion(() -> politica.aprobar(p.id(), revisor)))
                .hasMessageContaining("ya se decidio");
        assertThatThrownBy(() -> enTransaccion(() -> politica.rechazar(UUID.randomUUID(), revisor)))
                .hasMessageContaining("no existe");
        assertThat(rige()).isEqualTo(2);
        assertThat(propuesta(revisor).id()).isNotEqualTo(p.id());
    }

    @Test
    @DisplayName("reintento: volver a sembrar despues de un cambio aprobado no falla ni deshace el cambio")
    void resembrar() throws Exception {
        var raiz = java.nio.file.Path.of("").toAbsolutePath();
        while (!java.nio.file.Files.isDirectory(raiz.resolve("sql/60_semillas"))) {
            raiz = raiz.getParent();
        }
        String semilla = java.nio.file.Files.readString(
                        raiz.resolve("sql/60_semillas/36-politica-de-campanas-push.sql"))
                .replace("INTO politica_marketing", "INTO notificaciones.politica_marketing");
        fixtura.execute("TRUNCATE notificaciones.politica_marketing");
        fixtura.execute(semilla);
        assertThat(rige()).isEqualTo(2);
        var p = propuesta(autora);
        enTransaccion(() -> politica.aprobar(p.id(), revisor));

        fixtura.execute(semilla);
        assertThat(filas("politica_marketing")).isEqualTo(2);
        assertThat(rige()).isEqualTo(30);
    }

    @Test
    @DisplayName("concurrencia: dos personas aprueban a la vez y rige una sola fila nueva")
    void aLaVez() throws Exception {
        var p = propuesta(autora);
        var barrera = new CyclicBarrier(2);
        Callable<Boolean> uno = () -> {
            var quien = operador();
            barrera.await();
            try {
                enTransaccion(() -> politica.aprobar(p.id(), quien));
                return true;
            } catch (RuntimeException perdio) {
                return false;
            }
        };
        int ganaron = 0;
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var r : hilos.invokeAll(List.of(uno, uno))) {
                ganaron += r.get() ? 1 : 0;
            }
        }
        assertThat(ganaron).isEqualTo(1);
        assertThat(filas("politica_marketing")).isEqualTo(2);
    }
}
