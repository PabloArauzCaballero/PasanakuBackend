package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-68 · R-GRP-27: firma de la sesión y administrador solo por su camino. SQL directo con {@code svc_grupos}. */
class CU68FirmaTest extends BaseDeSustitucion {

    private void directo(String sql, Object... valores) {
        transaccion.execute(tx -> datos.conContexto(otra, d -> d.execute(sql, valores)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "UPDATE grupos.participante SET es_organizador=true WHERE id=?::uuid",
                "UPDATE grupos.participante SET es_organizador=false WHERE grupo_id = (SELECT grupo_id FROM grupos.participante WHERE id=?::uuid)"
            })
    @DisplayName("rechaza por R-GRP-27 cambiar el administrador suelto, directo en la base")
    void administradorSuelto(String sql) {
        assertThatThrownBy(() -> directo(sql, entrante)).hasStackTraceContaining("R-GRP-27");

        assertThat(administrador()).isEqualTo(saliente);
    }

    @Test
    @DisplayName("rechaza por R-GRP-27 poner a otra persona en el lugar del administrador")
    void lugarDelAdministrador() {
        var antes = usuarioDe(saliente);
        var ajena = fixtura.usuario();

        assertThatThrownBy(() -> directo("UPDATE grupos.participante SET usuario_id=? WHERE id=?", ajena, saliente))
                .hasStackTraceContaining("R-GRP-27");

        assertThat(usuarioDe(saliente)).isEqualTo(antes);
    }

    @Test
    @DisplayName("rechaza por R-GRP-27 pedir a nombre de otra persona")
    void pedidoAjeno() {
        assertThatThrownBy(() -> directo(
                        "INSERT INTO grupos.solicitud_sustitucion (id, grupo_id, saliente_participante_id, entrante_participante_id, clave_idempotencia, motivo, solicitada_por, solicitada_en, correlacion_id) VALUES (gen_random_uuid(), ?, ?, ?, gen_random_uuid(), 'x', ?, now(), gen_random_uuid())",
                        grupo,
                        saliente,
                        entrante,
                        quien.usuarioId()))
                .hasStackTraceContaining("la firma la pone quien tiene la sesión");
    }

    @Test
    @DisplayName("rechaza por R-GRP-27 rechazar o aplicar a nombre de otra persona")
    void decisionAjena() {
        var pedido = pedido();
        var tercera = delPersonal(fixtura.usuario()).usuarioId();

        assertThatThrownBy(() -> directo(
                        "UPDATE grupos.solicitud_sustitucion SET rechazada_por=?, rechazada_en=now(), motivo_rechazo='no' WHERE id=?",
                        tercera,
                        pedido.id()))
                .hasStackTraceContaining("la firma la pone quien tiene la sesión");
        assertThatThrownBy(() -> insertarDirecto(pedido.id(), entrante, tercera))
                .hasStackTraceContaining("la firma la pone quien tiene la sesión");

        assertThat(pendientes()).contains(pedido.id());
        assertThat(sustituciones()).isZero();
    }
}
