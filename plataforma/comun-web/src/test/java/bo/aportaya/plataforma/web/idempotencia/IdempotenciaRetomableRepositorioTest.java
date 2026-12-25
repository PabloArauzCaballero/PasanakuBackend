package bo.aportaya.plataforma.web.idempotencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La reserva corta de una operacion retomable: quien la pierde no toca la del que sigue. */
class IdempotenciaRetomableRepositorioTest extends BaseIdempotenciaRepositorioTest {

    private static final String COMPRAR = "POST /compras";
    private static final Duration PLAZO = Duration.ofMinutes(1);

    private final ContextoSesion ctx = ctxDe(usuarioReal());
    private final ClaveIdempotencia clave = claveNueva("compra");
    private final String cuerpo = hash("cuerpo-a");

    private UUID reservar() {
        return idempotencia.exigirRetomable(dsl, ctx, COMPRAR, clave, cuerpo, PLAZO);
    }

    /** El plazo lo mide la base: se le corre la fila, no el reloj. */
    private void pasa(String intervalo) {
        dsl.execute(
                "UPDATE nucleo_financiero.respuesta_idempotente SET registrada_en = registrada_en - ?::interval, expira_en = expira_en - ?::interval WHERE clave_idempotencia = ?",
                intervalo,
                intervalo,
                clave.valor());
    }

    @Test
    @DisplayName("reintento: en proceso dentro del plazo, la retoma despues, y la respuesta guardada dura entera")
    void retoma() {
        UUID primero = reservar();
        pasa("50 seconds");
        assertThatThrownBy(this::reservar).isInstanceOf(IdempotenciaEnProceso.class);
        pasa("11 seconds");
        UUID segundo = reservar();
        assertThat(segundo).isNotEqualTo(primero);
        assertThat(idempotencia.guardarRespuesta(dsl, segundo, 201, "{\"id\":1}"))
                .isTrue();
        pasa("23 hours");
        assertThatThrownBy(this::reservar).isInstanceOf(OperacionRepetida.class);
        assertThat(filasCon(clave)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza que quien perdio la reserva guarde su respuesta o suelte la del que la retomo")
    void quienPerdioNoEscribe() {
        UUID lento = reservar();
        pasa("61 seconds");
        UUID nuevo = reservar();

        assertThat(idempotencia.liberar(dsl, lento)).isFalse();
        assertThat(idempotencia.guardarRespuesta(dsl, lento, 201, "{\"de\":\"lento\"}"))
                .isFalse();
        assertThatThrownBy(this::reservar).as("sigue siendo del nuevo").isInstanceOf(IdempotenciaEnProceso.class);
        assertThat(idempotencia.loQueQuedo(dsl, ctx, COMPRAR, clave)).isInstanceOf(IdempotenciaEnProceso.class);

        assertThat(idempotencia.guardarRespuesta(dsl, nuevo, 201, "{\"de\":\"nuevo\"}"))
                .isTrue();
        assertThat(idempotencia.loQueQuedo(dsl, ctx, COMPRAR, clave))
                .isInstanceOfSatisfying(
                        OperacionRepetida.class, r -> assertThat(r.cuerpo()).contains("nuevo"));
    }

    @Test
    @DisplayName("concurrencia: veinte reintentos al vencer el plazo, la toma uno solo")
    void unaSolaGana() throws Exception {
        reservar();
        pasa("61 seconds");
        var tareas = new ArrayList<Callable<UUID>>();
        for (int i = 0; i < 20; i++) {
            tareas.add(this::reservar);
        }
        int ganaron = 0;
        try (var hilos = Executors.newFixedThreadPool(20)) {
            for (var f : hilos.invokeAll(tareas)) {
                try {
                    f.get();
                    ganaron++;
                } catch (ExecutionException perdio) {
                    assertThat(perdio.getCause()).isInstanceOf(IdempotenciaEnProceso.class);
                }
            }
        }
        assertThat(ganaron).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza otro cuerpo con la misma clave aunque la reserva haya vencido")
    void otroCuerpo() {
        reservar();
        pasa("61 seconds");
        assertThatThrownBy(() -> idempotencia.exigirRetomable(dsl, ctx, COMPRAR, clave, hash("cuerpo-b"), PLAZO))
                .isInstanceOf(IdempotenciaConflicto.class);
    }

    @Test
    @DisplayName("limite: una operacion no declarada sigue en proceso a las 23 horas")
    void lasDemasNoCambian() {
        idempotencia.exigirNueva(dsl, ctx, COMPRAR, clave, cuerpo);
        pasa("23 hours");
        assertThatThrownBy(() -> idempotencia.exigirNueva(dsl, ctx, COMPRAR, clave, cuerpo))
                .isInstanceOf(IdempotenciaEnProceso.class);
    }

    @Test
    @DisplayName("rechaza arrancar con un plazo de cero")
    void plazoInvalido() {
        assertThatThrownBy(() -> new AjustesDeIdempotencia(Set.of(), Set.of(), Duration.ZERO))
                .isInstanceOf(IllegalStateException.class);
    }
}
