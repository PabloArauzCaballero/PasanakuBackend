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

    @Test
    @DisplayName("los mensajes se paginan por secuencia hacia atras y hacia adelante; la ubicacion vuelve exacta")
    void mensajesPorSecuencia() {
        UUID cliente = usuario();
        UUID atencion = usuario();
        UUID c = conversacion(cliente, atencion);
        for (int i = 1; i <= 5; i++) {
            enviarTexto(c, i % 2 == 0 ? atencion : cliente, "mensaje " + i);
        }
        var ubicacion = new bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar(
                UUID.randomUUID(),
                "UBICACION",
                null,
                null,
                new java.math.BigDecimal("-17.78333"),
                new java.math.BigDecimal("-63.18"),
                "Plaza principal");
        cu152.enviarComo(c, ubicacion, como(cliente));

        var ultimos = cu152.listar(c, null, null, 3, como(cliente));
        assertThat(ultimos.elementos()).extracting(v -> v.secuencia()).containsExactly(4L, 5L, 6L);
        assertThat(ultimos.hayAnteriores()).isTrue();
        assertThat(ultimos.hayPosteriores()).isFalse();
        var punto = ultimos.elementos().getLast();
        assertThat(punto.latitud()).hasToString("-17.78333");
        assertThat(punto.longitud()).hasToString("-63.18000");
        assertThat(punto.etiquetaUbicacion()).isEqualTo("Plaza principal");
        assertThat(punto.esMio()).isTrue();
        assertThat(punto.entregado()).isFalse();

        var antes = cu152.listar(c, null, null, 3, como(atencion));
        assertThat(antes.elementos().getLast().esMio()).isFalse();
        assertThat(antes.elementos().getLast().idCliente())
                .as("el idCliente ajeno no viaja")
                .isNull();

        var atras = cu152.listar(c, 4L, null, 2, como(cliente));
        assertThat(atras.elementos()).extracting(v -> v.secuencia()).containsExactly(2L, 3L);
        var adelante = cu152.listar(c, null, 4L, 10, como(cliente));
        assertThat(adelante.elementos()).extracting(v -> v.secuencia()).containsExactly(5L, 6L);
        assertThatThrownBy(() -> cu152.listar(c, 4L, 2L, 10, como(cliente)))
                .isInstanceOf(bo.aportaya.conversaciones.dominio.chat.ErroresDelChat.ConsultaInvalida.class);
        assertThat(cu151.ver(c, como(atencion)).noLeidos())
                .as("3 del cliente sin leer por el socio")
                .isEqualTo(4);
    }
}
