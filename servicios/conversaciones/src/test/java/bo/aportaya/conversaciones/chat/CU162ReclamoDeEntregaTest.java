package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega.Resolucion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.soporte.ConsumidorDeReclamosDeEntregaKafka;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-162 contra PostgreSQL real y con el rol del servicio. DOBLE DECLARADO (regla 65): los eventos de publicidad los
 * arma la prueba con el contrato acordado; el congelado en el nucleo no se ejercita aca. Datos SINTETICOS.
 */
class CU162ReclamoDeEntregaTest extends BaseDeSoporte {

    private static final String MOTIVO = "Le entregue el pedido en la puerta y no me mostro el codigo";
    private static final String DECISION = "Revisamos las fotos que mandaron los dos.";

    private ConsumidorDeReclamosDeEntregaKafka consumidor;
    private UUID reclamo;
    private UUID compra;
    private UUID socio;
    private UUID cliente;
    private UUID vendedor;
    private UUID operador;
    private OffsetDateTime hasta;

    @BeforeEach
    void escenario() {
        consumidor = new ConsumidorDeReclamosDeEntregaKafka(reclamar);
        reclamo = UUID.randomUUID();
        compra = UUID.randomUUID();
        socio = UUID.randomUUID();
        cliente = usuario();
        vendedor = usuario();
        operador = usuario();
        hasta = reloj.ahora().atOffset(ZoneOffset.UTC).plusDays(3);
    }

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
    @DisplayName(
            "concurrencia: Dado un reclamo en revisión · Cuando dos pedidos lo resuelven distinto a la vez · Entonces"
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

    private void abre() {
        consumidor.alAbrir(mensaje(cuerpo(vendedor)));
    }

    private void cierra() {
        consumidor.alCerrar(mensaje("{\"reclamoId\":\"%s\",\"causa\":\"ENTREGADA_CON_CODIGO\"}".formatted(reclamo)));
    }

    private String cuerpo(UUID abiertoPor) {
        return """
                {"reclamoId":"%s","compraId":"%s","socioId":"%s","clienteId":"%s","abiertoPor":"%s","motivo":"%s",
                 "monto":"150.00","moneda":"BOB","responderHasta":"%s","version":"1","ocurridoEn":"%s"}
                """
                .formatted(reclamo, compra, socio, cliente, abiertoPor, MOTIVO, hasta, hasta);
    }

    private static ConsumerRecord<String, String> mensaje(String cuerpo) {
        return new ConsumerRecord<>("t", 0, 0, "k", cuerpo);
    }

    private UUID abierto() {
        abre();
        return delCliente().id();
    }

    private UUID tomado() {
        UUID t = abierto();
        atender.tomar(t, como(operador));
        return t;
    }

    private UUID miembroDelNegocio() {
        UUID m = usuario();
        dslFixtura.execute(
                """
                INSERT INTO conversaciones.miembro_socio_chat
                    (id, socio_comercial_id, usuario_id, rol, activo, version_origen, actualizado_en)
                VALUES (gen_random_uuid(), ?, ?, 'VENTAS', true, 1, now())
                """,
                socio,
                m);
        return m;
    }

    private VistaTicket delCliente() {
        return pedir.listar(10, null, como(cliente)).elementos().getFirst();
    }

    private VistaEnAtencion ficha(UUID t) {
        return bandeja.ver(t, IP, como(operador));
    }

    private int eventos(String tipo, UUID agregado) {
        return contar(
                "SELECT count(*) FROM conversaciones.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                "conversaciones." + tipo,
                agregado);
    }
}
