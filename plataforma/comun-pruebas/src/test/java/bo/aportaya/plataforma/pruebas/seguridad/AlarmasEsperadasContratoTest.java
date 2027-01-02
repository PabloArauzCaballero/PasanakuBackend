package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Que alarmas hay. Una alarma nueva se suma a esta lista; las demas comprobaciones la recorren solas. */
class AlarmasEsperadasContratoTest {

    private static final Set<String> TIPOS_ESPERADOS = Set.of(
            "brecha_de_caja",
            "atraso_de_aportes",
            "cola_detenida",
            "conciliacion_vencida",
            "correo_cerca_del_tope",
            "requerimiento_por_vencer",
            "control_de_operaciones",
            "administrador_sin_correo",
            "servicio_con_errores",
            "proveedor_fallando",
            "servicio_sin_senal",
            "mensajes_en_cola_muerta",
            "mensajes_entre_servicios_sin_procesar",
            "correcciones_de_publicidad_sin_confirmar",
            "compras_trabadas",
            "errores_de_la_app_sin_registrar",
            "dinero_sin_asentar",
            "libro_contable_apagado",
            "devoluciones_sin_resolver",
            "fondos_de_grupo_con_problema",
            "plata_sin_acreditar",
            "asientos_sin_sellar",
            "control_del_sello_detenido",
            "aviso_de_seguridad_sin_salir",
            "sin_superusuario",
            "compras_a_medio_pedir",
            "restituciones_pendientes",
            "historia_alterada",
            "cuentas_que_no_cuadran",
            "proveedor_contradice",
            "cuenta_de_negocio_sin_avisar",
            "cotizacion_por_vencer",
            "control_de_cadenas_detenido",
            "saldos_contables_distintos",
            "control_de_saldos_detenido",
            "cuentas_de_cobro_sin_comprobar",
            "falta_dinero_en_custodia",
            "sobra_dinero_en_custodia",
            "aprobada_sin_activar",
            "prueba_de_alarmas",
            "control_de_negocio_por_aclarar",
            "hechos_de_la_empresa_sin_asentar",
            "accesos_de_negocio_sin_avisar",
            "control_del_erp_incompleto",
            "cuota_debitada_sin_figurar_pagada",
            "pago_automatico_sin_pedir",
            "accesos_de_negocio_sin_verificar",
            "accesos_de_negocio_sin_marcar",
            "caso_retenido",
            "avisos_de_mora_demorados",
            "grupo_perfecto_sin_resolver",
            "entrega_devuelta_sin_saber_de_quien",
            "reclamo_por_vencer",
            "control_contable_detenido",
            "diferencia_contable",
            "huella_de_documento_sin_comparar",
            "reembolso_sin_confirmar",
            "precio_sin_aviso",
            "cargo_bajo_su_minimo",
            "recorrido_a_medias",
            "medida_de_cuenta_sin_aviso",
            "registros_fuera_de_reporte",
            "control_de_personas_apagado",
            "falta_cotizacion",
            "recordatorios_de_cuota_detenidos",
            "codigos_por_whatsapp_agotados");

    @Test
    @DisplayName("estan todas las alarmas acordadas, y ninguna que nadie haya anotado aca")
    void estanTodas() {
        assertThat(ReglasDeAlarma.todas().stream()
                        .map(r -> (String) r.get("nombre"))
                        .collect(Collectors.toSet()))
                .isEqualTo(TIPOS_ESPERADOS);
        assertThat(ReglasDeAlarma.todas().stream()
                        .map(r -> (String) r.get("id"))
                        .distinct()
                        .count())
                .as("ids unicos")
                .isEqualTo(TIPOS_ESPERADOS.size());
    }
}
