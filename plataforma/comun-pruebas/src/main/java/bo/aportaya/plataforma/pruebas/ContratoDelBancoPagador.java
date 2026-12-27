package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.BancoPagador;
import bo.aportaya.plataforma.dominio.BancoPagador.Estado;
import bo.aportaya.plataforma.dominio.BancoPagador.Respuesta;
import bo.aportaya.plataforma.dominio.BancoPagador.Salida;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que todo adaptador de {@link BancoPagador} tiene que cumplir antes de que salga plata por el (condicion 175). Un adaptador
 * nuevo implementa esta interfaz; si una prueba no se puede escribir contra ese banco, el banco no sirve para esto.
 */
public interface ContratoDelBancoPagador {

    BancoPagador banco();

    /** El banco termina esa operacion, por su lado. */
    void termina(UUID clave, boolean pagada) throws Exception;

    /** El proximo pedido llega y queda hecho, pero la respuesta no vuelve. Falso si el adaptador no tiene red de por medio. */
    boolean pierdeLaProximaRespuesta() throws Exception;

    /** Cuantas operaciones hizo el banco, contadas de su lado. */
    int operaciones() throws Exception;

    private static Salida salida(String importe) {
        return new Salida(UUID.randomUUID(), Dinero.de(importe, Moneda.BOB), UUID.randomUUID());
    }

    private Respuesta loQueSabe(Salida s) {
        UUID operacionId = s.clave();
        return banco().consultar(operacionId).orElseThrow();
    }

    @Test
    @DisplayName("contrato · una clave que el banco no conoce contesta vacio, nunca un rechazo")
    default void desconocida() {
        assertThat(banco().consultar(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("contrato · pedido repetido: la misma clave hace una sola operacion, y manda el primer importe")
    default void pedidoRepetido() throws Exception {
        int antes = operaciones();
        Salida s = salida("395.00");
        banco().pedir(s);
        Respuesta primera = loQueSabe(s);
        banco().pedir(s);
        intentar(new Salida(s.clave(), Dinero.de("9999.00", Moneda.BOB), s.destino()));

        assertThat(operaciones() - antes).isEqualTo(1);
        Respuesta ahora = loQueSabe(s);
        assertThat(ahora.esDe(s)).isTrue();
        assertThat(ahora.referenciaDelBanco()).isEqualTo(primera.referenciaDelBanco());
    }

    @Test
    @DisplayName("contrato · respuesta perdida: la consulta la encuentra y pedir de nuevo no hace otra")
    default void respuestaPerdida() throws Exception {
        int antes = operaciones();
        Salida s = salida("120.50");
        if (pierdeLaProximaRespuesta()) {
            assertThat(intentar(s))
                    .as("sin respuesta se avisa: no se da por hecho")
                    .isPresent();
        } else {
            banco().pedir(s);
        }

        assertThat(loQueSabe(s).esDe(s)).isTrue();
        assertThat(loQueSabe(s).estado()).isNotEqualTo(Estado.RECHAZADA);
        banco().pedir(s);
        assertThat(operaciones() - antes).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "contrato · rechazo tardio: primero en curso, despues rechazada con motivo; repetir el pedido no la revive")
    default void rechazoTardio() throws Exception {
        Salida s = salida("80.00");
        banco().pedir(s);
        assertThat(loQueSabe(s).estado()).isEqualTo(Estado.EN_CURSO);

        termina(s.clave(), false);

        assertThat(loQueSabe(s).estado()).isEqualTo(Estado.RECHAZADA);
        assertThat(loQueSabe(s).motivo()).isPresent();
        int antes = operaciones();
        intentar(s);
        assertThat(loQueSabe(s).estado()).isEqualTo(Estado.RECHAZADA);
        assertThat(operaciones()).isEqualTo(antes);
    }

    @Test
    @DisplayName("contrato · pagada: con fecha y referencia del banco, igual todas las veces que se pregunte")
    default void pagada() throws Exception {
        Salida s = salida("80.00");
        banco().pedir(s);
        termina(s.clave(), true);

        Respuesta r = loQueSabe(s);
        assertThat(r.estado()).isEqualTo(Estado.PAGADA);
        assertThat(r.referenciaDelBanco()).isNotBlank();
        assertThat(loQueSabe(s)).isEqualTo(r);
    }

    private Optional<ErrorDeNegocio> intentar(Salida s) {
        try {
            banco().pedir(s);
            return Optional.empty();
        } catch (ErrorDeNegocio sinRespuesta) {
            return Optional.of(sinRespuesta);
        }
    }
}
