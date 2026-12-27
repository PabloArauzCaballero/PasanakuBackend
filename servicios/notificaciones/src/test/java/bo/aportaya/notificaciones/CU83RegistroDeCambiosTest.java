package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.recursoDelPedido;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.GobernarProveedores.Pedido;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Cambio;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Estado;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** E6 · Lo que se agregó por revisión: claves ajenas, simulador en producción y el registro sellado (R-NOT-05). */
class CU83RegistroDeCambiosTest extends BaseDeCambiosDeProveedor {

    @Test
    @DisplayName("rechaza: la misma clave con otro pedido o de otra persona es AP-CU83-18, y no devuelve lo ajeno")
    void claveDeOtroPedido() {
        UUID clave = UUID.randomUUID();
        proponer(ana, Accion.APAGAR, null, firma(ana, Accion.APAGAR, null), clave);

        rechaza(
                "AP-CU83-18",
                () -> proponer(ana, Accion.PRIORIDAD, 2, firma(ana, Accion.PRIORIDAD, 2), clave));
        rechaza(
                "AP-CU83-18",
                () -> proponer(beto, Accion.APAGAR, null, firma(beto, Accion.APAGAR, null), clave));
        assertThat(contar("SELECT count(*) FROM notificaciones.cambio_proveedor"))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza: fuera de local y test no se propone ni se aprueba encender un simulador (AP-CU83-17); apagarlo sí")
    void simuladorEnProduccion() {
        dslFixtura.execute("UPDATE notificaciones.proveedor_mensajeria SET activo = false WHERE id = ?", proveedor);
        UUID otro = nuevo(codigo + "_B", "SMS");
        var produccion = gobierno(false);
        var pedido = new Pedido(
                proveedor, Accion.ENCENDER, null, "Encender el canal", firma(ana, Accion.ENCENDER, null));
        rechaza("AP-CU83-17", () -> COMO_SERVICIO.execute(t -> produccion.proponer(pedido, UUID.randomUUID(), ana)));

        Cambio deAntes = proponer(ana, Accion.ENCENDER, null);
        rechaza(
                "AP-CU83-17",
                () -> COMO_SERVICIO.execute(t ->
                        produccion.aprobar(deAntes.id(), IDENTIDAD.correcta(beto.usuarioId(), deAntes.id()), beto)));
        assertThat(deLaBase("activo")).isEqualTo(false);

        dslFixtura.execute("UPDATE notificaciones.proveedor_mensajeria SET activo = true WHERE id = ?", otro);
        var apagar =
                new Pedido(otro, Accion.APAGAR, null, "Apagar el simulador", IDENTIDAD.correcta(ana.usuarioId(), recursoDelPedido(otro, Accion.APAGAR, null)));
        assertThat(COMO_SERVICIO
                        .execute(t -> produccion.proponer(apagar, UUID.randomUUID(), ana))
                        .estado())
                .isEqualTo(Estado.PENDIENTE);
    }

    @Test
    @DisplayName(
            "rechaza: R-NOT-05, el registro no se reescribe, no nace resuelto, no se borra y una vez resuelto no cambia")
    void registroSellado() {
        Cambio c = proponer(ana, Accion.APAGAR, null);
        for (String reescritura : List.of(
                "UPDATE notificaciones.cambio_proveedor SET motivo = 'reescrito por otro' WHERE id = ?",
                "UPDATE notificaciones.cambio_proveedor SET propuesto_por = gen_random_uuid() WHERE id = ?",
                "UPDATE notificaciones.cambio_proveedor SET accion = 'ENCENDER' WHERE id = ?",
                "DELETE FROM notificaciones.cambio_proveedor WHERE id = ?")) {
            assertThat(rechazaLaBase(reescritura, c.id())).isNotEmpty();
        }
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO notificaciones.cambio_proveedor (proveedor_id, accion, prioridad_anterior, motivo, estado,
                          propuesto_por, propuesto_en, revisado_por, revisado_en, clave_idempotencia)
                        VALUES (?, 'APAGAR', 1, 'nacido aprobado', 'APLICADO', gen_random_uuid(), now(), gen_random_uuid(), now(),
                          gen_random_uuid())
                        """,
                        proveedor))
                .contains("nace PENDIENTE");
        aprobar(beto, c.id());
        assertThat(rechazaLaBase("UPDATE notificaciones.cambio_proveedor SET revisado_en = now() WHERE id = ?", c.id()))
                .contains("sellado");
        assertThat(deLaBase("activo")).isEqualTo(false);
    }
}
