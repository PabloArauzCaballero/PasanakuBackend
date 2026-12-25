package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega.Resolucion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-162 · el cliente contesta y una persona de soporte decide, una sola vez.
 */
class CU162ReclamoDeEntregaTest extends BaseDeReclamoDeEntrega {

    @Test
    @DisplayName(
            "Dado un reclamo que espera al cliente · Cuando el cliente contesta en el hilo · Entonces pasa a revisión"
                    + " y corre el plazo de soporte")
    void contestaEnElHilo() {
        UUID t = abierto();
        escribe(t, Lado.PERSONA, cliente, "Nunca vino");

        var r = delCliente().reclamo();
        assertThat(r.estado()).isEqualTo("EN_REVISION");
        assertThat(r.respondidoEn()).isNotNull();
        assertThat(ficha(t).proximoVencimientoEn()).isBefore(hasta);
    }

    @Test
    @DisplayName("Dado un cliente que no contestó y todavía tiene plazo · Cuando soporte resuelve a favor del negocio ·"
            + " Entonces recibe 409 AP-CU162-01 y nada cambia")
    void clienteEnPlazo() {
        UUID t = tomado();
        CU160PedirAyudaTest.rechaza(
                () -> resolver.resolver(t, Resolucion.NEGOCIO, DECISION, como(operador)), "AP-CU162-01");
        assertThat(delCliente().reclamo().estado()).isEqualTo("ESPERANDO_CLIENTE");
        assertThat(eventos("reclamo_de_entrega_resuelto", reclamo)).isZero();

        // A favor del cliente no hay a quien esperar.
        assertThat(resolver.resolver(t, Resolucion.CLIENTE, DECISION, como(operador))
                        .comun()
                        .reclamo()
                        .resolucion())
                .isEqualTo("CLIENTE");
    }

    @Test
    @DisplayName(
            "Dado un cliente que no contestó en su plazo · Cuando corre el control de vencidos · Entonces el equipo"
                    + " recibe el aviso y el reclamo sigue abierto hasta que alguien decida")
    void sinRespuesta() {
        UUID t = tomado();
        mantenimiento.avisarVencidos();
        assertThat(eventos("ticket_vencido", t)).isZero();
        reloj.avanzar(Duration.ofDays(30));
        mantenimiento.avisarVencidos();
        mantenimiento.cerrarResueltos();
        assertThat(eventos("ticket_vencido", t)).isEqualTo(1);
        assertThat(delCliente().reclamo().estado()).isEqualTo("ESPERANDO_CLIENTE");

        var v = resolver.resolver(t, Resolucion.NEGOCIO, DECISION, como(operador));
        assertThat(v.comun().estado()).isEqualTo("RESUELTO");
        assertThat(conversar
                        .listar(t, Lado.PERSONA, null, null, 10, IP, como(cliente))
                        .elementos()
                        .getLast()
                        .texto())
                .as("el cliente lee por que")
                .isEqualTo(DECISION);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT payload::text FROM conversaciones.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                                "conversaciones.reclamo_de_entrega_resuelto",
                                reclamo)
                        .get(0, String.class))
                .contains("NEGOCIO", compra.toString(), operador.toString())
                .doesNotContain(DECISION, MOTIVO);
    }

    @Test
    @DisplayName("Dado un reclamo en revisión · Cuando dos pedidos lo resuelven distinto a la vez · Entonces"
            + " vale uno solo y sale un solo evento")
    void dosResoluciones() throws Exception {
        UUID t = tomado();
        escribe(t, Lado.PERSONA, cliente, "Nunca vino");
        var r = CU152LimiteConcurrenteTest.enParalelo(2, i -> (Callable<Object>)
                () -> resolver.resolver(t, i == 0 ? Resolucion.NEGOCIO : Resolucion.CLIENTE, DECISION, como(operador)));
        assertThat(r).filteredOn(VistaEnAtencion.class::isInstance).hasSize(1);
        assertThat(eventos("reclamo_de_entrega_resuelto", reclamo)).isEqualTo(1);

        String quedo = delCliente().reclamo().resolucion();
        resolver.resolver(t, Resolucion.valueOf(quedo), DECISION, como(operador));
        assertThat(eventos("reclamo_de_entrega_resuelto", reclamo))
                .as("un reintento")
                .isEqualTo(1);
        var otra = "NEGOCIO".equals(quedo) ? Resolucion.CLIENTE : Resolucion.NEGOCIO;
        CU160PedirAyudaTest.rechaza(() -> resolver.resolver(t, otra, DECISION, como(operador)), "AP-CU162-02");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.reclamo_entrega SET motivo_resolucion = 'otro' WHERE id = ?", reclamo))
                .hasMessageContaining("R-TKT-05");
    }

    @Test
    @DisplayName("Dado un reclamo de entrega abierto · Cuando el cliente o el operador intentan cerrar el ticket ·"
            + " Entonces reciben 409 AP-CU162-04")
    void elTicketEspera() {
        UUID t = tomado();
        CU160PedirAyudaTest.rechaza(() -> pedir.cerrar(t, como(cliente)), "AP-CU162-04");
        for (String estado : new String[] {"ESPERANDO_PERSONA", "RESUELTO"}) {
            CU160PedirAyudaTest.rechaza(() -> atender.cambiarEstado(t, estado, "listo", como(operador)), "AP-CU162-04");
        }
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.ticket_atencion SET estado = 'CERRADO', cerrado_en = now() WHERE id = ?",
                        t))
                .hasMessageContaining("R-TKT-05");
    }

    @Test
    @DisplayName("Dado un operador que también atiende ese negocio · Cuando resuelve el reclamo · Entonces recibe 409"
            + " AP-CU162-03")
    void noEsParte() {
        UUID t = abierto();
        for (UUID parte : new UUID[] {vendedor, miembroDelNegocio()}) {
            operador = parte;
            if (ficha(t).operador() == null) {
                atender.tomar(t, como(parte));
            } else {
                bandeja.companeros(como(parte));
                atender.reasignar(t, parte, "prueba", como(usuario()));
            }
            CU160PedirAyudaTest.rechaza(
                    () -> resolver.resolver(t, Resolucion.CLIENTE, DECISION, como(parte)), "AP-CU162-03");
        }
        // Sin tenerlo asignado, y el propio cliente, tampoco.
        CU160PedirAyudaTest.rechaza(
                () -> resolver.resolver(t, Resolucion.CLIENTE, DECISION, como(usuario())), "AP-CU161-02");
        assertThatThrownBy(() -> resolver.resolver(t, Resolucion.CLIENTE, DECISION, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }
}
