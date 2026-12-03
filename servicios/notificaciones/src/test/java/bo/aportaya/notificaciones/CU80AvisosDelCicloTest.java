package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.Resultado;
import java.util.UUID;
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
class CU80AvisosDelCicloTest extends BaseDeAvisosDelCiclo {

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
}
