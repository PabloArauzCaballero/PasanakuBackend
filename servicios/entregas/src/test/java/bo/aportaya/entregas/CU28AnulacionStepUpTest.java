package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28AnularOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaOrden;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * R10-21 (REV-10, 4.ª pasada) · anular con una evidencia step-up v2 REAL: firmada por el JWKS de prueba, validada por
 * {@link EvidenciaDeStepUpJwt} (la de produccion) y consumida en {@code evidencia_step_up_entrega} con el rol real.
 * Antes la base rechazaba el acto ANULAR_DESEMBOLSO con un 500. Tres niveles: correcta; reusada (limite); ausente o de
 * otro acto (invalido).
 */
class CU28AnulacionStepUpTest extends BaseDeStepUp {

    static final String MOTIVO = "La cuenta destino dejo de estar verificada con la orden en vuelo";
    CU28AnularOrden anulacionCU;

    @BeforeEach
    void armarAnulacion() {
        var validador = new EvidenciaDeStepUpJwt(
                NimbusJwtDecoder.withJwkSetUri(emisor.jwksUri().toString()).build(), EmisorDeEvidenciaDeOperador.AUD);
        // Fin de la convivencia ya pasado: la evidencia es obligatoria.
        anulacionCU = FabricaDeAnulacion.con(
                new Datos(dsl),
                new ExigenciaDeStepUp(validador, new EvidenciaStepUpRepositorio(), "2020-01-01T00:00:00Z"),
                FabricaDeAnulacion.PROVEEDOR_QUE_NO_SE_LLAMA);
    }

    record Retenida(UUID ordenId, UUID entregaId) {}

    /**
     * Autorizada, emitida con su segundo factor, la cuenta deja de estar apta y el proveedor contesta un fallo CONOCIDO
     * (no se reintenta hacia una cuenta no apta: RETENIDA). Antes contestaba TIMEOUT, que por el defecto R10-23 se
     * grababa FALLIDO; ahora un TIMEOUT es desenlace desconocido y obliga a preguntarle al proveedor
     * ({@code CU28AnulacionTimeoutTest}), que aca no se llama a proposito.
     */
    Retenida retenida(ContextoSesion tesoreria) {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        comoServicio(() -> autorizarCU.autorizar(
                f.entregaId(),
                emisor.correcta(riesgos.usuarioId(), EmisorDeEvidenciaDeOperador.autorizar(f.entregaId())),
                riesgos));
        var orden = comoServicio(() -> emitirCU.emitir(
                new EntradaOrden(
                        f.entregaId(),
                        f.proveedorId(),
                        f.cuentaId(),
                        "Turno 1",
                        "anula-mfa-" + f.entregaId(),
                        false,
                        emisor.correcta(tesoreria.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(f.entregaId()))),
                tesoreria));
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                f.cuentaId());
        comoServicio(() -> emitirCU.anotarRespuesta(
                new EntradaRespuesta(
                        orden.ordenId(), OffsetDateTime.now(), false, null, "CUENTA_INACTIVA", "Cuenta inactiva"),
                tesoreria));
        assertThat(estadoOrden(orden.ordenId())).isEqualTo("RETENIDA");
        return new Retenida(orden.ordenId(), f.entregaId());
    }

    String estadoOrden(UUID ordenId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .toString();
    }

    int consumidas(UUID entregaId) {
        return contar(
                "SELECT count(*) FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ? AND acto = 'ANULAR_DESEMBOLSO'",
                entregaId);
    }

    CU28AnularOrden.Salida anular(Retenida r, String evidencia, ContextoSesion quien) {
        return comoServicio(() -> anulacionCU.anular(r.ordenId(), MOTIVO, evidencia, quien));
    }

    void rechaza(Runnable acto, String codigo) {
        assertThatThrownBy(acto::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    /** REV-13 B6: el recurso de ANULAR_DESEMBOLSO es la ORDEN. */
    static EmisorDeEvidenciaDeOperador.Firma anular(UUID orden) {
        return new EmisorDeEvidenciaDeOperador.Firma("ANULAR_DESEMBOLSO", orden, "6000.00", "BOB");
    }

    @Test
    @DisplayName(
            "rechaza · R10-21: pasado el corte, otro operador anula con una evidencia v2 real atada a la orden y"
                    + " al monto: la orden queda CANCELADA y el jti consumido con el acto ANULAR_DESEMBOLSO; reusarlo es AP-CU28-20")
    void anulaConEvidenciaReal() {
        ContextoSesion tesoreria = operador();
        Retenida r = retenida(tesoreria);
        ContextoSesion otro = operador();
        UUID jti = UUID.randomUUID();
        String evidencia = emisor.conJti(otro.usuarioId(), jti, anular(r.ordenId()));

        var salida = anular(r, evidencia, otro);

        assertThat(salida.estado()).isEqualTo("CANCELADA");
        assertThat(estadoOrden(r.ordenId())).isEqualTo("CANCELADA");
        assertThat(consumidas(r.entregaId())).isEqualTo(1);

        // LIMITE: la misma evidencia otra vez, sobre otra orden retenida, ya no sirve.
        Retenida otra = retenida(tesoreria);
        rechaza(() -> anular(otra, emisor.conJti(otro.usuarioId(), jti, anular(otra.ordenId())), otro), "AP-CU28-20");
        assertThat(estadoOrden(otra.ordenId())).isEqualTo("RETENIDA");
    }

    @Test
    @DisplayName(
            "rechaza · R10-21: pasado el corte, anular sin evidencia es AP-CU28-19, y con la de EMITIR, atada a otra"
                    + " orden o a la entrega (contrato viejo, B6) es AP-CU28-20; la orden sigue RETENIDA y no se consume nada")
    void sinEvidenciaODeOtroActo() {
        ContextoSesion tesoreria = operador();
        Retenida r = retenida(tesoreria);
        ContextoSesion otro = operador();

        rechaza(() -> anular(r, null, otro), "AP-CU28-19");
        rechaza(
                () -> anular(
                        r, emisor.correcta(otro.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(r.entregaId())), otro),
                "AP-CU28-20");
        rechaza(() -> anular(r, emisor.correcta(otro.usuarioId(), anular(UUID.randomUUID())), otro), "AP-CU28-20");
        rechaza(() -> anular(r, emisor.correcta(otro.usuarioId(), anular(r.entregaId())), otro), "AP-CU28-20");
        assertThat(estadoOrden(r.ordenId())).isEqualTo("RETENIDA");
        assertThat(consumidas(r.entregaId())).isZero();
    }

    /** Con la cuenta otra vez apta, la misma entrega recibe la orden B, que tambien queda RETENIDA. */
    Retenida otraOrdenRetenida(Retenida a, ContextoSesion tesoreria) {
        UUID cuentaId = (UUID) dslFixtura.fetchValue(
                "SELECT cuenta_destino_id FROM entregas.orden_desembolso WHERE id = ?", a.ordenId());
        UUID proveedorId = (UUID)
                dslFixtura.fetchValue("SELECT proveedor_id FROM entregas.orden_desembolso WHERE id = ?", a.ordenId());
        fixtura.verificadaPorElVerificador(cuentaId);
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() - interval '1 hour' WHERE id = ?",
                cuentaId);
        var b = comoServicio(() -> emitirCU.emitir(
                new EntradaOrden(
                        a.entregaId(),
                        proveedorId,
                        cuentaId,
                        "Turno 1",
                        "anula-mfa-b-" + a.entregaId(),
                        false,
                        emisor.correcta(tesoreria.usuarioId(), EmisorDeEvidenciaDeOperador.emitir(a.entregaId()))),
                tesoreria));
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                cuentaId);
        comoServicio(() -> emitirCU.anotarRespuesta(
                new EntradaRespuesta(b.ordenId(), OffsetDateTime.now(), false, null, "CUENTA_INACTIVA", "Inactiva"),
                tesoreria));
        assertThat(estadoOrden(b.ordenId())).isEqualTo("RETENIDA");
        return new Retenida(b.ordenId(), a.entregaId());
    }

    @Test
    @DisplayName("rechaza · REV-13 B6: la evidencia que O pidio para anular la orden A no anula la orden B de la misma"
            + " entrega por el mismo monto (AP-CU28-20); con la suya, atada a B, si")
    void evidenciaDeLaOrdenANoAnulaLaB() {
        ContextoSesion tesoreria = operador();
        Retenida a = retenida(tesoreria);
        ContextoSesion o = operador();
        ContextoSesion p = operador();
        String pedidaParaA = emisor.correcta(o.usuarioId(), anular(a.ordenId())); // O la pide y no la usa
        assertThat(anular(a, emisor.correcta(p.usuarioId(), anular(a.ordenId())), p)
                        .estado())
                .isEqualTo("CANCELADA");
        Retenida b = otraOrdenRetenida(a, tesoreria);

        rechaza(() -> anular(b, pedidaParaA, o), "AP-CU28-20");
        assertThat(estadoOrden(b.ordenId())).isEqualTo("RETENIDA");

        assertThat(anular(b, emisor.correcta(o.usuarioId(), anular(b.ordenId())), o)
                        .estado())
                .isEqualTo("CANCELADA");
    }
}
