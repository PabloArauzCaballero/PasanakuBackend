package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega.Resolucion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-162 · lo que entra de publicidad: abrir, contestar desde la compra y cerrar.
 */
class CU162EventosDelReclamoTest extends BaseDeReclamoDeEntrega {

    @Test
    @DisplayName(
            "Dado un reclamo de entrega nuevo · Cuando el evento llega dos veces · Entonces hay un solo reclamo y un"
                    + " solo ticket del cliente, con el plazo que fijó publicidad")
    void abrir() {
        abre();
        abre();

        VistaTicket t = delCliente();
        assertThat(pedir.listar(10, null, como(cliente)).elementos()).hasSize(1);
        assertThat(t.referencia().tipo()).isEqualTo("COMPRA");
        assertThat(t.referencia().id()).isEqualTo(compra);
        assertThat(t.reclamo().estado()).isEqualTo("ESPERANDO_CLIENTE");
        assertThat(t.reclamo().motivo()).isEqualTo(MOTIVO);
        assertThat(t.reclamo().monto()).isEqualTo("150.00");
        assertThat(t.reclamo().moneda()).isEqualTo("BOB");
        assertThat(t.reclamo().venceRespuestaEn()).isEqualTo(hasta);
        assertThat(ficha(t.id()).proximoVencimientoEn()).isEqualTo(hasta);
        assertThat(eventos("ticket_respondido", t.id()))
                .as("el cliente se entera")
                .isEqualTo(1);
        assertThat(pedir.listar(10, null, como(vendedor)).elementos()).isEmpty();
    }

    @Test
    @DisplayName("reintento: lo que el cliente contestó desde su compra entra al hilo una sola vez")
    void contestaDesdeLaCompra() {
        UUID t = abierto();
        for (int i = 0; i < 2; i++) {
            consumidor.alResponder(mensaje("{\"reclamoId\":\"%s\",\"motivo\":\"Nunca vino\"}".formatted(reclamo)));
        }
        var hilo = conversar
                .listar(t, Lado.PERSONA, null, null, 10, IP, como(cliente))
                .elementos();
        assertThat(hilo).singleElement().satisfies(m -> {
            assertThat(m.esMio()).isTrue();
            assertThat(m.texto()).isEqualTo("Nunca vino");
        });
        assertThat(delCliente().reclamo().estado()).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName("Dado un reclamo abierto · Cuando el cliente muestra el código y la entrega se confirma · Entonces el"
            + " reclamo y el ticket se cierran sin resolución")
    void entregaConfirmada() {
        UUID t = tomado();
        cierra();
        cierra();
        var v = delCliente();
        assertThat(v.estado()).isEqualTo("CERRADO");
        assertThat(v.reclamo().estado()).isEqualTo("CERRADO");
        assertThat(v.reclamo().resolucion()).isNull();
        assertThat(eventos("reclamo_de_entrega_resuelto", reclamo)).isZero();
        CU160PedirAyudaTest.rechaza(
                () -> resolver.resolver(t, Resolucion.CLIENTE, DECISION, como(operador)), "AP-CU162-02");
    }

    @Test
    @DisplayName(
            "fuera de orden: el cierre que llega antes que la apertura se reintenta, y el que llega tarde no cambia"
                    + " lo resuelto")
    void fueraDeOrden() {
        assertThatThrownBy(this::cierra).isInstanceOf(IllegalStateException.class);
        UUID t = tomado();
        resolver.resolver(t, Resolucion.CLIENTE, DECISION, como(operador));
        cierra();
        assertThat(delCliente().reclamo().estado()).isEqualTo("RESUELTO");
    }

    @Test
    @DisplayName(
            "rechaza un evento ilegible, sin un campo, con un importe que no es del contrato o sin partes distintas")
    void invalidos() {
        String bueno = cuerpo(vendedor);
        for (String malo : new String[] {
            null,
            "{no es json",
            "{}",
            bueno.replace("150.00", "-1.00"),
            bueno.replace("150.00", "150"),
            bueno.replace("BOB", "bolivianos"),
            bueno.replace(MOTIVO, " "),
            bueno.replace(hasta.toString(), "mañana"),
            cuerpo(cliente)
        }) {
            assertThatThrownBy(() -> consumidor.alAbrir(mensaje(malo)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .satisfies(e -> assertThat(String.valueOf(e)).doesNotContain(MOTIVO));
        }
        assertThat(pedir.listar(10, null, como(cliente)).elementos()).isEmpty();
    }
}
