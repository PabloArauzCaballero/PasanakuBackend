package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-42 · un aporte que el mayor aplica produce exactamente UN aviso en {@code cola_envio}, con el catalogo REAL
 * ({@code sql/60_semillas/15-eventos-y-plantillas.sql}: plantillas en {@code es-BO}) y el rol de produccion
 * {@code svc_notificaciones}.
 *
 * <p>Los tres niveles del contrato de los eventos (regla 65): correcto (cobrado → aplicado), limite (el mismo evento
 * dos veces; el aplicado re-emitido con otro id; el aplicado antes que el cobrado; el centavo) e invalido (el mayor no
 * aplico: no sale ningun aviso «acreditado»). Lo mal formado se prueba en {@code ConsumidorDeAvisosDelCicloKafkaTest}.
 */
class CU80AvisosDelCicloTest extends BaseDeNotificaciones {

    private static final String COBRADO = "notificaciones.aporte_cobrado";
    /** B-58: el rotulo que publica aportes v2 (sintetico). */
    private static final AvisosDelCiclo.Rotulo ROTULO = new AvisosDelCiclo.Rotulo("Pasanaku sintetico", 3);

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

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Con el rol y los privilegios de produccion, en su transaccion. */
    private static <T> T comoServicio(Supplier<T> trabajo) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_notificaciones");
            return trabajo.get();
        });
    }

    private static Resultado cobrar(UUID evento, UUID pago, UUID usuario, String monto) {
        return cobrar(evento, pago, usuario, monto, "APORTE_PERIODICO");
    }

    private static Resultado cobrar(UUID evento, UUID pago, UUID usuario, String monto, String tipo) {
        return cobrar(evento, pago, usuario, monto, tipo, ROTULO);
    }

    private static Resultado cobrar(
            UUID evento, UUID pago, UUID usuario, String monto, String tipo, AvisosDelCiclo.Rotulo rotulo) {
        return comoServicio(() -> avisosDelCiclo.alCobrarAporte(
                new AporteCobrado(evento, pago, usuario, new BigDecimal(monto), "BOB", tipo, rotulo), sistema()));
    }

    private static Resultado aplicar(UUID evento, UUID pago) {
        return comoServicio(() -> avisosDelCiclo.alAplicarAporte(new AporteAplicado(evento, pago), sistema()));
    }

    private int enCola(UUID pago) {
        return contar(
                """
                SELECT count(*)::int FROM notificaciones.cola_envio c
                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                 WHERE n.clave_deduplicacion LIKE ?
                """,
                "APORTE_ACREDITADO:" + pago + ":%");
    }

    @Test
    @DisplayName(
            "rls: Dado un aporte cobrado y luego aplicado por el mayor · Cuando notificaciones consume los dos · Entonces hay UN envio IN_APP en cola_envio con el texto aprobado y una sola fila de bandeja")
    void unAporteAplicadoDejaUnAvisoEnLaCola() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(UUID.randomUUID(), pago, usuario, "500.00")).isEqualTo(Resultado.PREPARADO);
        // Preparado no es enviado: hasta que el mayor lo aplique, nada entra a la cola (regla 91.3).
        assertThat(enCola(pago)).isZero();
        assertThat(aplicar(UUID.randomUUID(), pago)).isEqualTo(Resultado.CONFIRMADO);

        assertThat(enCola(pago)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.envio_notificacion e
                          JOIN notificaciones.cola_envio c ON c.envio_id = e.id
                         WHERE e.canal = 'IN_APP' AND e.estado = 'PENDIENTE' AND c.particion = 'TRANSACCIONAL'
                           AND e.clave_idempotencia = ? AND e.destinatario = ?
                        """,
                        "APORTE_ACREDITADO:" + pago + ":IN_APP",
                        usuario.toString()))
                .isEqualTo(1);
        // El texto es el de la version aprobada (es-BO), con el importe CON su moneda, el grupo y el periodo que
        // publico aportes (B-58, pacto v2) y el pago como comprobante; nunca «(sin dato)» (D-1).
        assertThat(texto(
                        "SELECT contenido_enviado FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?",
                        "APORTE_ACREDITADO:" + pago + ":IN_APP"))
                .isEqualTo("Registramos tu aporte de 500.00 BOB al grupo Pasanaku sintetico, período 3. Comprobante "
                        + pago + ".");
        assertThat(contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario))
                .isEqualTo(1);
        // PUSH y CORREO no salen: el usuario no tiene esos canales verificados (y sus proveedores estan apagados).
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.notificacion
                         WHERE clave_deduplicacion LIKE ? AND estado = 'SUPRIMIDA'
                        """,
                        "APORTE_ACREDITADO:" + pago + ":%"))
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "evento duplicado: Dado el mismo cobrado y el mismo aplicado dos veces, y un aplicado re-emitido con otro id · Cuando se consumen · Entonces sigue habiendo UN envio en la cola")
    void elMismoEventoDosVecesDejaUnSoloAviso() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();
        UUID cobrado = UUID.randomUUID();
        UUID aplicado = UUID.randomUUID();

        cobrar(cobrado, pago, usuario, "500.00");
        assertThat(cobrar(cobrado, pago, usuario, "500.00")).isEqualTo(Resultado.YA_PROCESADO);
        aplicar(aplicado, pago);
        assertThat(aplicar(aplicado, pago)).isEqualTo(Resultado.YA_PROCESADO);
        // Otro id para el mismo hecho (un re-emitido): confirmar otra vez no materializa nada nuevo.
        assertThat(aplicar(UUID.randomUUID(), pago)).isEqualTo(Resultado.CONFIRMADO);

        assertThat(enCola(pago)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                        "APORTE_ACREDITADO:" + pago + ":%"))
                .isEqualTo(3);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "fuera de orden: Dado el aplicado ANTES que el cobrado · Cuando llega · Entonces se rechaza para reintento sin marcarse consumido, y al llegar el cobrado el reintento deja UN aviso")
    void elAplicadoAntesQueElCobradoSeReintenta() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();
        UUID aplicado = UUID.randomUUID();

        assertThatThrownBy(() -> aplicar(aplicado, pago)).isInstanceOf(AvisosDelCiclo.AvisoTodaviaSinPreparar.class);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", aplicado))
                .isZero();

        cobrar(UUID.randomUUID(), pago, usuario, "0.01");
        assertThat(aplicar(aplicado, pago)).isEqualTo(Resultado.CONFIRMADO);

        assertThat(enCola(pago)).isEqualTo(1);
        assertThat(texto(
                        "SELECT contenido_enviado FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?",
                        "APORTE_ACREDITADO:" + pago + ":IN_APP"))
                .startsWith("Registramos tu aporte de 0.01 BOB ");
    }

    @Test
    @DisplayName(
            "compensa: Dado un aporte cobrado que el mayor NO aplico (sin saldo) · Cuando llega aporte_no_aplicado · Entonces no sale ningun aviso de acreditado")
    void unAporteNoAplicadoNoAvisaAcreditado() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();
        cobrar(UUID.randomUUID(), pago, usuario, "500.00");

        Resultado r = comoServicio(
                () -> avisosDelCiclo.alNoAplicarAporte(new AporteAplicado(UUID.randomUUID(), pago), sistema()));

        assertThat(r).isEqualTo(Resultado.CANCELADO);
        assertThat(enCola(pago)).isZero();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.notificacion
                         WHERE clave_deduplicacion LIKE ? AND estado = 'CANCELADA'
                        """,
                        "APORTE_ACREDITADO:" + pago + ":%"))
                .isEqualTo(3);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE consumidor = ?", COBRADO))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza el tipo sin aviso: Dado un cobro RECARGO_MORA (va al fondo de garantia) · Cuando llegan el cobro y su aplicado · Entonces no se avisa «aporte registrado», y el aplicado no queda reintentandose")
    void unRecargoDeMoraNoSeAvisaComoAporte() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(UUID.randomUUID(), pago, usuario, "25.00", "RECARGO_MORA"))
                .isEqualTo(Resultado.SIN_AVISO_POR_TIPO);
        // R12-06: el aplicado sabe que el cobro ya llego (no lanza AvisoTodaviaSinPreparar) aunque no haya avisos.
        assertThat(aplicar(UUID.randomUUID(), pago)).isEqualTo(Resultado.CONFIRMADO);

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                        "APORTE_ACREDITADO:" + pago + ":%"))
                .isZero();
        assertThat(enCola(pago)).isZero();
    }

    @Test
    @DisplayName(
            "rls sin tipo: Dado un cobro de un productor viejo sin el campo tipo · Cuando se aplica · Entonces se avisa como aporte al grupo (el pacto lo define asi)")
    void sinTipoEsAporteAlGrupo() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(UUID.randomUUID(), pago, usuario, "10.00", null)).isEqualTo(Resultado.PREPARADO);
        aplicar(UUID.randomUUID(), pago);

        assertThat(enCola(pago)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza el cobro sin rotulo: Dado un cobro de aportes v1 (sin grupoNombre ni periodoNumero) · Cuando llegan el cobro y su aplicado · Entonces no sale ningun aviso «(sin dato)», y el aplicado no queda reintentandose")
    void unCobroSinRotuloNoSeAvisa() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(UUID.randomUUID(), pago, usuario, "500.00", "APORTE_PERIODICO", null))
                .isEqualTo(Resultado.SIN_AVISO_SIN_ROTULO);
        // La marca del pago quedo: el aplicado no lanza AvisoTodaviaSinPreparar (no va a la cola muerta).
        assertThat(aplicar(UUID.randomUUID(), pago)).isEqualTo(Resultado.CONFIRMADO);

        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.notificacion WHERE clave_deduplicacion LIKE ?",
                        "APORTE_ACREDITADO:" + pago + ":%"))
                .isZero();
        assertThat(enCola(pago)).isZero();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.bandeja_entrada WHERE usuario_id = ?", usuario))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls primer periodo: Dado un cobro con el rotulo del primer periodo · Cuando se aplica · Entonces el aviso dice «período 1»")
    void elPrimerPeriodoSeAvisaConSuNumero() {
        UUID usuario = fixtura.usuario();
        UUID pago = UUID.randomUUID();

        assertThat(cobrar(
                        UUID.randomUUID(),
                        pago,
                        usuario,
                        "0.01",
                        "APORTE_PERIODICO",
                        new AvisosDelCiclo.Rotulo("Pasanaku de la feria", 1)))
                .isEqualTo(Resultado.PREPARADO);
        aplicar(UUID.randomUUID(), pago);

        assertThat(texto(
                        "SELECT contenido_enviado FROM notificaciones.envio_notificacion WHERE clave_idempotencia = ?",
                        "APORTE_ACREDITADO:" + pago + ":IN_APP"))
                .isEqualTo("Registramos tu aporte de 0.01 BOB al grupo Pasanaku de la feria, período 1. Comprobante "
                        + pago + ".");
    }

    private static String texto(String sql, Object... parametros) {
        return String.valueOf(dslFixtura.fetchOne(sql, parametros).get(0));
    }
}
