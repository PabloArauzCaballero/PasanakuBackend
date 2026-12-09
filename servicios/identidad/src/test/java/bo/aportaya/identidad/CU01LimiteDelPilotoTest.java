package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D31 · tope del piloto (AP-CU01-14), contra Postgres real. La base de pruebas se comparte entre clases, asi que el
 * tope se arma RELATIVO a las cuentas con plaza de antes: «la 100.ª entra, la 101.ª no» sobre cien lugares libres. Los
 * telefonos y documentos son sinteticos.
 */
class CU01LimiteDelPilotoTest extends BaseDeCU01 {

    private static final AtomicInteger SECUENCIA = new AtomicInteger(4_000_000);

    private int conPlaza() {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM identidad.usuario u
                         WHERE u.estado IN ('ACTIVO','PENDIENTE_VERIFICACION','INCOMPLETO_KYC','SUSPENDIDO','BLOQUEADO_SEGURIDAD')
                           AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno ui WHERE ui.usuario_id = u.id)
                        """)
                .get(0, Integer.class);
    }

    private bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro nueva() {
        int n = SECUENCIA.incrementAndGet();
        return entrada("+5917" + n, String.valueOf(n), true, true);
    }

    @Test
    @DisplayName(
            "Rechaza la persona 101 (correcto y limite): con cien lugares libres la persona 100 entra y la 101 sale como AP-CU01-14")
    void laCienEntraYLaCientoUnaNo() {
        int antes = conPlaza();
        var conTope = registrarConTope(antes + 100);

        for (int i = 1; i <= 100; i++) {
            var salida = transaccion.execute(tx -> conTope.ejecutar(nueva(), contexto()));
            assertThat(salida.usuarioId()).as("persona %d entra", i).isNotNull();
        }
        assertThat(conPlaza()).isEqualTo(antes + 100);

        assertThatThrownBy(() -> transaccion.execute(tx -> conTope.ejecutar(nueva(), contexto())))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-14");
                    assertThat(e.detalle()).containsEntry("maximo", antes + 100);
                });
        assertThat(conPlaza()).as("el rechazo no deja una cuenta a medias").isEqualTo(antes + 100);
    }

    @Test
    @DisplayName(
            "Rechaza en pausa (invalido): con tope 0 no se abre ninguna cuenta y las existentes siguen; tope negativo no arranca")
    void conTopeCeroSePausa() {
        var existente = transaccion.execute(tx -> registrarUsuario.ejecutar(nueva(), contexto()));
        int antes = conPlaza();
        var pausado = registrarConTope(0);

        assertThatThrownBy(() -> transaccion.execute(tx -> pausado.ejecutar(nueva(), contexto())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU01-14"));

        assertThat(conPlaza()).isEqualTo(antes);
        assertThat(dsl.fetchOne("SELECT estado FROM identidad.usuario WHERE id = ?", existente.usuarioId())
                        .get(0, String.class))
                .isNotEqualTo("ELIMINADO");
        assertThatThrownBy(() -> registrarConTope(-1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("aportaya.piloto.max-personas");
    }
}
