package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisoDePedidoVencido;
import bo.aportaya.notificaciones.aplicacion.AvisoDePedidoVencido.PedidoVencido;
import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-80 · el aviso en la campana de quien pidio cambiar a un administrador y nadie lo decidio. Rol {@code svc_notificaciones}. */
class CU80PedidoVencidoTest extends BaseDeNotificaciones {

    @Test
    @DisplayName("reintento: el mismo evento, u otro del mismo pedido, deja un solo aviso y es de quien lo pidio")
    void unaVez() {
        transaccion.execute(estado -> {
            estado.setRollbackOnly();
            var caso = new AvisoDePedidoVencido(new Datos(dsl), new AvisoInternoRepositorio(), Reloj.delSistema());
            UUID quien = fixtura.usuario();
            UUID pedido = UUID.randomUUID();
            UUID grupo = UUID.randomUUID();
            UUID evento = UUID.randomUUID();
            var primero = new PedidoVencido(evento, pedido, grupo, quien, UUID.randomUUID());

            dsl.execute("SET LOCAL ROLE svc_notificaciones");
            assertThat(caso.registrar(primero)).isTrue();
            assertThat(caso.registrar(primero)).isFalse();
            caso.registrar(new PedidoVencido(UUID.randomUUID(), pedido, grupo, quien, UUID.randomUUID()));
            dsl.execute("SET LOCAL ROLE NONE");

            var avisos = dsl.fetch(
                    "SELECT rol_destinatario, enlace, mensaje FROM notificaciones.aviso_interno WHERE usuario_id = ?",
                    quien);
            assertThat(avisos).hasSize(1);
            assertThat(avisos.get(0).get(0)).isNull();
            assertThat(avisos.get(0).get(1)).isEqualTo("/grupos/" + grupo);
            assertThat((String) avisos.get(0).get(2))
                    .contains("volvé a pedirlo")
                    .doesNotContain(quien.toString());
            return null;
        });
    }
}
