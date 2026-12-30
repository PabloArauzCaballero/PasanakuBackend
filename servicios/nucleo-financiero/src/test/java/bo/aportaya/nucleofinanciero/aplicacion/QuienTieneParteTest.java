package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 188 · lo que se pregunta para una firma tiene un tope para todas las preguntas juntas. */
class QuienTieneParteTest {

    private static final UUID NEGOCIO = UUID.randomUUID();
    private static final UUID PERSONA = UUID.randomUUID();

    @Test
    @DisplayName("correcto · pregunta una vez por persona y negocio")
    void unaVez() {
        var preguntas = new AtomicInteger();
        var parte = new QuienTieneParte(
                (negocio, persona) -> {
                    preguntas.incrementAndGet();
                    return PERSONA.equals(persona) ? Vinculo.PARTE : Vinculo.AJENA;
                },
                Duration.ofSeconds(10));

        assertThat(parte.en(NEGOCIO, PERSONA)).isTrue();
        assertThat(parte.en(NEGOCIO, PERSONA)).isTrue();
        assertThat(parte.en(NEGOCIO, UUID.randomUUID())).isFalse();
        assertThat(preguntas).hasValue(2);
    }

    @Test
    @DisplayName("limite · pasado el tope no pregunta mas: no se firma, y lo ya sabido sigue valiendo")
    void tope() {
        var preguntas = new AtomicInteger();
        var parte = new QuienTieneParte(
                (negocio, persona) -> {
                    preguntas.incrementAndGet();
                    // publicidad lenta: parkNanos puede volver antes de tiempo
                    long fin = System.nanoTime() + Duration.ofMillis(300).toNanos();
                    while (System.nanoTime() - fin < 0) {
                        LockSupport.parkNanos(fin - System.nanoTime());
                    }
                    return Vinculo.AJENA;
                },
                Duration.ofMillis(200));
        assertThat(parte.en(NEGOCIO, PERSONA)).isFalse();

        assertThatThrownBy(() -> parte.en(UUID.randomUUID(), PERSONA))
                .isInstanceOf(ServicioNoDisponible.class)
                .hasMessageContaining("menos retiros");
        assertThat(parte.en(NEGOCIO, PERSONA)).isFalse();
        assertThat(preguntas).hasValue(1);
    }

    @Test
    @DisplayName("invalido · sin respuesta, o con un error, no se sabe: no se firma")
    void noSeSabe() {
        var calla = new QuienTieneParte((negocio, persona) -> Vinculo.NO_SE_SABE, Duration.ofSeconds(10));
        var rompe = new QuienTieneParte(
                (negocio, persona) -> {
                    throw new IllegalStateException("caida");
                },
                Duration.ofSeconds(10));
        assertThatThrownBy(() -> calla.en(NEGOCIO, PERSONA)).isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> rompe.en(NEGOCIO, PERSONA)).isInstanceOf(ServicioNoDisponible.class);
    }

    @Test
    @DisplayName("invalido · sin la declaracion no firma, y el rechazo dice como seguir (AP-CU11-29)")
    void faltaDeclarar() {
        var parte = new QuienTieneParte((negocio, persona) -> Vinculo.FALTA_DECLARACION, Duration.ofSeconds(10));
        assertThatThrownBy(() -> parte.en(NEGOCIO, PERSONA))
                .isInstanceOfSatisfying(
                        bo.aportaya.plataforma.dominio.ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU11-29"));
        assertThat(parte.estado(NEGOCIO, PERSONA)).isEqualTo(Vinculo.FALTA_DECLARACION);
    }
}
