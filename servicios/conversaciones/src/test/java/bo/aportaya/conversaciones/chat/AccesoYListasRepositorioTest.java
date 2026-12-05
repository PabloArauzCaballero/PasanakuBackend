package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.Cursor;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que no es un criterio gherkin de un CU pero si contrato: el acceso por objeto desde los dos lados y la paginacion
 * con cursor estable de las listas (regla 96.6). PostgreSQL real.
 */
class AccesoYListasRepositorioTest extends BaseDelChat {

    @Test
    @DisplayName("el socio ATENCION ve la conversacion de su lado y la lista del cliente pagina con cursor estable")
    void ladoDelSocioYPaginacion() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID primera = conversacion(cliente, atencion);
        conversacion(cliente, usuario());
        conversacion(cliente, usuario());

        assertThat(cu151.ver(primera, como(atencion)).miLado()).isEqualTo(Lado.SOCIO);
        assertThat(acceso.ladoDe(atencion, primera)).contains(Lado.SOCIO);
        assertThat(acceso.ladoDe(UUID.randomUUID(), primera)).isEmpty();

        var p1 = cu151.listarMias(2, null, como(cliente));
        var p2 = cu151.listarMias(2, p1.proximoCursor(), como(cliente));
        assertThat(p1.elementos()).hasSize(2);
        assertThat(p2.elementos()).hasSize(1);
        assertThat(p2.proximoCursor()).isNull();
        assertThat(p1.elementos().stream().map(v -> v.conversacionId()))
                .doesNotContainAnyElementsOf(
                        p2.elementos().stream().map(v -> v.conversacionId()).toList());
        assertThatThrownBy(() -> cu151.listarMias(2, "no-es-un-cursor", como(cliente)))
                .isInstanceOf(Cursor.Ilegible.class);
    }
}
