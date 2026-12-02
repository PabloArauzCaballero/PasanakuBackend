package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-27 · P-25b (decision de Pablo del 2026-12-02, vinculante): una cuenta RECHAZADA no queda trabada. El titular
 * re-registra la MISMA cuenta real (su pedido de revision) → EN_REVISION; un SEGUNDO operador, distinto del que rechazo
 * y del titular, con step-up v2 (mismo acto {@code VERIFICAR_CUENTA_DESTINO}, recurso = la cuenta, sin monto) toma una
 * decision NUEVA en otra fila append-only; la anterior queda intacta. ROL REAL {@code svc_entregas}, base real; el
 * emisor de la evidencia es un DOBLE declarado (regla 65). Tres niveles: correcto (rechazo → revision por otro →
 * VERIFICADA), limite (el mismo operador que rechazo → 403; dos revisiones a la vez → una gana; doble pedido de
 * revision → uno) e invalido (sin step-up; revisar una VERIFICADA o una RECHAZADA sin pedido; la base rechaza al que
 * rechazo como revisor por cualquier camino).
 */
class CU18RevisionPorSegundoOperadorTest extends BaseDeVerificacionPorOperador {

    record Rechazada(Cuenta cuenta, ContextoSesion quienRechazo, UUID decisionId) {}

    Rechazada rechazadaConRevisionPedida() {
        Cuenta c = pendiente();
        ContextoSesion a = operador();
        var rechazo = decidir(c.cuentaId(), "RECHAZADA", evidencia(a, c.cuentaId()), "rech-" + c.cuentaId(), a);
        assertThat(reRegistrar(c)).isEqualTo("EN_REVISION");
        return new Rechazada(c, a, rechazo.verificacionId());
    }

    @Test
    @DisplayName("Dada una cuenta RECHAZADA por un operador · Cuando su titular la vuelve a registrar · Entonces"
            + " es la misma cuenta y queda EN_REVISION · Y el pedido queda en la bitácora y se anuncia sin"
            + " datos de la cuenta")
    void reRegistrarPideRevision() {
        Rechazada r = rechazadaConRevisionPedida();
        UUID id = r.cuenta().cuentaId();

        assertThat(estado(id)).isEqualTo("EN_REVISION");
        assertThat(contar(
                        "SELECT count(*) FROM entregas.cuenta_bancaria_beneficiario WHERE usuario_id = ?",
                        r.cuenta().titularId()))
                .isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ? AND actor_usuario_id = ?
                        AND valor_nuevo::text LIKE '%EN_REVISION%'""",
                        id, r.cuenta().titularId()))
                .isEqualTo(1);
        assertThat(eventos(id, "entregas.cuenta_destino_revision_pedida")).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*) FROM entregas.evento_dominio WHERE agregado_id = ?
                        AND tipo = 'entregas.cuenta_destino_revision_pedida'
                        AND (payload::text LIKE '%6677%' OR payload::text LIKE '%6100200%'
                             OR payload::text LIKE '%Sintetico%')""",
                        id))
                .isZero();
        // Pedirla otra vez no duplica nada (el UPDATE con la precondicion deja pasar uno).
        assertThat(reRegistrar(r.cuenta())).isEqualTo("EN_REVISION");
        assertThat(eventos(id, "entregas.cuenta_destino_revision_pedida")).isEqualTo(1);
        assertThat(decisiones(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("Dada una cuenta EN_REVISION que rechazó un operador · Cuando otro operador la verifica con su"
            + " segundo factor · Entonces la cuenta queda VERIFICADA con enfriamiento · Y la decisión"
            + " anterior sigue intacta en otra fila")
    void segundoOperadorVerifica() {
        Rechazada r = rechazadaConRevisionPedida();
        UUID id = r.cuenta().cuentaId();
        ContextoSesion b = operador();

        var salida = decidir(id, "VERIFICADA", evidencia(b, id), "rev-" + id, b);

        assertThat(salida.esNueva()).isTrue();
        assertThat(salida.estado()).isEqualTo("VERIFICADA");
        assertThat(salida.disponibleDesde()).isNotNull();
        assertThat(estado(id)).isEqualTo("VERIFICADA");
        assertThat(decisiones(id)).isEqualTo(2);
        var original = dslFixtura.fetchOne(
                "SELECT decision, verificada_por, revisa_a_id FROM entregas.verificacion_cuenta_destino WHERE id = ?",
                r.decisionId());
        assertThat(original.get(0, String.class)).isEqualTo("RECHAZADA");
        assertThat(original.get(1, UUID.class)).isEqualTo(r.quienRechazo().usuarioId());
        assertThat(original.get(2, UUID.class)).isNull();
        var revision = dslFixtura.fetchOne(
                "SELECT verificada_por, revisa_a_id FROM entregas.verificacion_cuenta_destino WHERE id = ?",
                salida.verificacionId());
        assertThat(revision.get(0, UUID.class)).isEqualTo(b.usuarioId());
        assertThat(revision.get(1, UUID.class)).isEqualTo(r.decisionId());
        assertThat(dslFixtura.fetchValue(
                        "SELECT verificacion_ref FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?", id))
                .isEqualTo(salida.verificacionId().toString());
        assertThat(eventos(id, "entregas.cuenta_destino_verificada")).isEqualTo(1);
        // Verificada por revision tampoco cobra antes del enfriamiento (91.3.3).
        assertThat(comoServicio(() -> cuentaCU.disponibilidad(
                                id, contextoDe(r.cuenta().titularId())))
                        .disponible())
                .isFalse();
    }

    @Test
    @DisplayName("rechaza · P-25b · LIMITE · el operador que rechazo no revisa su propia decision: 403 AP-CU18-15 sin"
            + " efecto ni gasto de evidencia")
    void mismoOperadorNoRevisa() {
        Rechazada r = rechazadaConRevisionPedida();
        UUID id = r.cuenta().cuentaId();
        ContextoSesion a = r.quienRechazo();

        falla(() -> decidir(id, "VERIFICADA", evidencia(a, id), "otra-vez-" + id, a), "AP-CU18-15");
        assertThat(estado(id)).isEqualTo("EN_REVISION");
        assertThat(decisiones(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · P-25b · LIMITE · dos operadores revisan a la vez: una sola decision gana, el otro recibe"
            + " 409 AP-CU18-12")
    void dosRevisionesConcurrentes() throws Exception {
        Rechazada r = rechazadaConRevisionPedida();
        UUID id = r.cuenta().cuentaId();
        ContextoSesion b = operador();
        ContextoSesion c = operador();
        String eb = evidencia(b, id);
        String ec = evidencia(c, id);

        var res = carrera(
                id,
                () -> resultado(() -> decidir(id, "VERIFICADA", eb, "rb-" + id, b)),
                () -> resultado(() -> decidir(id, "RECHAZADA", ec, "rc-" + id, c)));

        assertThat(res).filteredOn(x -> x.startsWith("OK:")).hasSize(1);
        assertThat(res).filteredOn(x -> x.equals("ERR:AP-CU18-12")).hasSize(1);
        assertThat(decisiones(id)).isEqualTo(2);
        assertThat(contar(
                        "SELECT count(*) FROM entregas.verificacion_cuenta_destino WHERE revisa_a_id = ?",
                        r.decisionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · P-25b · INVALIDO · la revision sin step-up es AP-CU18-08 y la cuenta sigue EN_REVISION")
    void revisionSinStepUp() {
        Rechazada r = rechazadaConRevisionPedida();
        UUID id = r.cuenta().cuentaId();
        ContextoSesion b = operador();

        falla(() -> decidir(id, "VERIFICADA", null, "sin-" + id, b), "AP-CU18-08");
        falla(() -> decidir(id, "VERIFICADA", evidencia(b, UUID.randomUUID()), "ajena-" + id, b), "AP-CU18-09");
        assertThat(estado(id)).isEqualTo("EN_REVISION");
        assertThat(decisiones(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · P-25b · INVALIDO · no se revisa una cuenta no rechazada (VERIFICADA) ni una RECHAZADA sin"
            + " pedido de revision: 409 AP-CU18-12; re-registrar una VERIFICADA no la cambia")
    void soloSeRevisaUnaRechazadaConPedido() {
        Cuenta v = pendiente();
        ContextoSesion a = operador();
        decidir(v.cuentaId(), "VERIFICADA", evidencia(a, v.cuentaId()), "v-" + v.cuentaId(), a);
        ContextoSesion b = operador();
        falla(
                () -> decidir(v.cuentaId(), "RECHAZADA", evidencia(b, v.cuentaId()), "v2-" + v.cuentaId(), b),
                "AP-CU18-12");
        assertThat(reRegistrar(v)).isEqualTo("VERIFICADA");
        assertThat(estado(v.cuentaId())).isEqualTo("VERIFICADA");

        Cuenta x = pendiente();
        decidir(x.cuentaId(), "RECHAZADA", evidencia(a, x.cuentaId()), "x-" + x.cuentaId(), a);
        falla(
                () -> decidir(x.cuentaId(), "VERIFICADA", evidencia(b, x.cuentaId()), "x2-" + x.cuentaId(), b),
                "AP-CU18-12");
        assertThat(estado(x.cuentaId())).isEqualTo("RECHAZADA");
        assertThat(decisiones(x.cuentaId())).isEqualTo(1);
        assertThat(decisiones(v.cuentaId())).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · P-25b · INVALIDO · R-DES-08 en la base: el que rechazo no se inserta como revisor, ni se"
            + " revisa una decision ajena, por ningun camino")
    void laBaseRechazaAlMismoRevisor() {
        Rechazada r = rechazadaConRevisionPedida();
        UUID id = r.cuenta().cuentaId();
        String insertar =
                """
                SET LOCAL ROLE svc_entregas;
                INSERT INTO entregas.verificacion_cuenta_destino
                    (cuenta_destino_id, verificada_por, decision, motivo, jti, clave_idempotencia, decidida_en,
                     revisa_a_id)
                VALUES ('%s', '%s', 'VERIFICADA', 'revision directa', gen_random_uuid(), '%s', now(), '%s')""";

        assertThat(rechazaLaBase(insertar.formatted(id, r.quienRechazo().usuarioId(), "d1-" + id, r.decisionId())))
                .contains("R-DES-08");
        Cuenta otra = pendiente();
        assertThat(rechazaLaBase(
                        insertar.formatted(otra.cuentaId(), operador().usuarioId(), "d2-" + id, r.decisionId())))
                .contains("R-DES-08");
        assertThat(decisiones(id)).isEqualTo(1);
        assertThat(estado(id)).isEqualTo("EN_REVISION");
    }
}
