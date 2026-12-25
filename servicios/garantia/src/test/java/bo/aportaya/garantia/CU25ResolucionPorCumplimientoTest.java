package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaResolucion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-12 (decision de Pablo, 2026-12-02) · CU-25 {@code resolverDescargo} lo resuelve CUMPLIMIENTO, con el ROL REAL del
 * servicio ({@code svc_garantia}) y la RLS en vigor.
 *
 * <p>Un operador de cumplimiento abre sesion con {@code rol = BACKOFFICE} (identidad, {@code SesionesController}),
 * que {@code fn_seg_rol_privilegiado()} reconoce: ve el expediente y puede resolver. El permiso
 * {@code INCUMPLIMIENTO_RESOLVER} lo exige la guardia web ({@code ResolucionDeDescargoWebTest}). El organizador abre
 * sesion con su rol de grupo: la RLS no le muestra el expediente ajeno y no puede escribir nada sobre el.
 */
class CU25ResolucionPorCumplimientoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Imputacion(UUID expedienteId, UUID imputado) {}

    private Imputacion declarado() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        var salida = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Recordatorios acusados",
                        null,
                        null),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        return new Imputacion(salida.expedienteId(), usuario);
    }

    private void presentar(Imputacion i) {
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return expedienteCU.presentarDescargo(
                    new EntradaDescargo(i.expedienteId(), "Ya pague, adjunto comprobante", "[]"),
                    contextoDe(i.imputado()));
        });
    }

    private SalidaResolucion resolverComoServicio(UUID expediente, ContextoSesion quien) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return expedienteCU.resolverDescargo(
                    new EntradaResolucion(expediente, false, "El comprobante no coincide con el aporte"), quien);
        });
    }

    private static ContextoSesion sesionDe(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private String estadoDelDescargo(UUID expediente) {
        return dslFixtura
                .fetchOne("SELECT estado FROM garantia.descargo_participante WHERE registro_id = ?", expediente)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "rls: P-12 · con el rol real, cumplimiento resuelve el descargo y deja rastro: historial con quien resolvio,"
                    + " descargo con resuelto_por y evento descargo_resuelto en el outbox")
    void cumplimientoResuelveConRastro() {
        Imputacion i = declarado();
        presentar(i);
        UUID oficial = fixtura.usuario();

        var salida = resolverComoServicio(i.expedienteId(), sesionDe(oficial, "BACKOFFICE"));

        assertThat(salida.estadoDelDescargo()).isEqualTo("RECHAZADO");
        assertThat(salida.estadoDelExpediente()).isEqualTo("EN_GESTION_COBRANZA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento
                         WHERE registro_id = ? AND estado_nuevo = 'EN_GESTION_COBRANZA' AND ejecutado_por = ?
                           AND motivo = 'El comprobante no coincide con el aporte'
                        """,
                        i.expedienteId(),
                        oficial))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.descargo_participante
                         WHERE registro_id = ? AND estado = 'RECHAZADO' AND resuelto_por = ? AND resuelto_en IS NOT NULL
                        """,
                        i.expedienteId(),
                        oficial))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio
                         WHERE tipo = 'garantia.descargo_resuelto' AND payload::jsonb->>'expedienteId' = ?
                        """,
                        i.expedienteId().toString()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza P-12 · con el rol real, el organizador no ve el expediente ajeno: «no existe» y el descargo"
            + " sigue PRESENTADO")
    void elOrganizadorNoVeNiResuelve() {
        Imputacion i = declarado();
        presentar(i);

        assertThatThrownBy(() -> resolverComoServicio(i.expedienteId(), sesionDe(fixtura.usuario(), "ORGANIZADOR")))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no existe");
        assertThat(estadoDelDescargo(i.expedienteId())).isEqualTo("PRESENTADO");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento
                         WHERE registro_id = ? AND estado_anterior IS NOT NULL
                        """,
                        i.expedienteId()))
                .isZero();
    }

    @Test
    @DisplayName("rechaza P-12 · debido proceso: sin descargo presentado cumplimiento no resuelve nada (AP-CU25-02)")
    void sinDescargoNoSeResuelve() {
        Imputacion i = declarado();

        assertThatThrownBy(() -> resolverComoServicio(i.expedienteId(), sesionDe(fixtura.usuario(), "BACKOFFICE")))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU25-02"))
                .hasMessageContaining("no tiene descargo");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.descargo_resuelto'
                         AND payload::jsonb->>'expedienteId' = ?""",
                        i.expedienteId().toString()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza P-12 · el mismo descargo no se resuelve dos veces: la segunda resolucion no cambia la primera")
    void noSeResuelveDosVeces() {
        Imputacion i = declarado();
        presentar(i);
        resolverComoServicio(i.expedienteId(), sesionDe(fixtura.usuario(), "BACKOFFICE"));

        assertThatThrownBy(() -> resolverComoServicio(i.expedienteId(), sesionDe(fixtura.usuario(), "BACKOFFICE")))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("ya fue resuelto");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento
                         WHERE registro_id = ? AND estado_nuevo = 'EN_GESTION_COBRANZA'""",
                        i.expedienteId()))
                .isEqualTo(1);
    }
}
