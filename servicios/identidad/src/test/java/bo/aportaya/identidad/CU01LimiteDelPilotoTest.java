package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D31 · tope del piloto (AP-CU01-14), contra Postgres real. La base de pruebas se comparte entre clases, asi que el
 * tope se arma RELATIVO a las cuentas con plaza de antes: «la ultima plaza entra y la siguiente no» sobre {@value #PLAZAS} lugares libres. Los
 * telefonos y documentos son sinteticos.
 */
class CU01LimiteDelPilotoTest extends BaseDeCU01 {

    /** Lugares libres del borde. Chico a proposito: la base se comparte y otras pruebas arman la app con el tope real de 100. */
    private static final int PLAZAS = 3;

    private static final AtomicInteger SECUENCIA = new AtomicInteger(9_000_000);

    private int conPlaza() {
        return siembra.fetchOne(
                        """
                        SELECT count(*)::int FROM identidad.usuario u
                         WHERE u.estado IN ('ACTIVO','PENDIENTE_VERIFICACION','INCOMPLETO_KYC','SUSPENDIDO','BLOQUEADO_SEGURIDAD')
                           AND NOT EXISTS (SELECT 1 FROM identidad.usuario_interno ui WHERE ui.usuario_id = u.id)
                        """)
                .get(0, Integer.class);
    }

    private bo.aportaya.identidad.aplicacion.CU01RegistrarUsuario.EntradaRegistro nueva() {
        int n = SECUENCIA.incrementAndGet();
        return entrada(TelefonosDePrueba.unico(), String.valueOf(n), true, true);
    }

    @Test
    @DisplayName(
            "Rechaza la persona N+1 (correcto y limite): con N lugares libres la ultima entra y la siguiente sale como AP-CU01-14")
    void laCienEntraYLaCientoUnaNo() {
        int antes = conPlaza();
        var conTope = registrarConTope(antes + PLAZAS);

        for (int i = 1; i <= PLAZAS; i++) {
            var salida = transaccion.execute(tx -> conTope.ejecutar(nueva(), contexto()));
            assertThat(salida.usuarioId()).as("persona %d entra", i).isNotNull();
        }
        assertThat(conPlaza()).isEqualTo(antes + PLAZAS);

        assertThatThrownBy(() -> transaccion.execute(tx -> conTope.ejecutar(nueva(), contexto())))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU01-14");
                    assertThat(e.detalle()).containsEntry("maximo", antes + PLAZAS);
                });
        assertThat(conPlaza()).as("el rechazo no deja una cuenta a medias").isEqualTo(antes + PLAZAS);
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
        assertThat(siembra.fetchOne("SELECT estado FROM identidad.usuario WHERE id = ?", existente.usuarioId())
                        .get(0, String.class))
                .isNotEqualTo("ELIMINADO");
        assertThatThrownBy(() -> registrarConTope(-1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("aportaya.piloto.max-personas");
    }
}
