package bo.aportaya.conversaciones.chat;

import bo.aportaya.conversaciones.aplicacion.soporte.CU162ResolverReclamoDeEntrega.Resolucion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaEnAtencion;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.infraestructura.soporte.ConsumidorDeReclamosDeEntregaKafka;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.BeforeEach;

/**
 * CU-162 contra PostgreSQL real y con el rol del servicio. DOBLE DECLARADO (regla 65): los eventos de publicidad los arma
 * la prueba con el contrato acordado; el congelado en el nucleo no se ejercita aca. Datos SINTETICOS.
 */
abstract class BaseDeReclamoDeEntrega extends BaseDeSoporte {

    static final String MOTIVO = "Le entregue el pedido en la puerta y no me mostro el codigo";
    static final String DECISION = "Revisamos las fotos que mandaron los dos.";

    ConsumidorDeReclamosDeEntregaKafka consumidor;
    UUID reclamo;
    UUID compra;
    UUID socio;
    UUID cliente;
    UUID vendedor;
    UUID operador;
    UUID jefatura;
    OffsetDateTime hasta;

    @BeforeEach
    void escenarioDelReclamo() {
        consumidor = new ConsumidorDeReclamosDeEntregaKafka(reclamar);
        reclamo = UUID.randomUUID();
        compra = UUID.randomUUID();
        socio = UUID.randomUUID();
        cliente = usuario();
        vendedor = usuario();
        operador = usuario();
        jefatura = usuario();
        hasta = reloj.ahora().atOffset(ZoneOffset.UTC).plusDays(3);
    }

    void abre() {
        consumidor.alAbrir(mensaje(cuerpo(vendedor)));
    }

    void cierra() {
        consumidor.alCerrar(mensaje("{\"reclamoId\":\"%s\",\"causa\":\"ENTREGADA_CON_CODIGO\"}".formatted(reclamo)));
    }

    String cuerpo(UUID abiertoPor) {
        return """
                {"reclamoId":"%s","compraId":"%s","socioId":"%s","clienteId":"%s","abiertoPor":"%s","motivo":"%s",
                 "monto":"150.00","moneda":"BOB","responderHasta":"%s","version":"1","ocurridoEn":"%s"}
                """
                .formatted(reclamo, compra, socio, cliente, abiertoPor, MOTIVO, hasta, hasta);
    }

    static ConsumerRecord<String, String> mensaje(String cuerpo) {
        return new ConsumerRecord<>("t", 0, 0, "k", cuerpo);
    }

    UUID abierto() {
        abre();
        return delCliente().id();
    }

    UUID tomado() {
        UUID t = abierto();
        atender.tomar(t, como(operador));
        return t;
    }

    /** Las dos personas: quien atiende propone y otra confirma. */
    VistaEnAtencion decide(UUID t, Resolucion resolucion) {
        resolver.proponer(t, resolucion, DECISION, como(operador));
        return confirmar(t, resolucion, jefatura);
    }

    String mfa(UUID quien) {
        return "mfa:" + quien + ":" + reclamo;
    }

    VistaEnAtencion confirmar(UUID t, Resolucion resolucion, UUID quien) {
        return confirmar.confirmar(t, resolucion, mfa(quien), como(quien));
    }

    UUID miembroDelNegocio() {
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

    VistaTicket delCliente() {
        return pedir.listar(10, null, como(cliente)).elementos().getFirst();
    }

    VistaEnAtencion ficha(UUID t) {
        return bandeja.ver(t, IP, como(operador));
    }

    int eventos(String tipo, UUID agregado) {
        return contar(
                "SELECT count(*) FROM conversaciones.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                "conversaciones." + tipo,
                agregado);
    }
}
