package bo.aportaya.notificaciones.dominio;

import static bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.recursoDelPedido;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RecursoDelPedidoTest {

    private static final UUID PROVEEDOR = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Test
    @DisplayName("contrato: los mismos tres valores que calcula el backoffice (recurso-del-pedido.spec.ts)")
    void mismosValoresQueElBackoffice() {
        assertThat(recursoDelPedido(PROVEEDOR, Accion.ENCENDER, null))
                .hasToString("250ff27d-7905-8a03-b491-741ef24002c5");
        assertThat(recursoDelPedido(PROVEEDOR, Accion.APAGAR, null))
                .hasToString("a6085e9a-156f-89a6-a958-f273463442bb");
        assertThat(recursoDelPedido(PROVEEDOR, Accion.PRIORIDAD, 12))
                .hasToString("d6b2ef48-a0ab-8d55-aa39-d3c1e7fde7b7");
    }
}
