package bo.aportaya.plataforma.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El cupo se ocupa mientras se genera, nunca mientras alguien descarga. */
class TurnosDePdfTest {

    private static final Documento DOCUMENTO =
            new Documento("Extracto", List.of(), List.of(new Columna("Detalle", Tipo.TEXTO)), List.of());
    private static final Filas UNA = f -> f.accept(List.of("x"));

    private final AtomicLong ahora = new AtomicLong(System.nanoTime());
    private final TurnosDePdf turnos = new TurnosDePdf(ahora::get);

    private PdfDeDocumento de(UUID persona) {
        return new PdfDeDocumento(turnos, persona, 20, System::nanoTime);
    }

    private PdfDeDocumento deOtro() {
        return de(UUID.randomUUID());
    }

    private static ByteArrayOutputStream memoria() {
        return new ByteArrayOutputStream();
    }

    @Test
    @DisplayName("dos descargas que no avanzan no dejan sin PDF a un tercero, pero cada una no puede juntar otro")
    void laDescargaLentaNoOcupaTurno() throws Exception {
        var personas = List.of(UUID.randomUUID(), UUID.randomUUID());
        var descargando = new CountDownLatch(personas.size());
        var soltar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(personas.size())) {
            for (var persona : personas) {
                hilos.submit(() -> de(persona).escribir(DOCUMENTO, UNA, new OutputStream() {
                    @Override
                    public void write(int b) throws IOException {
                        write(new byte[] {(byte) b}, 0, 1);
                    }

                    @Override
                    public void write(byte[] b, int desde, int cuantos) throws IOException {
                        descargando.countDown();
                        try {
                            soltar.await();
                        } catch (InterruptedException e) {
                            throw new IOException(e);
                        }
                    }
                }));
            }
            assertThat(descargando.await(4, TimeUnit.SECONDS)).isTrue();

            var tercero = memoria();
            assertThatCode(() -> deOtro().escribir(DOCUMENTO, UNA, tercero)).doesNotThrowAnyException();
            assertThat(tercero.size()).isPositive();
            assertThatThrownBy(() -> de(personas.getFirst()).escribir(DOCUMENTO, UNA, memoria()))
                    .isInstanceOf(DemasiadosDocumentosALaVez.class)
                    .hasMessageContaining("Ya tenes un documento");
            soltar.countDown();
        }
    }

    @Test
    @DisplayName("inválido: con dos generándose, el tercero se rechaza sin escribir; al terminar hay lugar otra vez")
    void cupoDelServicio() {
        var tercero = memoria();
        deOtro().escribir(
                        DOCUMENTO,
                        uno -> deOtro().escribir(
                                        DOCUMENTO,
                                        dos -> assertThatThrownBy(() -> deOtro().escribir(DOCUMENTO, UNA, tercero))
                                                .isInstanceOf(DemasiadosDocumentosALaVez.class)
                                                .hasMessageContaining("otros documentos"),
                                        memoria()),
                        memoria());

        assertThat(tercero.size()).isZero();
        assertThatCode(() -> deOtro().escribir(DOCUMENTO, UNA, tercero)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("inválido: una persona no genera dos a la vez, y su segundo pedido no le quita el lugar a otra")
    void cupoPorPersona() {
        var persona = UUID.randomUUID();
        var deOtraPersona = memoria();
        de(persona)
                .escribir(
                        DOCUMENTO,
                        f -> {
                            assertThatThrownBy(() -> de(persona).escribir(DOCUMENTO, UNA, memoria()))
                                    .isInstanceOf(DemasiadosDocumentosALaVez.class)
                                    .hasMessageContaining("Ya tenes un documento");
                            deOtro().escribir(DOCUMENTO, UNA, deOtraPersona);
                        },
                        memoria());

        assertThat(deOtraPersona.size()).isPositive();
        assertThatCode(() -> de(persona).escribir(DOCUMENTO, UNA, memoria())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("inválido: pasado el tiempo máximo se corta, no se escribe nada y el turno se devuelve")
    void tiempoMaximo() {
        ahora.set(Long.MAX_VALUE - 5);
        var persona = UUID.randomUUID();
        var salida = memoria();
        var lento = new PdfDeDocumento(turnos, persona, 20, ahora::get);

        assertThatThrownBy(() -> lento.escribir(
                        DOCUMENTO,
                        f -> {
                            f.accept(List.of("a tiempo"));
                            ahora.addAndGet(PdfDeDocumento.TIEMPO_MAXIMO
                                    .plus(Duration.ofSeconds(1))
                                    .toNanos());
                            f.accept(List.of("tarde"));
                        },
                        salida))
                .isInstanceOf(GeneracionDemasiadoLenta.class)
                .hasMessageContaining("60 segundos");

        assertThat(salida.size()).isZero();
        assertThatCode(() -> de(persona).escribir(DOCUMENTO, UNA, salida)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("inválido: si la generación o el envío fallan, el turno se devuelve")
    void fallasDevuelvenElTurno() {
        var persona = UUID.randomUUID();
        var rota = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("se corto la conexion");
            }
        };
        for (int i = 0; i <= TurnosDePdf.A_LA_VEZ; i++) {
            assertThatThrownBy(() -> de(persona).escribir(DOCUMENTO, f -> f.accept(List.of()), memoria()))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> de(persona).escribir(DOCUMENTO, UNA, rota))
                    .isInstanceOf(java.io.UncheckedIOException.class);
        }
        assertThatCode(() -> de(persona).escribir(DOCUMENTO, UNA, memoria())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName(
            "señal cortada: a los 20 segundos la persona puede pedir otro, y la descarga vieja no le quita el turno nuevo")
    void seLiberaSolo() throws Exception {
        var persona = UUID.randomUUID();
        var bajando = new CountDownLatch(1);
        var cortar = new CountDownLatch(1);
        var trabada = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                write(new byte[] {(byte) b}, 0, 1);
            }

            @Override
            public void write(byte[] b, int desde, int cuantos) throws IOException {
                bajando.countDown();
                try {
                    cortar.await();
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
                throw new IOException("se corto la conexion");
            }
        };
        try (var hilos = Executors.newSingleThreadExecutor()) {
            var vieja = hilos.submit(() -> de(persona).escribir(DOCUMENTO, UNA, trabada));
            assertThat(bajando.await(4, TimeUnit.SECONDS)).isTrue();

            ahora.addAndGet(TurnosDePdf.MAXIMO_BAJANDO.toNanos());
            assertThatThrownBy(() -> de(persona).escribir(DOCUMENTO, UNA, memoria()))
                    .isInstanceOf(DemasiadosDocumentosALaVez.class);

            ahora.incrementAndGet();
            de(persona)
                    .escribir(
                            DOCUMENTO,
                            f -> {
                                cortar.countDown();
                                assertThatThrownBy(vieja::get).hasRootCauseMessage("se corto la conexion");
                                assertThatThrownBy(() -> de(persona).escribir(DOCUMENTO, UNA, memoria()))
                                        .as("el que termina tarde no suelta el turno nuevo")
                                        .isInstanceOf(DemasiadosDocumentosALaVez.class);
                                f.accept(List.of("x"));
                            },
                            memoria());
        }
    }

    @Test
    @DisplayName(
            "límite: con tres descargas vivas la cuarta se rechaza aunque todas hayan vencido; al terminar una hay lugar")
    void topeDeDescargasVivas() {
        var persona = UUID.randomUUID();
        bajandoOtra(persona, TurnosDePdf.VIVAS_POR_PERSONA, () -> {
            assertThatThrownBy(() -> de(persona).escribir(DOCUMENTO, UNA, memoria()))
                    .isInstanceOf(DemasiadosDocumentosALaVez.class);
            assertThatCode(() -> deOtro().escribir(DOCUMENTO, UNA, memoria()))
                    .as("a otra persona no le afecta")
                    .doesNotThrowAnyException();
        });
        bajandoOtra(persona, TurnosDePdf.VIVAS_POR_PERSONA - 1, () -> assertThatCode(
                        () -> de(persona).escribir(DOCUMENTO, UNA, memoria()))
                .as("terminaron todas y se abrieron dos")
                .doesNotThrowAnyException());
    }

    /** Deja {@code cuantas} descargas de esa persona vivas y vencidas mientras corre {@code conTodas}. */
    private void bajandoOtra(UUID persona, int cuantas, Runnable conTodas) {
        if (cuantas == 0) {
            conTodas.run();
            return;
        }
        turnos.unoPorPersona(persona, empiezaABajar -> {
            empiezaABajar.run();
            ahora.addAndGet(TurnosDePdf.MAXIMO_BAJANDO.toNanos() + 1);
            bajandoOtra(persona, cuantas - 1, conTodas);
            return null;
        });
    }
}
