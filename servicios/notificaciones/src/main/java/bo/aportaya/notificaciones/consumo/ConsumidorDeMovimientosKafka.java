package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisosDeMovimientos}. Un solo grupo para todos los temas: cada hecho se avisa por separado y
 * ninguno depende del orden de otro. Encendido por omision: que nadie se entere de un retiro es la falla que esto corrige.
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.avisos-de-movimientos.habilitado", havingValue = "true")
public class ConsumidorDeMovimientosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeMovimientosKafka.class);

    private final AvisosDeMovimientos avisos;

    public ConsumidorDeMovimientosKafka(AvisosDeMovimientos avisos) {
        this.avisos = avisos;
    }

    // Escritos aca y no por constante: scripts/listar_topicos.py los lee para crear cada tema y su cola de fallos.
    @KafkaListener(
            topics = {
                "aportaya.nucleo_financiero.recarga_acreditada",
                "aportaya.nucleo_financiero.transferencia_ejecutada",
                "aportaya.nucleo_financiero.retiro_solicitado",
                "aportaya.nucleo_financiero.retiro_pagado",
                "aportaya.nucleo_financiero.retiro_rechazado",
                "aportaya.nucleo_financiero.recarga_rechazada",
                "aportaya.nucleo_financiero.recarga_sin_acreditar",
                "aportaya.aportes.recargo_generado",
                "aportaya.aportes.recargo_anulado",
                "aportaya.aportes.recargo_repuesto",
                "aportaya.aportes.recargo_por_devolver",
                "aportaya.entregas.desembolso_acreditado",
                "aportaya.entregas.desembolso_rechazado",
                "aportaya.entregas.desembolso_devuelto",
                "aportaya.entregas.cuenta_destino_registrada",
                "aportaya.entregas.cuenta_destino_revision_pedida",
                "aportaya.entregas.entrega_en_espera",
                "aportaya.entregas.desembolso_ordenado",
                "aportaya.entregas.cobro_sin_cuenta",
                "aportaya.publicidad.compra_actualizada",
                "aportaya.publicidad.venta_en_local",
                "aportaya.publicidad.cuenta_de_negocio_cambiada",
                "aportaya.aportes.aporte_compensado",
                "aportaya.aportes.aporte_revertido",
                "aportaya.grupos.grupo_iniciado",
                "aportaya.grupos.turnos_asignados",
                "aportaya.grupos.ciclo_cerrado",
                "aportaya.grupos.votacion_frenada",
                "aportaya.nucleo_financiero.reparto_pagado",
                "aportaya.aportes.pago_automatico_apagado",
                "aportaya.aportes.pago_automatico_cambiado",
                "aportaya.aportes.pago_sin_aplicar",
                "aportaya.aportes.pago_sin_aplicar_resuelto",
                "aportaya.aportes.reembolso_atendido_por_reversa",
                "aportaya.publicidad.reclamo_de_entrega_abierto",
                "aportaya.publicidad.reclamo_de_entrega_terminado"
            },
            groupId = "${spring.application.name}-avisos-de-movimientos")
    public void alMoverse(ConsumerRecord<String, String> registro) {
        var movimiento = LecturaDeMovimientos.leer(registro);
        var resultado = avisos.avisar(movimiento, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca importes ni personas (regla 90.2.1).
        BITACORA.info("{} {} -> {}", registro.topic(), movimiento.eventoId(), resultado);
    }
}
