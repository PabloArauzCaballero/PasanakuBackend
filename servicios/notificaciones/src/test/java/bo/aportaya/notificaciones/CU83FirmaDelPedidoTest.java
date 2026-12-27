package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.recursoDelPedido;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Estado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-83 · el segundo factor de quien propone vale para ESE pedido: proveedor, accion y prioridad. */
class CU83FirmaDelPedidoTest extends BaseDeCambiosDeProveedor {

    private void noSirve(String firma, Accion accion, Integer prioridad) {
        rechaza("AP-CU83-16", () -> proponer(ana, accion, prioridad, firma, UUID.randomUUID()));
    }

    @Test
    @DisplayName(
            "rechaza: la firma de encender no apaga ni cambia la prioridad, y la de una prioridad no sirve para otra")
    void laFirmaDiceElSentido() {
        noSirve(firma(ana, Accion.ENCENDER, null), Accion.APAGAR, null);
        noSirve(firma(ana, Accion.ENCENDER, null), Accion.PRIORIDAD, 2);
        noSirve(firma(ana, Accion.APAGAR, null), Accion.PRIORIDAD, 2);
        noSirve(firma(ana, Accion.PRIORIDAD, 2), Accion.PRIORIDAD, 20);
        noSirve(firma(ana, Accion.PRIORIDAD, 2), Accion.APAGAR, null);
        noSirve(IDENTIDAD.correcta(ana.usuarioId(), proveedor), Accion.APAGAR, null);
        noSirve(
                IDENTIDAD.correcta(ana.usuarioId(), recursoDelPedido(UUID.randomUUID(), Accion.APAGAR, null)),
                Accion.APAGAR,
                null);
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .isZero();

        assertThat(proponer(ana, Accion.PRIORIDAD, 2).estado()).isEqualTo(Estado.PENDIENTE);
    }
}
