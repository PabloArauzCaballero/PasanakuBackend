package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Alta, renovacion y baja del token push contra PostgreSQL real y con el ROL DE PRODUCCION ({@code svc_notificaciones},
 * politicas de fila encendidas): lo que se afirma es lo que ve el emisor de push (CU-80), no lo que dice el codigo.
 * Los tokens son sinteticos.
 */
class CU80CanalPushConcurrenciaTest extends BaseDeCanalPush {

    @Test
    @DisplayName(
            "concurrencia: 8 altas simultaneas del MISMO token de la misma persona dejan una sola fila y ningun error")
    void mismoTokenEnParalelo() throws Exception {
        UUID ana = fixtura.usuario();

        List<Object> resultados =
                enParalelo(8, i -> () -> alta(ana, T1, "ANDROID").id());

        assertThat(resultados).allSatisfy(r -> assertThat(r).isInstanceOf(UUID.class));
        assertThat(resultados.stream().distinct().count()).isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: 8 tokens distintos a la vez de la misma persona dejan EXACTAMENTE un canal activo")
    void tokensDistintosEnParalelo() throws Exception {
        UUID ana = fixtura.usuario();

        List<Object> resultados = enParalelo(
                8,
                i -> () -> alta(ana, "token-paralelo-" + i + "-" + "c".repeat(30), "ANDROID")
                        .id());

        assertThat(resultados).allSatisfy(r -> assertThat(r).isInstanceOf(UUID.class));
        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isNotNull();
    }

    @Test
    @DisplayName("concurrencia: dos personas se disputan el mismo aparato a la vez: queda UNA fila, de una de las dos")
    void dosPersonasMismoToken() throws Exception {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();

        List<Object> resultados = enParalelo(
                2, i -> () -> alta(i == 0 ? ana : beto, T1, "ANDROID").id());

        assertThat(resultados).allSatisfy(r -> assertThat(r).isInstanceOf(UUID.class));
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE identificador = ?", T1))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM notificaciones.canal_vinculado WHERE identificador = ? AND estado = 'ACTIVO'",
                        T1))
                .isEqualTo(1);
    }
}
