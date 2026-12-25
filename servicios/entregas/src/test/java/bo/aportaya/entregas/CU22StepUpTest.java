package bo.aportaya.entregas;

import static bo.aportaya.entregas.EmisorDeEvidenciaDeOperador.autorizar;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** B-20 (EJEC10) · step-up de AUTORIZAR una entrega (AP-CU22-13/14), tres niveles, rol real. Ver {@link BaseDeStepUp}. */
class CU22StepUpTest extends BaseDeStepUp {
    // ---- autorizar ------------------------------------------------------------------------

    @Test
    @DisplayName(
            "Dada una entrega fondeada · Cuando Riesgos la autoriza con su segundo factor · Entonces queda AUTORIZADA y ese segundo factor ya no sirve otra vez")
    void autorizaConEvidencia() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();

        var salida = comoServicio(() -> autorizarCU.autorizar(
                f.entregaId(), emisor.correcta(riesgos.usuarioId(), autorizar(f.entregaId())), riesgos));

        assertThat(salida.estado()).isEqualTo("AUTORIZADA");
        assertThat(dslFixtura.fetchValue(
                        "SELECT acto FROM entregas.evidencia_step_up_entrega WHERE entrega_id = ?", f.entregaId()))
                .isEqualTo("AUTORIZAR_ENTREGA");
        assertThat(consumos(f.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega fondeada y vencida la convivencia del segundo factor · Cuando Riesgos la autoriza sin segundo factor · Entonces se rechaza con AP-CU22-13 y la entrega sigue PROGRAMADA")
    void sinEvidencia() {
        Fondeada f = fondeada();
        autorizarFalla(f, operador(), null, "AP-CU22-13");
        autorizarFalla(f, operador(), "  ", "AP-CU22-13");
    }

    @Test
    @DisplayName("rls · INVALIDO · firma ajena, de otro, de RETIRO, otra audiencia o sin MFA: AP-CU22-14 y nada cambia")
    void evidenciasInvalidas() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        UUID yo = riesgos.usuarioId();
        autorizarFalla(f, riesgos, emisor.firmaAjena(yo, autorizar(f.entregaId())), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.deOtro(autorizar(f.entregaId())), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.deRetiro(yo, autorizar(f.entregaId())), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.otraAudiencia(yo, autorizar(f.entregaId())), "AP-CU22-14");
        autorizarFalla(f, riesgos, emisor.sinMfa(yo, autorizar(f.entregaId())), "AP-CU22-14");
        autorizarFalla(f, riesgos, "no-es-un-jwt", "AP-CU22-14");
    }

    @Test
    @DisplayName(
            "rls · LIMITE · vencida hace un segundo: AP-CU22-14 (la evidencia no tiene el margen del token de acceso)")
    void vencidaSinMargen() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        autorizarFalla(f, riesgos, emisor.vencida(riesgos.usuarioId(), autorizar(f.entregaId())), "AP-CU22-14");
    }

    @Test
    @DisplayName("rls · LIMITE · la misma evidencia en una segunda entrega: AP-CU22-14 (un solo uso)")
    void reusoDelJti() {
        Fondeada primera = fondeada();
        Fondeada segunda = fondeada();
        ContextoSesion riesgos = operador();
        String evidencia = emisor.conJti(riesgos.usuarioId(), UUID.randomUUID(), autorizar(primera.entregaId()));
        comoServicio(() -> autorizarCU.autorizar(primera.entregaId(), evidencia, riesgos));

        autorizarFalla(segunda, riesgos, evidencia, "AP-CU22-14");
    }

    @Test
    @DisplayName("rls · LIMITE · si el acto revierte (validacion bloqueante), la evidencia NO se gasto y sirve despues")
    void actoQueReviertNoGasta() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        String evidencia = emisor.correcta(riesgos.usuarioId(), autorizar(f.entregaId()));
        UUID regla = fixtura.regla("REGLA-" + UUID.randomUUID().toString().substring(0, 6), true);
        UUID validacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO entregas.validacion_pre_entrega
                    (id, entrega_id, regla_id, resultado, valor_esperado, valor_obtenido, es_bloqueante)
                VALUES (?, ?, ?, 'RECHAZADA', 'sin mora', 'con mora', true)""",
                validacion,
                f.entregaId(),
                regla);

        autorizarFalla(f, riesgos, evidencia, "AP-CU22-02");

        dslFixtura.execute(
                "UPDATE entregas.validacion_pre_entrega SET resultado = 'APROBADA' WHERE id = ?", validacion);
        assertThat(comoServicio(() -> autorizarCU.autorizar(f.entregaId(), evidencia, riesgos))
                        .estado())
                .isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName(
            "rls · LIMITE · en convivencia, sin evidencia pasa; una evidencia presente e invalida se rechaza igual")
    void convivencia() {
        Fondeada f = fondeada();
        ContextoSesion riesgos = operador();
        assertThatThrownBy(() -> comoServicio(() -> autorizarEnConvivencia.autorizar(
                        f.entregaId(), emisor.deOtro(autorizar(f.entregaId())), riesgos)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-14"));

        assertThat(comoServicio(() -> autorizarEnConvivencia.autorizar(f.entregaId(), null, riesgos))
                        .estado())
                .isEqualTo("AUTORIZADA");
        assertThat(consumos(f.entregaId())).isZero();
    }
}
