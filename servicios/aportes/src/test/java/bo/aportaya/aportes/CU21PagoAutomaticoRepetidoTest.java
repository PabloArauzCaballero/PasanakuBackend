package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.FixturaDeAportes.Obligacion;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.infraestructura.clientes.TitularParaCobroPorHttp;
import bo.aportaya.aportes.trabajos.PagoAutomaticoDiario;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import net.javacrumbs.shedlock.core.DefaultLockingTaskExecutor;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.web.client.RestClient;

/** Las corridas del mismo dia: lo que no se pudo pedir se pide despues, una vez, y cada corrida deja su constancia. */
class CU21PagoAutomaticoRepetidoTest extends BaseDePagoAutomatico {

    private DatosAjenosDelPagoAutomatico otroGrupos;
    private HttpServer servidor;

    @Override
    protected DatosAjenosDelPagoAutomatico ajenos() {
        return otroGrupos == null ? grupos : otroGrupos;
    }

    @AfterEach
    void apagarServidor() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    @Test
    @DisplayName(
            "reintento · grupos da cinco 503 y el circuito se abre: lo que quedó sin pedir se pide en otra corrida del mismo día, una sola vez")
    void elCircuitoSeAbre() throws Exception {
        List<Obligacion> cuotas = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            cuotas.add(encendida(fixtura.usuario(), 0));
        }
        gruposPorHttpQueFallaLasPrimeras(5);

        var primera = correr();
        assertThat(primera.sinDatos()).as("el circuito corto la tanda").isGreaterThan(5);
        assertThat(primera.pedidas() + primera.sinDatos()).isEqualTo(40);

        int pedidas = primera.pedidas();
        var hasta = Instant.now().plus(Duration.ofSeconds(30));
        int faltan = primera.sinDatos();
        while (faltan > 0 && Instant.now().isBefore(hasta)) {
            var otra = correr();
            pedidas += otra.pedidas();
            faltan = otra.sinDatos();
        }

        assertThat(faltan).isZero();
        assertThat(pedidas).isEqualTo(40);
        assertThat(cuotas).allSatisfy(o -> assertThat(pagos(o.id())).isEqualTo(1));
        assertThat(correr().pedidas()).as("ya estan todas").isZero();
    }

    /** El adaptador de verdad contra un servidor que contesta lo que dice el pacto. */
    private void gruposPorHttpQueFallaLasPrimeras(int cuantas) throws Exception {
        var pedidos = new AtomicInteger();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            String[] ruta = intercambio.getRequestURI().getPath().split("/");
            byte[] cuerpo =
                    """
                    {"participanteId":"%s","periodoId":"%s","usuarioId":"%s","periodoAbierto":true}
                    """
                            .formatted(ruta[3], ruta[5], grupos.titularDe.get(UUID.fromString(ruta[3])))
                            .getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(pedidos.incrementAndGet() <= cuantas ? 503 : 200, cuerpo.length);
            intercambio.getResponseBody().write(cuerpo);
            intercambio.close();
        });
        servidor.start();
        otroGrupos = new TitularParaCobroPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                "+59170000000",
                new ConfiguracionDeCircuito(10, 50, Duration.ofMillis(200), 3),
                CredencialDeServicio.fija("token-de-servicio-aportes"));
    }

    @Test
    @DisplayName("reintento · lo que ya se intentó hoy y no alcanzó no se vuelve a pedir hoy, aunque se corra de nuevo")
    void unIntentoPorDia() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        correr();
        debito(o.id(), elPago(o.id()), false);
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO_PARCIAL', monto_pagado = 60 WHERE id = ?",
                o.id());

        var otra = correr();

        assertThat(otra).isEqualTo(new bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer.Resultado(0, 0, 0, 0));
        assertThat(pagos(o.id())).isEqualTo(1);
        enElDia(1);
        assertThat(correr().pedidas()).isEqualTo(1);
        assertThat(pagos(o.id())).isEqualTo(2);
    }

    @Test
    @DisplayName("cuadre · si otra réplica ya la pidió, no se cuenta como pedida")
    void yaLaPidioOtraReplica() {
        var o = encendida(fixtura.usuario(), 0);
        conGraciaDe(o.id(), 3);
        grupos.mientras = () -> {
            grupos.mientras = () -> {};
            assertThat(correr().pedidas()).isEqualTo(1);
            debito(o.id(), elPago(o.id()), false);
        };

        var r = correr();

        assertThat(r.pedidas()).isZero();
        assertThat(r.noCorresponde()).isEqualTo(1);
        assertThat(pagos(o.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("cuadre · límite · más cuotas que un lote: se piden todas, y el candado se renueva antes de cada lote")
    void porLotes() {
        for (int i = 0; i < 51; i++) {
            encendida(fixtura.usuario(), 0);
        }
        grupos.titularDe.keySet().stream().limit(2).forEach(grupos.titularDe::remove);
        int renovado = conCandado(new AtomicInteger(Integer.MAX_VALUE));

        assertThat(renovado).isEqualTo(2);
        assertThat(ultima()).isEqualTo("true/49/0/2/0");
        assertThat(contar("SELECT count(*)::int FROM aportes.pago")).isEqualTo(49);
    }

    @Test
    @DisplayName(
            "rechaza · si el candado ya no es suyo, la corrida se corta ahí y queda la constancia de que no terminó")
    void pierdeElCandado() {
        for (int i = 0; i < 51; i++) {
            encendida(fixtura.usuario(), 0);
        }

        conCandado(new AtomicInteger(1));

        assertThat(ultima()).isEqualTo("false/50/0/0/0");
        assertThat(contar("SELECT count(*)::int FROM aportes.pago")).isEqualTo(50);
    }

    @Test
    @DisplayName("cuadre · la constancia guarda qué pasó con cada cuota, y no se puede corregir ni borrar")
    void constancia() {
        var pedida = encendida(fixtura.usuario(), 0);
        var deOtra = encendida(fixtura.usuario(), 0);
        grupos.titularDe.put(deOtra.participanteId(), fixtura.usuario());
        var muda = encendida(fixtura.usuario(), 0);
        grupos.titularDe.remove(muda.participanteId());

        correr();

        assertThat(ultima()).isEqualTo("true/1/1/1/0");
        assertThat(pagos(pedida.id())).isEqualTo(1);
        for (String cambio : List.of(
                "UPDATE aportes.corrida_pago_automatico SET sin_datos = 0",
                "DELETE FROM aportes.corrida_pago_automatico")) {
            assertThatThrownBy(() -> dslFixtura.execute(cambio)).as(cambio).isNotNull();
            assertThatThrownBy(() -> transaccion.executeWithoutResult(t -> {
                        dsl.execute("SET LOCAL ROLE svc_aportes");
                        dsl.execute(cambio);
                    }))
                    .as(cambio)
                    .hasStackTraceContaining("permission denied");
        }
    }

    @Test
    @DisplayName("rechaza · quien ya no participa no corresponde: no es una cuota sin pedir")
    void yaNoParticipa() {
        var o = encendida(fixtura.usuario(), 0);
        grupos.nadie = true;

        correr();

        assertThat(ultima()).isEqualTo("true/0/1/0/0");
        assertThat(pagos(o.id())).isZero();
    }

    @Test
    @DisplayName("cuadre · corre a las 00:30 de La Paz y se repite durante el día, mientras todavía se puede pedir")
    void horario() throws Exception {
        var horario = PagoAutomaticoDiario.class.getMethod("correr").getAnnotation(Scheduled.class);
        assertThat(horario.zone()).isEqualTo("America/La_Paz");
        String cron = horario.cron().replaceAll("^\\$\\{[^:]+:|}$", "");

        List<LocalDateTime> delDia = new ArrayList<>();
        var dia = LocalDate.of(2026, 12, 27);
        var otra = CronExpression.parse(cron).next(dia.atStartOfDay().minusSeconds(1));
        while (otra != null && otra.toLocalDate().equals(dia)) {
            delDia.add(otra);
            otra = CronExpression.parse(cron).next(otra);
        }

        assertThat(delDia).hasSize(8).startsWith(dia.atTime(0, 30)).endsWith(dia.atTime(21, 30));
    }

    @Test
    @DisplayName("cuadre · mientras trabaja ya está la constancia de que empezó, y el cierre apunta a ella")
    void constanciaAlEmpezar() {
        encendida(fixtura.usuario(), 0);
        var abierta = new AtomicReference<UUID>();
        grupos.mientras = () -> abierta.set(dslFixtura
                .fetchOne(
                        """
                        SELECT i.id FROM aportes.corrida_pago_automatico i WHERE i.inicio_id IS NULL
                           AND NOT EXISTS (SELECT 1 FROM aportes.corrida_pago_automatico f WHERE f.inicio_id = i.id)
                         ORDER BY i.ctid DESC LIMIT 1
                        """)
                .get(0, UUID.class));

        correr();

        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.corrida_pago_automatico WHERE inicio_id = ? AND terminada",
                        abierta.get()))
                .isEqualTo(1);
    }

    /** El trabajo como corre de verdad, con el candado tomado. Devuelve cuantas veces se renovo; {@code alcanza}: hasta cuando es suyo. */
    private int conCandado(AtomicInteger alcanza) {
        var renovado = new AtomicInteger();
        var candado = new SimpleLock() {
            @Override
            public void unlock() {}

            @Override
            public Optional<SimpleLock> extend(Duration hasta, Duration minimo) {
                assertThat(hasta).isEqualTo(Duration.ofMinutes(10));
                if (alcanza.getAndDecrement() <= 0) {
                    return Optional.empty();
                }
                renovado.incrementAndGet();
                return Optional.of(this);
            }
        };
        var diario = new PagoAutomaticoDiario(automatico(), null, ajenos());
        new DefaultLockingTaskExecutor(config -> Optional.of(candado))
                .executeWithLock(
                        (Runnable) diario::correr,
                        new LockConfiguration(Instant.now(), "prueba", Duration.ofMinutes(10), Duration.ZERO));
        return renovado.get();
    }

    /** {@code terminada/pedidas/noCorresponde/sinDatos/fallidas} de la ultima guardada: otras pruebas corren en dias futuros. */
    private String ultima() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT concat_ws('/', terminada::text, pedidas, no_corresponde, sin_datos, fallidas)
                          FROM aportes.corrida_pago_automatico WHERE inicio_id IS NOT NULL ORDER BY ctid DESC LIMIT 1
                        """)
                .get(0, String.class);
    }
}
