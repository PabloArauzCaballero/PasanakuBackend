package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.BitacoraDeCuenta;
import bo.aportaya.identidad.aplicacion.CU09CambiarCredencial;
import bo.aportaya.identidad.aplicacion.CambiarClaveDeCuenta;
import bo.aportaya.identidad.dominio.TurnosDeCalculo;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.Argon2Hasheador;
import bo.aportaya.identidad.infraestructura.CredencialRepositorio;
import bo.aportaya.identidad.infraestructura.UsuarioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** CU-09 §1 · el cambio de clave propio, con {@code svc_identidad}: de a uno por persona, con tope y sin repetir la vigente. */
class CU09CambioDeClaveEnSerieTest extends BaseDeClaveOlvidada {

    private static final String MALA = "esta-no-es-la-actual";
    private static final String OTRA = "una-tercera-distinta-7";

    private final TurnosDeCalculo turnos = new TurnosDeCalculo(4, 1, 1_000, Duration.ofMinutes(1));
    private CambiarClaveDeCuenta cambio;
    private TransactionTemplate real;
    private DSLContext enElServicio;

    @BeforeEach
    void armarElCambio() {
        var fuente = ComoElServicio.conRol("svc_identidad");
        var gestor = new DataSourceTransactionManager(fuente);
        enElServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        var datos = new Datos(enElServicio);
        real = new TransactionTemplate(gestor);
        cambio = new CambiarClaveDeCuenta(
                new CU09CambiarCredencial(
                        datos,
                        new UsuarioRepositorio(),
                        new CredencialRepositorio(),
                        // Los mismos turnos del pedido, como desplegado: el calculo no vuelve a pedir uno.
                        new Argon2Hasheador("pimienta-de-prueba", turnos),
                        new AccesoRepositorio(),
                        frenoDelCambio(),
                        new Outbox("identidad"),
                        reloj),
                datos,
                real,
                new UsuarioRepositorio(),
                new BitacoraDeCuenta(Avisos.deIdentidad()),
                reloj,
                8,
                5);
    }

    /** Su clave es de hace dias: los fallos se cuentan desde el ultimo cambio. */
    private Persona conClaveDeAntes() {
        Persona p = persona();
        siembra.execute(
                "UPDATE identidad.credencial_acceso SET cambiada_en = now() - interval '10 days' WHERE usuario_id = ?",
                p.id());
        return p;
    }

    /** Lo que contesto: OK o el codigo del rechazo. */
    private String cambiar(UUID quien, String actual, String nueva) {
        try {
            // Como desplegado: el turno va por fuera de la transaccion y cuenta la conexion de mas.
            return turnos.con(TurnosDeCalculo.Quien.PERSONA, 1, () -> {
                cambio.cambiar(actual, nueva, null, como(quien), DESDE);
                return "OK";
            });
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    private int anotados(UUID quien) {
        return cuantos(
                "SELECT count(*) FROM identidad.intento_autenticacion WHERE usuario_id = ? AND motivo_fallo = ?",
                quien,
                AccesoRepositorio.CLAVE_ACTUAL_INVALIDA);
    }

    private static <T> List<T> aLaVez(List<Callable<T>> pedidos) throws Exception {
        var salida = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(pedidos.size())) {
            var futuros = pedidos.stream()
                    .map(p -> hilos.submit(() -> {
                        salida.await();
                        return p.call();
                    }))
                    .toList();
            salida.countDown();
            List<T> todas = new ArrayList<>();
            for (var f : futuros) {
                todas.add(f.get());
            }
            return todas;
        }
    }

    @Test
    @DisplayName(
            "rechaza: con cuatro fallos todavia cambia; con cinco espera, y ni la correcta pasa hasta que se cumple")
    void topeYEspera() {
        Persona ana = conClaveDeAntes();
        Persona eva = conClaveDeAntes();
        for (int i = 0; i < 4; i++) {
            assertThat(cambiar(ana.id(), MALA, CLAVE_NUEVA)).isEqualTo("AP-CU09-01");
            assertThat(cambiar(eva.id(), MALA, CLAVE_NUEVA)).isEqualTo("AP-CU09-01");
        }
        assertThat(cambiar(eva.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("OK");
        assertThat(cambiar(ana.id(), MALA, CLAVE_NUEVA)).isEqualTo("AP-CU09-01");
        assertThat(cambiar(ana.id(), MALA, CLAVE_NUEVA)).isEqualTo("AP-CU04-05");
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("AP-CU04-05");
        avanzar(Duration.ofSeconds(59));
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("AP-CU04-05");
        avanzar(Duration.ofSeconds(1));
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("OK");
        assertThat(anotados(ana.id())).as("quedan escritos").isEqualTo(5);
        assertThat(cambiar(ana.id(), MALA, OTRA))
                .as("tras cambiarla se empieza de cero")
                .isEqualTo("AP-CU09-01");
    }

    @Test
    @DisplayName("rechaza: la espera se duplica y dice desde cuando")
    void creceYLoDice() {
        Persona ana = conClaveDeAntes();
        IntStream.range(0, 5).forEach(i -> cambiar(ana.id(), MALA, CLAVE_NUEVA));
        avanzar(Duration.ofMinutes(1));
        assertThat(cambiar(ana.id(), MALA, CLAVE_NUEVA)).isEqualTo("AP-CU09-01");
        avanzar(Duration.ofSeconds(119));
        assertThatThrownBy(() -> cambio.cambiar(CLAVE_VIEJA, CLAVE_NUEVA, null, como(ana.id()), DESDE))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                                OffsetDateTime.parse(String.valueOf(e.detalle().get("desde"))))
                        .isEqualTo(ahora().plusSeconds(1)));
        avanzar(Duration.ofSeconds(1));
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("OK");
    }

    @Test
    @DisplayName("concurrencia: sesenta equivocadas a la vez cuentan de a una y solo cinco se miran")
    void enParalelo() throws Exception {
        Persona ana = conClaveDeAntes();
        List<Callable<String>> pedidos = new ArrayList<>();
        IntStream.range(0, 60).forEach(i -> pedidos.add(() -> cambiar(ana.id(), MALA + i, CLAVE_NUEVA)));
        var respuestas = aLaVez(pedidos);
        assertThat(respuestas).filteredOn("AP-CU09-01"::equals).hasSize(5);
        assertThat(respuestas).filteredOn("AP-CU04-05"::equals).hasSize(55);
        assertThat(anotados(ana.id())).isEqualTo(5);
    }

    @Test
    @DisplayName("concurrencia: si quien prueba se va mientras espera su turno, el fallo queda contado igual")
    void siSeVaTambienCuenta() throws Exception {
        Persona ana = conClaveDeAntes();
        var tomado = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        try (var hilos = Executors.newFixedThreadPool(6)) {
            hilos.submit(() -> real.executeWithoutResult(t -> {
                new AccesoRepositorio().serializarPorUsuario(enElServicio, ana.id());
                tomado.countDown();
                esperar(soltar);
            }));
            assertThat(tomado.await(30, TimeUnit.SECONDS)).isTrue();
            var pedidos = IntStream.range(0, 3)
                    .mapToObj(i -> hilos.submit(() -> cambiar(ana.id(), MALA + i, CLAVE_NUEVA)))
                    .toList();
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (enEspera() < 3 && System.nanoTime() < limite) {
                Thread.onSpinWait();
            }
            pedidos.forEach(p -> p.cancel(true));
            soltar.countDown();
        }
        assertThat(anotados(ana.id())).isEqualTo(3);
        IntStream.range(0, 2).forEach(i -> cambiar(ana.id(), MALA, CLAVE_NUEVA));
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("AP-CU04-05");
    }

    private int enEspera() {
        return cuantos("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted");
    }

    private static void esperar(CountDownLatch senal) {
        try {
            senal.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Con una sesion que los ve: sin ella la base no muestra ninguno y siempre daria cero. */
    private int fallidosDelIngreso(UUID quien) {
        return transaccion.<Integer>execute(t -> TransaccionesDePrueba.comoOperador(
                dsl, quien, d -> new AccesoRepositorio().fallidosConsecutivos(d, quien, ahora().minusDays(1))));
    }

    @Test
    @DisplayName("rechaza el cambio sin dejar afuera a la duena: durante la espera ingresa y recupera como siempre")
    void noFrenaElIngreso() {
        Persona ana = conClaveDeAntes();
        IntStream.range(0, 5).forEach(i -> cambiar(ana.id(), MALA, CLAVE_NUEVA));
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA)).isEqualTo("AP-CU04-05");
        assertThat(ingresar(ana.telefono(), CLAVE_VIEJA, CONOCIDO).sesionId()).isPresent();
        assertThat(fallidosDelIngreso(ana.id()))
                .as("tampoco suma para el bloqueo del personal")
                .isZero();
        Persona otra = conClaveDeAntes();
        ingresar(otra.telefono(), MALA, CONOCIDO);
        assertThat(fallidosDelIngreso(otra.id()))
                .as("un ingreso fallido si suma")
                .isEqualTo(1);
        UUID pedido = pedirCodigo(ana.telefono(), CONOCIDO);
        confirmar(pedido, correo.enviados.getLast().codigo(), CLAVE_NUEVA);
        avanzar(Duration.ofSeconds(1));
        assertThat(cambiar(ana.id(), CLAVE_NUEVA, OTRA))
                .as("recuperar la pone en cero")
                .isEqualTo("OK");
    }

    @Test
    @DisplayName("concurrencia: dos cambios a la vez con la misma clave actual, gana uno solo y entra la suya")
    void dosCambios() throws Exception {
        for (int vuelta = 0; vuelta < 6; vuelta++) {
            Persona ana = conClaveDeAntes();
            var r = aLaVez(List.<Callable<String>>of(
                    () -> cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA), () -> cambiar(ana.id(), CLAVE_VIEJA, OTRA)));
            assertThat(r).containsExactlyInAnyOrder("OK", "AP-CU09-01");
            String gano = "OK".equals(r.get(0)) ? CLAVE_NUEVA : OTRA;
            assertThat(hasheador.coincide(gano.toCharArray(), hashDe(ana.id()))).isTrue();
        }
    }

    @Test
    @DisplayName("concurrencia: un ingreso con la clave anterior que se cruza con el cambio no deja una sesion viva")
    void ingresoQueSeCruza() throws Exception {
        for (int vuelta = 0; vuelta < 6; vuelta++) {
            Persona ana = conClaveDeAntes();
            List<Callable<String>> pedidos = new ArrayList<>();
            pedidos.add(() -> cambiar(ana.id(), CLAVE_VIEJA, CLAVE_NUEVA));
            for (int i = 0; i < 4; i++) {
                int demora = i * 25;
                pedidos.add(() -> {
                    Thread.sleep(demora);
                    ingresar(ana.telefono(), CLAVE_VIEJA, CONOCIDO);
                    return "";
                });
            }
            assertThat(aLaVez(pedidos).get(0)).isEqualTo("OK");
            assertThat(sesionesVivasDe(ana.id())).as("vuelta " + vuelta).isZero();
        }
    }

    @Test
    @DisplayName("rechaza como nueva la clave vigente, y no cambia nada")
    void laVigente() {
        Persona ana = conClaveDeAntes();
        String antes = hashDe(ana.id());
        assertThat(cambiar(ana.id(), CLAVE_VIEJA, CLAVE_VIEJA)).isEqualTo("AP-CU09-03");
        assertThat(hashDe(ana.id())).isEqualTo(antes);
        assertThat(anotados(ana.id())).isZero();
    }

    @Test
    @DisplayName("rechaza la vigente tambien al recuperar, y el codigo sigue sirviendo para elegir otra")
    void laVigenteAlRecuperar() {
        Persona ana = conClaveDeAntes();
        UUID pedido = pedirCodigo(ana.telefono(), CONOCIDO);
        String codigo = correo.enviados.getLast().codigo();
        assertThat(confirmar(pedido, codigo, CLAVE_VIEJA).rechazo().codigo().valor())
                .isEqualTo("AP-CU09-03");
        assertThat(confirmar(pedido, codigo, CLAVE_NUEVA).rechazo()).isNull();
    }
}
