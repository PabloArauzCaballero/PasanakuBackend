package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-25 (decision de Pablo del 2026-12-02) · un OPERADOR de backoffice verifica la cuenta destino de un beneficiario con
 * step-up v2 (acto {@code VERIFICAR_CUENTA_DESTINO}, recurso = la cuenta, SIN monto), idempotencia, bitacora y
 * enfriamiento (91.3.3). ROL REAL {@code svc_entregas}, base real, validacion de produccion
 * ({@link EvidenciaDeStepUpJwt} contra un JWKS por HTTP).
 *
 * <p>DOBLE DECLARADO (regla 65): quien FIRMA la evidencia ({@link EmisorDeEvidenciaDeOperador} en lugar de
 * {@code identidad}, que hoy exige monto para la audiencia de entregas y todavia no emite este acto). Tres niveles del
 * contrato: correcto (verifica, rechaza), limite (reintento con la misma clave, la clave en otra cuenta, cuenta ya
 * decidida, jti reusado) e invalido (participante, titular, sin evidencia, de otra cuenta, otro acto, con monto, cuenta
 * inexistente; y la base rechaza al titular con cualquier camino).
 */
class CU18VerificacionPorOperadorTest extends BaseDeVerificacionPorOperador {

    @Test
    @DisplayName(
            "Dada una cuenta destino PENDIENTE · Cuando un operador de backoffice que no es su titular la verifica con"
                    + " su segundo factor · Entonces la cuenta queda VERIFICADA con la referencia de esa decisión y no cobra hasta"
                    + " que pase el enfriamiento · Y la decisión queda en la bitácora y se anuncia sin datos de la cuenta")
    void operadorVerifica() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();

        var salida = decidir(c.cuentaId(), "VERIFICADA", evidencia(op, c.cuentaId()), "verif-" + c.cuentaId(), op);

        assertThat(salida.esNueva()).isTrue();
        assertThat(salida.estado()).isEqualTo("VERIFICADA");
        var fila = dslFixtura.fetchOne(
                """
                SELECT estado_verificacion, verificacion_ref, verificada_en, bloqueada_hasta
                FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?""",
                c.cuentaId());
        assertThat(fila.get(0, String.class)).isEqualTo("VERIFICADA");
        assertThat(fila.get(1, String.class)).isEqualTo(salida.verificacionId().toString());
        OffsetDateTime verificadaEn = fila.get(2, OffsetDateTime.class);
        OffsetDateTime bloqueada = fila.get(3, OffsetDateTime.class);
        // 91.3.3: verificada NO cobra todavia; el fin del enfriamiento se guarda (decision + 24 h).
        assertThat(ChronoUnit.SECONDS.between(verificadaEn, bloqueada))
                .isEqualTo(Duration.ofHours(24).toSeconds());
        assertThat(salida.disponibleDesde()).isEqualTo(bloqueada);
        assertThat(comoServicio(() -> cuentaCU.disponibilidad(c.cuentaId(), contextoDe(c.titularId())))
                        .disponible())
                .isFalse();
        assertThat(contar(
                        """
                        SELECT count(*) FROM entregas.verificacion_cuenta_destino WHERE cuenta_destino_id = ?
                        AND verificada_por = ? AND decision = 'VERIFICADA'""",
                        c.cuentaId(),
                        op.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ?
                        AND accion = 'CAMBIO_ESTADO' AND origen = 'PANEL_ADMIN'""",
                        c.cuentaId(),
                        op.usuarioId()))
                .isEqualTo(1);
        assertThat(eventos(c.cuentaId(), "entregas.cuenta_destino_verificada")).isEqualTo(1);
        // Ningun dato de la cuenta en la bitacora ni en el evento (regla 90.2.1).
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ?
                        AND (valor_nuevo::text LIKE '%4055566677%' OR valor_nuevo::text LIKE '%6100200%')""",
                        c.cuentaId()))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*) FROM entregas.evento_dominio WHERE agregado_id = ?
                        AND tipo = 'entregas.cuenta_destino_verificada'
                        AND (payload::text LIKE '%6677%' OR payload::text LIKE '%6100200%' OR payload::text LIKE '%Sintetico%')""",
                        c.cuentaId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dada una cuenta destino PENDIENTE · Cuando un operador de backoffice que no es su titular la rechaza con"
                    + " su segundo factor · Entonces la cuenta queda RECHAZADA sin enfriamiento y la decisión queda en la bitácora")
    void operadorRechaza() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();

        var salida = decidir(c.cuentaId(), "RECHAZADA", evidencia(op, c.cuentaId()), "rech-" + c.cuentaId(), op);

        assertThat(salida.estado()).isEqualTo("RECHAZADA");
        assertThat(salida.disponibleDesde()).isNull();
        assertThat(estado(c.cuentaId())).isEqualTo("RECHAZADA");
        assertThat(bitacora(c.cuentaId())).isEqualTo(1);
        assertThat(eventos(c.cuentaId(), "entregas.cuenta_destino_rechazada")).isEqualTo(1);
        assertThat(eventos(c.cuentaId(), "entregas.cuenta_destino_verificada")).isZero();
    }

    @Test
    @DisplayName(
            "reintento · P-25 · LIMITE · el reintento con la misma clave devuelve la misma decision sin escribir ni gastar")
    void reintentoMismaClave() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();
        String clave = "reint-" + c.cuentaId();
        var primera = decidir(c.cuentaId(), "VERIFICADA", evidencia(op, c.cuentaId()), clave, op);

        // Sin evidencia nueva: el reintento no la pide (la red duplico el pedido).
        var segunda = decidir(c.cuentaId(), "VERIFICADA", null, clave, op);

        assertThat(segunda.esNueva()).isFalse();
        assertThat(segunda.verificacionId()).isEqualTo(primera.verificacionId());
        assertThat(segunda.disponibleDesde()).isEqualTo(primera.disponibleDesde());
        assertThat(decisiones(c.cuentaId())).isEqualTo(1);
        assertThat(bitacora(c.cuentaId())).isEqualTo(1);
        assertThat(eventos(c.cuentaId(), "entregas.cuenta_destino_verificada")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · P-25 · LIMITE · la misma clave sobre otra cuenta es AP-CU18-14 y la otra cuenta no cambia")
    void claveEnOtraCuenta() {
        Cuenta a = pendiente();
        Cuenta b = pendiente();
        ContextoSesion op = operador();
        String clave = "clave-" + a.cuentaId();
        decidir(a.cuentaId(), "VERIFICADA", evidencia(op, a.cuentaId()), clave, op);

        falla(() -> decidir(b.cuentaId(), "VERIFICADA", evidencia(op, b.cuentaId()), clave, op), "AP-CU18-14");
        nadaCambio(b.cuentaId());
    }

    @Test
    @DisplayName(
            "rechaza · P-25 · LIMITE · una cuenta ya decidida no se vuelve a decidir (AP-CU18-12), ni por otro operador")
    void yaDecidida() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();
        decidir(c.cuentaId(), "RECHAZADA", evidencia(op, c.cuentaId()), "uno-" + c.cuentaId(), op);
        ContextoSesion otro = operador();

        falla(
                () -> decidir(c.cuentaId(), "VERIFICADA", evidencia(otro, c.cuentaId()), "dos-" + c.cuentaId(), otro),
                "AP-CU18-12");
        assertThat(estado(c.cuentaId())).isEqualTo("RECHAZADA");
        assertThat(decisiones(c.cuentaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · P-25 · LIMITE · la evidencia ya usada para verificar la cuenta A no sirve otra vez (mismo jti)")
    void jtiReusado() {
        Cuenta a = pendiente();
        Cuenta b = pendiente();
        ContextoSesion op = operador();
        UUID jti = UUID.randomUUID();
        decidir(
                a.cuentaId(),
                "VERIFICADA",
                emisor.conJti(op.usuarioId(), jti, verificar(a.cuentaId())),
                "ja-" + jti,
                op);

        falla(
                () -> decidir(
                        b.cuentaId(),
                        "VERIFICADA",
                        emisor.conJti(op.usuarioId(), jti, verificar(b.cuentaId())),
                        "jb-" + jti,
                        op),
                "AP-CU18-09");
        nadaCambio(b.cuentaId());
    }
}
