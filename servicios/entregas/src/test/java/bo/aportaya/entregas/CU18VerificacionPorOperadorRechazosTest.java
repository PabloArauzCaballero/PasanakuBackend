package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador;
import bo.aportaya.entregas.aplicacion.CU18VerificarPorOperador.Entrada;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * P-25 · nivel INVALIDO del contrato: participante, titular (en el servicio y en la base, R-DES-08), evidencia ausente,
 * de otra cuenta, de otro acto, con monto, vencida o de otra persona, y entrada fuera del contrato. Nada cambia.
 */
class CU18VerificacionPorOperadorRechazosTest extends BaseDeVerificacionPorOperador {

    @Test
    @DisplayName(
            "rechaza · P-25 · INVALIDO · un participante, aun con evidencia ADMIN valida, recibe 403 AP-CU18-11 sin efecto")
    void participanteNoVerifica() {
        Cuenta c = pendiente();
        ContextoSesion participante = contextoDe(fixtura.usuario());

        falla(
                () -> decidir(
                        c.cuentaId(),
                        "VERIFICADA",
                        evidencia(participante, c.cuentaId()),
                        "part-" + c.cuentaId(),
                        participante),
                "AP-CU18-11");
        nadaCambio(c.cuentaId());
    }

    @Test
    @DisplayName(
            "rechaza · P-25 · INVALIDO · el titular, aunque sea operador, no verifica su propia cuenta (AP-CU18-10)")
    void titularNoSeVerifica() {
        Cuenta c = pendiente();
        ContextoSesion titularOperador = ContextoSesion.de(
                c.titularId(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));

        falla(
                () -> decidir(
                        c.cuentaId(),
                        "VERIFICADA",
                        evidencia(titularOperador, c.cuentaId()),
                        "tit-" + c.cuentaId(),
                        titularOperador),
                "AP-CU18-10");
        nadaCambio(c.cuentaId());
    }

    @Test
    @DisplayName(
            "rechaza · P-25 · INVALIDO · R-DES-08 en la base: el INSERT directo del titular como verificador se rechaza")
    void laBaseRechazaAlTitular() {
        Cuenta c = pendiente();

        String error = rechazaLaBase(
                """
                SET LOCAL ROLE svc_entregas;
                INSERT INTO entregas.verificacion_cuenta_destino
                    (cuenta_destino_id, verificada_por, decision, motivo, jti, clave_idempotencia, decidida_en)
                VALUES ('%s', '%s', 'VERIFICADA', 'autoverificacion directa', gen_random_uuid(), 'directo', now())"""
                        .formatted(c.cuentaId(), c.titularId()));

        assertThat(error).contains("R-DES-08");
        nadaCambio(c.cuentaId());
    }

    @Test
    @DisplayName(
            "rechaza · P-25 · INVALIDO · sin evidencia AP-CU18-08; de otra cuenta, otro acto, con monto o vencida AP-CU18-09")
    void evidenciaInvalida() {
        Cuenta c = pendiente();
        Cuenta otra = pendiente();
        ContextoSesion op = operador();
        UUID id = c.cuentaId();

        falla(() -> decidir(id, "VERIFICADA", null, "e0-" + id, op), "AP-CU18-08");
        falla(() -> decidir(id, "VERIFICADA", evidencia(op, otra.cuentaId()), "e1-" + id, op), "AP-CU18-09");
        falla(
                () -> decidir(
                        id,
                        "VERIFICADA",
                        emisor.correcta(
                                op.usuarioId(),
                                new EmisorDeEvidenciaDeOperador.Firma("ANULAR_DESEMBOLSO", id, null, null)),
                        "e2-" + id,
                        op),
                "AP-CU18-09");
        falla(
                () -> decidir(
                        id,
                        "VERIFICADA",
                        emisor.correcta(
                                op.usuarioId(),
                                new EmisorDeEvidenciaDeOperador.Firma("VERIFICAR_CUENTA_DESTINO", id, "1.00", "BOB")),
                        "e3-" + id,
                        op),
                "AP-CU18-09");
        falla(
                () -> decidir(id, "VERIFICADA", emisor.vencida(op.usuarioId(), verificar(id)), "e4-" + id, op),
                "AP-CU18-09");
        falla(() -> decidir(id, "VERIFICADA", emisor.deOtro(verificar(id)), "e5-" + id, op), "AP-CU18-09");
        nadaCambio(id);
    }

    @Test
    @DisplayName(
            "rechaza · P-25 · INVALIDO · cuenta inexistente AP-CU18-04; decision o motivo fuera del contrato AP-CU18-13")
    void entradaInvalida() {
        Cuenta c = pendiente();
        ContextoSesion op = operador();
        UUID inexistente = UUID.randomUUID();

        assertThatThrownBy(() -> decidir(inexistente, "VERIFICADA", evidencia(op, inexistente), "n-" + inexistente, op))
                .isInstanceOf(CU18VerificarPorOperador.CuentaNoEncontrada.class);
        falla(
                () -> decidir(c.cuentaId(), "APROBADA", evidencia(op, c.cuentaId()), "d-" + c.cuentaId(), op),
                "AP-CU18-13");
        falla(
                () -> comoServicio(() -> verificacionCU.decidir(
                        c.cuentaId(),
                        new Entrada("VERIFICADA", "corto", evidencia(op, c.cuentaId()), huella(c.cuentaId())),
                        "m-" + c.cuentaId(),
                        op)),
                "AP-CU18-13");
        falla(() -> decidir(c.cuentaId(), "VERIFICADA", evidencia(op, c.cuentaId()), " ", op), "AP-CU18-13");
        nadaCambio(c.cuentaId());
    }
}
