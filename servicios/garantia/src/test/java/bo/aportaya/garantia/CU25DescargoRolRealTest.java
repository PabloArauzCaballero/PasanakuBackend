package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.SalidaDeclaracion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-25 con el ROL REAL del servicio, lado del IMPUTADO: presentar el descargo, que otro participante no vea el
 * expediente ajeno, que el imputado no resuelva ni acepte su propio descargo, y R-GAR-16. Separado de
 * {@link CU25RolRealTest} (resolucion y concurrencia) por el barrido de tamano de archivo; los casos y las aserciones
 * son los mismos que vivian alli.
 */
class CU25DescargoRolRealTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Un expediente declarado (sin descargo), con su imputado. */
    private record Imputacion(UUID expedienteId, UUID imputado) {}

    private Imputacion declarado() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        SalidaDeclaracion declarado = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + corto(),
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
        return new Imputacion(declarado.expedienteId(), usuario);
    }

    private Object presentarComoServicio(UUID expediente, ContextoSesion quien) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return expedienteCU.presentarDescargo(
                    new EntradaDescargo(expediente, "Ya pague, adjunto comprobante", "[]"), quien);
        });
    }

    private int descargos(UUID expediente) {
        return contar("SELECT count(*)::int FROM garantia.descargo_participante WHERE registro_id = ?", expediente);
    }

    @Test
    @DisplayName(
            "rls: con el rol real svc_garantia el imputado ve SU expediente y presenta su descargo dentro del plazo"
                    + " (EJ1-N2, regla 91.4)")
    void elImputadoPresentaSuDescargo() {
        Imputacion i = declarado();

        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));

        assertThat(descargos(i.expedienteId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rls: con el rol real otro participante no ve el expediente ajeno: ni lo lee ni le presenta descargo"
            + " (EJ1-N2)")
    void otroParticipanteNoLoVe() {
        Imputacion i = declarado();
        ContextoSesion otro = contextoDe(fixtura.usuario());

        int visibles = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
            dsl.execute(
                    "SELECT set_config('app.usuario_id', ?, true)",
                    otro.usuarioId().toString());
            return ((Number) dsl.fetchOne(
                                    "SELECT count(*) FROM garantia.registro_incumplimiento WHERE id = ?",
                                    i.expedienteId())
                            .get(0))
                    .intValue();
        });
        assertThat(visibles).isZero();
        assertThatThrownBy(() -> presentarComoServicio(i.expedienteId(), otro))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .hasMessageContaining("no existe");
        assertThat(descargos(i.expedienteId())).isZero();
    }

    @Test
    @DisplayName("rechaza que el imputado resuelva su propio descargo con el rol real (AP-CU25-05): verlo no es"
            + " decidirlo (EJ1-N2)")
    void elImputadoNoSeResuelveASiMismo() {
        Imputacion i = declarado();
        ContextoSesion suyo = contextoDe(i.imputado());
        presentarComoServicio(i.expedienteId(), suyo);

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    dsl.execute("SET LOCAL ROLE svc_garantia");
                    return expedienteCU.resolverDescargo(
                            new EntradaResolucion(i.expedienteId(), true, "Me absuelvo"),
                            ComoElServicio.operador(suyo));
                }))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class)
                .satisfies(e -> assertThat(((bo.aportaya.plataforma.dominio.ErrorDeNegocio) e)
                                .codigo()
                                .valor())
                        .isEqualTo("AP-CU25-05"));
        // Y escribir en registro_incumplimiento tampoco puede: la politica de lectura por titular no le da escritura
        // (WITH CHECK solo para privilegiados o sistema). Se intenta clonar su propia fila con otro id y otro codigo.
        String escritura;
        try {
            transaccion.execute(t -> {
                dsl.execute("SET LOCAL ROLE svc_garantia");
                dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
                dsl.execute(
                        "SELECT set_config('app.usuario_id', ?, true)",
                        i.imputado().toString());
                dsl.execute(
                        """
                        INSERT INTO garantia.registro_incumplimiento
                        SELECT (jsonb_populate_record(r, jsonb_build_object(
                                    'id', gen_random_uuid(),
                                    'codigo_expediente', 'EXP-YO-' || substr(md5(random()::text), 1, 6)))).*
                          FROM garantia.registro_incumplimiento r
                         WHERE r.id = ?
                        """,
                        i.expedienteId());
                t.setRollbackOnly();
                return null;
            });
            escritura = "";
        } catch (RuntimeException e) {
            escritura = raizDe(e);
        }
        assertThat(escritura).contains("row-level security");
    }

    /** Ejecuta {@code sql} con svc_garantia y el contexto dado; devuelve las filas afectadas o leidas (count). */
    private int comoServicio(
            String rol, UUID usuario, java.util.function.Function<org.jooq.DSLContext, Integer> trabajo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            dsl.execute("SELECT set_config('app.rol', ?, true)", rol);
            dsl.execute("SELECT set_config('app.usuario_id', ?, true)", usuario.toString());
            int r = trabajo.apply(dsl);
            t.setRollbackOnly();
            return r;
        });
    }

    private String estadoDelDescargo(UUID expediente) {
        return dslFixtura
                .fetchOne("SELECT estado FROM garantia.descargo_participante WHERE registro_id = ?", expediente)
                .get(0, String.class);
    }

    @Test
    @DisplayName("rls: con svc_garantia el imputado no puede aceptar su propio descargo en la base: 0 filas, sigue"
            + " PRESENTADO (REV1-R3-03, regla 91.4)")
    void elImputadoNoSeAutoAcepta() {
        Imputacion i = declarado();
        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));

        int filas = comoServicio(
                "PARTICIPANTE",
                i.imputado(),
                d -> d.execute(
                        """
                UPDATE garantia.descargo_participante
                   SET estado = 'ACEPTADO', resuelto_por = ?, resuelto_en = now()
                 WHERE registro_id = ?
                """,
                        i.imputado(),
                        i.expedienteId()));

        assertThat(filas).isZero();
        assertThat(estadoDelDescargo(i.expedienteId())).isEqualTo("PRESENTADO");
    }

    @Test
    @DisplayName("rls: con svc_garantia otro participante no lee el descargo ni el historial de un expediente ajeno; el"
            + " titular si lee los suyos (REV1-R3-03)")
    void nadieLeeLoAjeno() {
        Imputacion i = declarado();
        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));
        UUID otro = fixtura.usuario();
        java.util.function.Function<org.jooq.DSLContext, Integer> cuenta = d -> ((Number) d.fetchOne(
                                """
                        SELECT (SELECT count(*) FROM garantia.descargo_participante WHERE registro_id = ?)
                             + (SELECT count(*) FROM garantia.historial_estado_incumplimiento WHERE registro_id = ?)
                        """,
                                i.expedienteId(),
                                i.expedienteId())
                        .get(0))
                .intValue();

        assertThat(comoServicio("PARTICIPANTE", otro, cuenta)).isZero();
        assertThat(comoServicio("PARTICIPANTE", i.imputado(), cuenta)).isPositive();
    }

    @Test
    @DisplayName("rechaza por R-GAR-16: ni siquiera un rol privilegiado puede registrar al imputado como quien resuelve"
            + " su descargo (REV1-R3-03)")
    void rechazaRGAR16() {
        Imputacion i = declarado();
        presentarComoServicio(i.expedienteId(), contextoDe(i.imputado()));

        assertThatThrownBy(() -> comoServicio(
                        "BACKOFFICE",
                        fixtura.usuario(),
                        d -> d.execute(
                                """
                        UPDATE garantia.descargo_participante
                           SET estado = 'ACEPTADO', resuelto_por = ?, resuelto_en = now()
                         WHERE registro_id = ?
                        """,
                                i.imputado(),
                                i.expedienteId())))
                .hasStackTraceContaining("R-GAR-16");
        assertThat(estadoDelDescargo(i.expedienteId())).isEqualTo("PRESENTADO");
    }
}
