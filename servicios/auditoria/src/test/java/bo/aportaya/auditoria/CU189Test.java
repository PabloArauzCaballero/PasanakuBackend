package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.dominio.ErrorDeCliente;
import bo.aportaya.auditoria.infraestructura.ErroresDeClienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.jooq.Record;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-189 contra Postgres real y con el rol del servicio, {@code svc_auditoria}: como dueno, un permiso que falta no se ve. */
class CU189Test extends BaseDeAuditoria {

    private static final ContextoSesion SISTEMA = ContextoSesion.deSistema(
            UUID.fromString("00000000-0000-0000-0000-00000000e189"), new Traza("0123456789abcdef0123456789abcdef"));

    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();

    private CU189RegistrarErrorDeCliente caso(int porSesion, int gruposPorHora, int sesionesPorGrupo) {
        return new CU189RegistrarErrorDeCliente(
                new Datos(dsl),
                new ErroresDeClienteRepositorio(),
                Reloj.delSistema(),
                metricas,
                porSesion,
                100_000,
                gruposPorHora,
                sesionesPorGrupo);
    }

    @BeforeEach
    void vaciar() {
        dslFixtura.execute("delete from auditoria.sesion_error_cliente");
        dslFixtura.execute("delete from auditoria.grupo_error_cliente");
    }

    private static ErrorDeCliente error(String pantalla, UUID sesion, String version, int veces) {
        return ErrorDeCliente.limpio(
                "APP_ANDROID",
                version,
                "Android 15",
                pantalla,
                "StateError",
                Optional.empty(),
                List.of("abrir (main.dart.js:1:2)"),
                sesion,
                Optional.of("0123456789abcdef0123456789abcdef"),
                veces);
    }

    private static Optional<UUID> comoServicio(CU189RegistrarErrorDeCliente caso, ErrorDeCliente e) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return caso.registrar(e, SISTEMA);
        });
    }

    private static Record grupo(UUID id) {
        return dslFixtura.fetchOne("select * from auditoria.grupo_error_cliente where id = ?", id);
    }

    private static int sesionesDe(UUID id) {
        return dslFixtura
                .fetchOne(
                        "select count(*)::int as n from auditoria.sesion_error_cliente where grupo_error_cliente_id = ?",
                        id)
                .get("n", Integer.class);
    }

    @Test
    @DisplayName("Dado un error nuevo · Cuando llega dos veces desde dos sesiones · Entonces hay un grupo NUEVO con el"
            + " total y dos sesiones")
    void agrupa() {
        var caso = caso(30, 200, 100);
        UUID id = comoServicio(caso, error("/billetera", UUID.randomUUID(), "1.0.0", 3))
                .orElseThrow();
        assertThat(comoServicio(caso, error("/billetera", UUID.randomUUID(), "1.1.0", 2)))
                .contains(id);
        assertThat(grupo(id).get("veces", Long.class)).isEqualTo(5);
        assertThat(grupo(id).get("estado", String.class)).isEqualTo("NUEVO");
        assertThat(grupo(id).get("ultima_version", String.class)).isEqualTo("1.1.0");
        assertThat(sesionesDe(id)).isEqualTo(2);
    }

    @Test
    @DisplayName("Dado un error resuelto · Cuando vuelve desde una version nueva · Entonces queda en REAPARECIO")
    void reaparece() {
        var caso = caso(30, 200, 100);
        UUID id = comoServicio(caso, error("/pagos", UUID.randomUUID(), "1.0.0", 1))
                .orElseThrow();
        dslFixtura.execute("update auditoria.grupo_error_cliente set estado = 'RESUELTO' where id = ?", id);
        comoServicio(caso, error("/pagos", UUID.randomUUID(), "1.1.0", 1));
        assertThat(grupo(id).get("estado", String.class)).isEqualTo("REAPARECIO");
        assertThat(grupo(id).get("version", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un error resuelto · Cuando lo manda alguien que sigue con la version vieja · Entonces suma y sigue"
                    + " RESUELTO")
    void versionVieja() {
        var caso = caso(30, 200, 100);
        UUID id = comoServicio(caso, error("/pagos", UUID.randomUUID(), "1.0.0", 1))
                .orElseThrow();
        dslFixtura.execute("update auditoria.grupo_error_cliente set estado = 'RESUELTO' where id = ?", id);
        comoServicio(caso, error("/pagos", UUID.randomUUID(), "1.0.0", 1));
        assertThat(grupo(id).get("estado", String.class)).isEqualTo("RESUELTO");
        assertThat(grupo(id).get("veces", Long.class)).isEqualTo(2);
    }

    @Test
    @DisplayName("Dado un error resuelto cuyo detalle por sesion se lleno o ya vencio · Cuando vuelve"
            + " desde una version que ya lo habia mandado · Entonces sigue RESUELTO")
    void versionConocidaSinDetalle() {
        var caso = caso(30, 200, 2);
        UUID id = null;
        for (int i = 0; i < 3; i++) {
            id = comoServicio(caso, error("/pagos", UUID.randomUUID(), "1.0.0", 1))
                    .orElseThrow();
        }
        // La 2.0.0 llega con el detalle lleno: antes no quedaba anotada en ningun lado.
        comoServicio(caso, error("/pagos", UUID.randomUUID(), "2.0.0", 1));
        dslFixtura.execute("update auditoria.grupo_error_cliente set estado = 'RESUELTO' where id = ?", id);
        dslFixtura.execute("delete from auditoria.sesion_error_cliente where grupo_error_cliente_id = ?", id);
        comoServicio(caso, error("/pagos", UUID.randomUUID(), "2.0.0", 1));
        comoServicio(caso, error("/pagos", UUID.randomUUID(), "1.0.0", 1));
        assertThat(grupo(id).get("estado", String.class)).isEqualTo("RESUELTO");
        comoServicio(caso, error("/pagos", UUID.randomUUID(), "3.0.0", 1));
        assertThat(grupo(id).get("estado", String.class)).isEqualTo("REAPARECIO");
    }

    @Test
    @DisplayName("Dado un error visto en mas de 50 versiones · Cuando llega desde otra · Entonces el"
            + " grupo recuerda las ultimas 50, sin repetir")
    void versionesConTope() {
        var caso = caso(200, 200, 2);
        UUID id = null;
        for (int i = 0; i < 53; i++) {
            id = comoServicio(caso, error("/pagos", UUID.randomUUID(), "1." + i, 1))
                    .orElseThrow();
            comoServicio(caso, error("/pagos", UUID.randomUUID(), "1." + i, 1));
        }
        assertThat(grupo(id).get("versiones_vistas", String.class))
                .startsWith("[\"1.3\"")
                .endsWith("\"1.52\"]");
    }

    @Test
    @DisplayName("Dado un cliente que pasa su tope · Cuando se descarta un envio · Entonces queda"
            + " contado para que la pantalla lo avise")
    void descartados() {
        var caso = caso(1, 200, 2);
        UUID sesion = UUID.randomUUID();
        comoServicio(caso, error("/pagos", sesion, "1.0.0", 1));
        assertThat(caso.descartadosEnLaUltimaHora()).isZero();
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> comoServicio(caso, error("/pagos", sesion, "1.0.0", 1)));
        assertThat(caso.descartadosEnLaUltimaHora()).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia · 40 iguales a la vez: un solo grupo y ninguno se pierde")
    void aLaVez() throws Exception {
        var caso = caso(1_000, 200, 100);
        List<Future<Optional<UUID>>> pedidos = new ArrayList<>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (int i = 0; i < 40; i++) {
                pedidos.add(hilos.submit(() -> comoServicio(caso, error("/inicio", UUID.randomUUID(), "1.0.0", 1))));
            }
        }
        UUID id = pedidos.getFirst().get().orElseThrow();
        for (var p : pedidos) {
            assertThat(p.get()).contains(id);
        }
        assertThat(grupo(id).get("veces", Long.class)).isEqualTo(40);
        assertThat(sesionesDe(id)).isEqualTo(40);
    }

    @Test
    @DisplayName("rechaza · una sesion en bucle recibe 429 y otra sigue entrando")
    void frecuencia() {
        var caso = caso(2, 200, 100);
        UUID enBucle = UUID.randomUUID();
        comoServicio(caso, error("/a", enBucle, "1.0.0", 1));
        comoServicio(caso, error("/a", enBucle, "1.0.0", 1));
        assertThatThrownBy(() -> comoServicio(caso, error("/a", enBucle, "1.0.0", 1)))
                .isInstanceOf(LimiteDeUsoExcedido.class);
        assertThat(comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 1)))
                .isPresent();
    }

    @Test
    @DisplayName("rechaza · pasado el tope de grupos nuevos se descarta lo nuevo y lo conocido sigue sumando")
    void inventandoErrores() {
        var caso = caso(30, 2, 100);
        UUID conocido =
                comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 1)).orElseThrow();
        comoServicio(caso, error("/b", UUID.randomUUID(), "1.0.0", 1));
        assertThat(comoServicio(caso, error("/c", UUID.randomUUID(), "1.0.0", 1)))
                .isEmpty();
        assertThat(comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 1)))
                .contains(conocido);
        assertThat(metricas.counter("aportaya.errores_cliente.descartados", "motivo", "grupos_nuevos")
                        .count())
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · pasado el tope de sesiones el total sigue contando y la sesion conocida tambien")
    void muchasSesiones() {
        var caso = caso(30, 200, 2);
        UUID primera = UUID.randomUUID();
        UUID id = comoServicio(caso, error("/a", primera, "1.0.0", 1)).orElseThrow();
        comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 1));
        comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 1));
        comoServicio(caso, error("/a", primera, "1.0.0", 4));
        assertThat(sesionesDe(id)).isEqualTo(2);
        assertThat(grupo(id).get("veces", Long.class)).isEqualTo(7);
        assertThat(dslFixtura
                        .fetchOne("select veces from auditoria.sesion_error_cliente where sesion_id = ?", primera)
                        .get("veces", Long.class))
                .isEqualTo(5);
    }

    @Test
    @DisplayName("Dado un detalle vencido · Cuando corre el olvido con el rol del servicio · Entonces se borra y el"
            + " total del grupo queda")
    void olvida() {
        var caso = caso(30, 200, 100);
        UUID id = comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 9)).orElseThrow();
        dslFixtura.execute("update auditoria.sesion_error_cliente set ultima_vez_en = now() - interval '91 days'");
        comoServicio(caso, error("/a", UUID.randomUUID(), "1.0.0", 1));
        int borradas = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return caso.olvidar(OffsetDateTime.now().minusDays(90), 100, SISTEMA);
        });
        assertThat(borradas).isEqualTo(1);
        assertThat(sesionesDe(id)).isEqualTo(1);
        assertThat(grupo(id).get("veces", Long.class)).isEqualTo(10);
    }

    @Test
    @DisplayName("rechaza · el servicio no puede borrar un grupo")
    void grupoNoSeBorra() {
        UUID id = comoServicio(caso(30, 200, 100), error("/a", UUID.randomUUID(), "1.0.0", 1))
                .orElseThrow();
        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_auditoria");
                    return dsl.execute("delete from auditoria.grupo_error_cliente where id = ?", id);
                }))
                .hasMessageContaining("permission denied");
    }
}
