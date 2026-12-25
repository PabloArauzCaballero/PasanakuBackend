package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153AutenticarSocket;
import bo.aportaya.conversaciones.aplicacion.tiempo_real.CU153EmitirBoleto;
import bo.aportaya.conversaciones.dominio.tiempo_real.Boleto;
import bo.aportaya.conversaciones.infraestructura.tiempo_real.BoletoRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/** CU-153 · el boleto del WebSocket contra PostgreSQL real (R-CHT-07). Datos SINTETICOS. */
class CU153BoletoTest extends BaseDeTiempoReal {

    private final RelojMovible reloj = new RelojMovible();
    private final ListaDeRevocaciones revocaciones = new ListaDeRevocaciones();
    private CU153EmitirBoleto emision;
    private CU153AutenticarSocket autenticacion;
    private UUID usuario;
    private UUID sesion;

    @BeforeEach
    void preparar() {
        var repositorio = new BoletoRepositorio();
        emision = new CU153EmitirBoleto(datos, repositorio, reloj, Duration.ofSeconds(60), 3);
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("revocaciones", revocaciones);
        autenticacion = new CU153AutenticarSocket(
                datos, repositorio, reloj, fabrica.getBeanProvider(ListaDeRevocaciones.class));
        usuario = fixtura.usuario();
        sesion = UUID.randomUUID();
        reloj.fijar(Instant.now());
    }

    private String emitir() {
        return enTransaccion(() -> emision.emitir(contextoDe(usuario), sesion)).boleto();
    }

    private boolean autentica(String boleto) {
        return enTransaccion(
                        () -> autenticacion.autenticar(boleto, UUID.randomUUID().toString()))
                .isPresent();
    }

    @Test
    @DisplayName("con el rol REAL del servicio, un participante emite su boleto y el socket lo canjea (RLS del boleto)")
    void conElRolDelServicio() {
        boolean canjeado = enTransaccion(() -> {
            dsl.execute("SET LOCAL ROLE svc_conversaciones");
            String boleto = emision.emitir(contextoDe(usuario), sesion).boleto();
            return autenticacion
                    .autenticar(boleto, UUID.randomUUID().toString())
                    .isPresent();
        });

        assertThat(canjeado).isTrue();
    }

    @Test
    @DisplayName("Rechaza: guardar el boleto en claro — es de 256 bits y la base guarda solo su SHA-256")
    void laBaseGuardaSoloElHash() {
        String boleto = emitir();

        assertThat(boleto).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.boleto_tiempo_real WHERE usuario_id = ? AND hash_boleto = ?",
                        usuario,
                        Boleto.hashDe(boleto)))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM conversaciones.boleto_tiempo_real WHERE hash_boleto = ? OR hash_boleto = ?",
                        boleto,
                        boleto.substring(0, 43)))
                .isZero();
    }

    @Test
    @DisplayName("Rechaza: el segundo autenticar con el mismo boleto (un solo uso, 4401)")
    void unSoloUso() {
        String boleto = emitir();

        assertThat(autentica(boleto)).isTrue();
        assertThat(autentica(boleto)).isFalse();
    }

    @Test
    @DisplayName(
            "Concurrencia: dos conexiones con el mismo boleto a la vez — solo una autentica (precondicion en el UPDATE)")
    void dosConexionesALaVez() throws Exception {
        String boleto = emitir();
        List<Callable<Boolean>> intentos = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            intentos.add(() -> autentica(boleto));
        }
        try (var hilos = Executors.newFixedThreadPool(8)) {
            long exitos = hilos.invokeAll(intentos).stream()
                    .filter(f -> {
                        try {
                            return f.get();
                        } catch (Exception e) {
                            return false;
                        }
                    })
                    .count();
            assertThat(exitos).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Rechaza: un boleto vencido no autentica")
    void vencido() {
        String boleto = emitir();
        reloj.fijar(reloj.ahora().plusSeconds(61));

        assertThat(autentica(boleto)).isFalse();
    }

    @Test
    @DisplayName("Rechaza: un boleto de una sesion revocada no autentica")
    void sesionRevocada() {
        String boleto = emitir();
        Instant ahora = reloj.ahora();
        revocaciones.registrar(new RevocacionDeSesion(sesion, usuario, ahora, ahora.plusSeconds(3600)));

        assertThat(autentica(boleto)).isFalse();
    }

    @Test
    @DisplayName("Rechaza: un boleto inexistente o sin forma no llega a la base y no autentica")
    void inexistenteOSinForma() {
        assertThat(autentica(Boleto.nuevo().valor())).isFalse();
        assertThat(autentica("corto")).isFalse();
        assertThat(autentica(null)).isFalse();
        assertThat(autentica("x".repeat(43) + "'; --")).isFalse();
    }

    @Test
    @DisplayName("Rechaza: mas boletos por minuto que el tope → 429 (la app en bucle no llena la tabla)")
    void topePorMinuto() {
        emitir();
        emitir();
        emitir();

        assertThatThrownBy(this::emitir).isInstanceOf(LimiteDeUsoExcedido.class);
    }

    @Test
    @DisplayName("Rechaza: la base no deja re-armar un boleto consumido (R-CHT-07)")
    void laBaseNoReArma() {
        String boleto = emitir();
        autentica(boleto);

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE conversaciones.boleto_tiempo_real SET consumido_en = now() + interval '1 second'
                        WHERE hash_boleto = ?
                        """,
                        Boleto.hashDe(boleto)))
                .hasMessageContaining("R-CHT-07");
    }

    /** Reloj de prueba que se puede adelantar. */
    static final class RelojMovible implements Reloj {
        private volatile Instant ahora = Instant.now();

        void fijar(Instant instante) {
            ahora = instante;
        }

        @Override
        public Instant ahora() {
            return ahora;
        }
    }

    @Test
    @DisplayName(
            "Concurrencia: dos boletos pedidos a la vez con uno libre bajo el tope — se emite uno y el otro da 429")
    void elTopeEsAtomico() throws Exception {
        var hilos = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 15; ronda++) {
                usuario = fixtura.usuario();
                emitir();
                emitir();
                var largada = new java.util.concurrent.CyclicBarrier(2);
                java.util.concurrent.Callable<Boolean> pedir = () -> {
                    largada.await();
                    try {
                        emitir();
                        return true;
                    } catch (LimiteDeUsoExcedido limite) {
                        return false;
                    }
                };
                var a = hilos.submit(pedir);
                var b = hilos.submit(pedir);
                long emitidos = java.util.stream.Stream.of(a.get(), b.get())
                        .filter(x -> x)
                        .count();
                assertThat(emitidos).as("ronda %d", ronda).isEqualTo(1);
                assertThat(contar(
                                "SELECT count(*) FROM conversaciones.boleto_tiempo_real WHERE usuario_id = ?", usuario))
                        .as("ronda %d", ronda)
                        .isEqualTo(3);
            }
        } finally {
            hilos.shutdownNow();
        }
    }
}
