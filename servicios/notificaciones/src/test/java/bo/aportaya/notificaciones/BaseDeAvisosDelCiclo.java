package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteCobrado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.Resultado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * El armado comun de las pruebas de {@code AvisosDelCiclo} contra PostgreSQL real: catalogo REAL sembrado, rol de
 * produccion {@code svc_notificaciones} en cada transaccion, y los atajos cobrar/aplicar/contar. Se separo de
 * {@code CU80AvisosDelCicloTest} por la regla de las 300 lineas ({@code BarridoTest}).
 */
abstract class BaseDeAvisosDelCiclo extends BaseDeNotificaciones {

    protected static final String COBRADO = "notificaciones.aporte_cobrado";
    /** B-58: el rotulo que publica aportes v2 (sintetico). */
    protected static final AvisosDelCiclo.Rotulo ROTULO = new AvisosDelCiclo.Rotulo("Pasanaku sintetico", 3);

    @BeforeEach
    void catalogoReal() throws Exception {
        // Las otras pruebas vacian el catalogo (fixtura.limpiar); se vuelve a sembrar el real, que es idempotente.
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("sql/60_semillas"))) {
            raiz = raiz.getParent();
        }
        String semilla = Files.readString(raiz.resolve("sql/60_semillas/15-eventos-y-plantillas.sql"));
        try (Connection c = BaseDePrueba.conexion();
                var sentencia = c.createStatement()) {
            sentencia.execute("SET search_path TO notificaciones, public");
            sentencia.execute(semilla);
        }
        // El proveedor de la bandeja tal cual lo siembra 14-proveedores-externos.sql (activo, IN_APP, costo 0). Con
        // ON CONFLICT: otra clase pudo haberlo dejado sembrado en el contenedor compartido.
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.proveedor_mensajeria (codigo, nombre, canales_soportados, url_base,
                    referencia_credenciales, costo_por_mensaje, limite_mensajes_por_segundo, prioridad, activo,
                    salud_porcentaje)
                VALUES ('BANDEJA_INTERNA', 'Bandeja de entrada de la app', 'IN_APP', 'interno://notificaciones/bandeja',
                    'no-aplica', 0.0, 1000, 1, TRUE, 100.0)
                ON CONFLICT (codigo) DO NOTHING
                """);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
        dslFixtura.execute("DELETE FROM notificaciones.evento_consumido WHERE consumidor LIKE 'notificaciones.%'");
    }

    protected static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Con el rol y los privilegios de produccion, en su transaccion. */
    protected static <T> T comoServicio(Supplier<T> trabajo) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_notificaciones");
            return trabajo.get();
        });
    }

    protected static Resultado cobrar(UUID evento, UUID pago, UUID usuario, String monto) {
        return cobrar(evento, pago, usuario, monto, "APORTE_PERIODICO");
    }

    protected static Resultado cobrar(UUID evento, UUID pago, UUID usuario, String monto, String tipo) {
        return cobrar(evento, pago, usuario, monto, tipo, ROTULO);
    }

    protected static Resultado cobrar(
            UUID evento, UUID pago, UUID usuario, String monto, String tipo, AvisosDelCiclo.Rotulo rotulo) {
        return comoServicio(() -> avisosDelCiclo.alCobrarAporte(
                new AporteCobrado(evento, pago, usuario, new BigDecimal(monto), "BOB", tipo, rotulo), sistema()));
    }

    protected static Resultado aplicar(UUID evento, UUID pago) {
        return comoServicio(() -> avisosDelCiclo.alAplicarAporte(new AporteAplicado(evento, pago), sistema()));
    }

    protected int enCola(UUID pago) {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.cola_envio c
                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.clave_deduplicacion LIKE ?
                """,
                "APORTE_ACREDITADO:" + pago + ":%");
    }

    protected static String texto(String sql, Object... parametros) {
        return String.valueOf(dslFixtura.fetchOne(sql, parametros).get(0));
    }
}
