package bo.aportaya.plataforma.mensajeria;

import java.util.Set;

/**
 * CU-191 · Lista blanca de los avisos que la lista de envios fallidos puede nombrar. Lo que no esta aca sale como
 * {@link #RESERVADO}, igual para todos: un aviso nuevo nace reservado y declararlo visible es una decision explicita.
 */
final class TiposVisibles {

    static final String RESERVADO = "aviso reservado";
    static final String MOTIVO_RESERVADO = "El envío falló.";

    private static final Set<String> VISIBLES = Set.of(
            "aportes.obligaciones_generadas",
            "aportes.periodo_recaudado",
            "aportes.periodo_sin_completar",
            "aportes.pago_automatico_cambiado",
            "aportes.conciliacion_ejecutada",
            "conversaciones.conversacion_iniciada",
            "conversaciones.mensaje_recibido",
            "conversaciones.evento_publicado",
            "conversaciones.ticket_actualizado",
            "conversaciones.ticket_respondido",
            "conversaciones.ticket_vencido",
            "entregas.entrega_autorizada",
            "entregas.desembolso_ordenado",
            "entregas.desembolso_acreditado",
            "entregas.turno_entregado",
            "entregas.pozo_fondeado",
            "erp.hecho_contable",
            "erp.periodo_cerrado",
            "erp.ejercicio_abierto",
            "erp.presupuesto_creado",
            "erp.presupuesto_aprobado",
            "erp.orden_compra_creada",
            "erp.orden_compra_aprobada",
            "grupos.grupo_creado",
            "grupos.invitacion_enviada",
            "grupos.invitacion_revocada",
            "grupos.ingreso_solicitado",
            "grupos.ciclo_cerrado",
            "grupos.cupo_traspasado",
            "grupos.acuerdo_propuesto",
            "grupos.acuerdo_resuelto",
            "notificaciones.aviso_solicitado",
            "notificaciones.aviso_guardado",
            "notificaciones.notificacion_encolada",
            "notificaciones.notificacion_enviada",
            "notificaciones.notificacion_fallida",
            "notificaciones.notificacion_reprogramada",
            "notificaciones.recordatorio_debido",
            "nucleo_financiero.asiento_registrado",
            "nucleo_financiero.billetera_abierta",
            "nucleo_financiero.extracto_emitido",
            "nucleo_financiero.qr_emitido",
            "nucleo_financiero.qr_pagado",
            "nucleo_financiero.recarga_solicitada",
            "nucleo_financiero.recarga_acreditada",
            "nucleo_financiero.recarga_expirada",
            "nucleo_financiero.retiro_solicitado",
            "nucleo_financiero.retiro_pagado",
            "nucleo_financiero.transferencia_ejecutada",
            "nucleo_financiero.dia_cerrado",
            "organizador.tarea_programada",
            "organizador.tarea_completada",
            "tarifas.comision_cotizada",
            "tarifas.comision_devengada",
            "tarifas.comision_cobrada",
            "tarifas.factura_emitida",
            "tarifas.tarifario_vigente");

    private TiposVisibles() {}

    static boolean es(String tipo) {
        return VISIBLES.contains(tipo);
    }
}
