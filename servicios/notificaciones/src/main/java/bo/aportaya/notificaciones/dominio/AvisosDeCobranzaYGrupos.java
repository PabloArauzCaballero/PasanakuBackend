package bo.aportaya.notificaciones.dominio;

import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.AYUDA;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.BANDEJA;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.CONVERSACIONES;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.CUENTA_DE_COBRO;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.EXPEDIENTES;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.GRUPOS;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.MI_ESTADO;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.PERFIL;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.PUNTAJE;
import static bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada.hecho;

import java.util.Map;

/** Los textos de pantalla bloqueada de cobranza, regulatorio, grupos y atencion; las reglas, en {@link AvisoEnPantallaBloqueada}. */
final class AvisosDeCobranzaYGrupos {

    static final Map<String, AvisoEnPantallaBloqueada> POR_HECHO = Map.ofEntries(
            // Cobranza: en neutro
            hecho("APORTE_POR_VENCER", "Se acerca la fecha de tu aporte", "Mirá cuándo vence en la app.", MI_ESTADO),
            hecho("APORTE_VENCIDO", "Tu aporte necesita atención", "Entrá a la app para ver cómo seguir.", MI_ESTADO),
            hecho("MORA_APLICADA", "Cambió el estado de tu aporte", "Mirá el detalle en la app.", MI_ESTADO),
            hecho("COBERTURA_APLICADA", "Novedades de tu aporte", "Mirá qué pasó y cómo seguir en la app.", MI_ESTADO),
            hecho("PROMESA_DE_PAGO_POR_VENCER", "Se acerca una fecha que acordaste", "Revisala en la app.", MI_ESTADO),
            hecho("PLAN_REGULARIZACION_APROBADO", "Aprobamos tu plan", "Mirá las fechas en la app.", MI_ESTADO),
            // Regulatorio
            hecho("RECLAMO_RECIBIDO", "Recibimos tu reclamo", "Mirá el plazo de respuesta en la app.", BANDEJA),
            hecho("RECLAMO_RESUELTO", "Respondimos tu reclamo", "Leé la respuesta en la app.", BANDEJA),
            hecho("RECLAMO_PRORROGADO", "Novedades de tu reclamo", "Mirá la fecha nueva en la app.", BANDEJA),
            hecho("RECLAMO_INSTANCIA_RESUELTA", "Se resolvió tu reclamo", "Mirá cómo seguir en la app.", BANDEJA),
            hecho("DOCUMENTOS_FALTANTES", "Nos falta un documento tuyo", "Mirá cuál en la app.", PERFIL),
            hecho("SANCION_REVOCADA", "Aceptamos lo que nos pediste", "Mirá el detalle en la app.", BANDEJA),
            hecho("SANCION_CONFIRMADA", "Respondimos lo que nos pediste", "Mirá el detalle en la app.", AYUDA),
            hecho(
                    "MEDIDA_DE_CUENTA_ABIERTA",
                    "Hay novedades sobre tu cuenta",
                    "Mirá qué pasó y cómo responder en la app.",
                    AYUDA),
            hecho(
                    "MEDIDA_DE_CUENTA_CONFIRMADA",
                    "Terminamos de revisar tu cuenta",
                    "Mirá qué se decidió y cómo seguir.",
                    AYUDA),
            hecho(
                    "MEDIDA_DE_CUENTA_SIN_EFECTO",
                    "Se cerró una revisión de tu cuenta",
                    "Mirá el detalle en la app.",
                    BANDEJA),
            hecho("MEDIDA_DE_CUENTA_FIRME", "Se decidió la revisión de tu cuenta", "Mirá cómo quedó en la app.", AYUDA),
            hecho("ENTREGA_LIBERADA", "Tu entrega sigue su curso", "Mirá el detalle en la app.", BANDEJA),
            hecho("APELACION_RECHAZADA_EN_PAUSA", "Hay una respuesta para vos", "Mirá el detalle en la app.", BANDEJA),
            hecho("TARIFARIO_MODIFICADO", "Cambian nuestras comisiones", "Mirá desde cuándo y cuáles.", BANDEJA),
            hecho("CONTRATO_MODIFICADO", "Cambia el contrato de la billetera", "Leelo en la app.", BANDEJA),
            hecho("REVISION_KYC_REQUERIDA", "Actualizá tus datos", "Te mostramos qué falta en la app.", PERFIL),
            hecho(
                    "CUENTA_RESTRINGIDA_CUMPLIMIENTO",
                    "Hay una novedad sobre tu cuenta",
                    "Entrá a la app para leerla y ver qué podés hacer.",
                    BANDEJA),
            hecho(
                    "DESCARGO_HABILITADO",
                    "Podés responder un pedido",
                    "Tiene fecha límite. Miralo en la app.",
                    EXPEDIENTES),
            hecho("DESCARGO_POR_VENCER", "Te queda poco para responder", "Mirá hasta cuándo en la app.", EXPEDIENTES),
            hecho("DESCARGO_ACEPTADO", "Respondimos lo que nos contaste", "Leé la respuesta en la app.", EXPEDIENTES),
            hecho(
                    "DESCARGO_RECHAZADO",
                    "Hay una respuesta a tu descargo",
                    "Tenés opciones y una fecha. Miralas en la app.",
                    EXPEDIENTES),
            hecho(
                    "RESTRICCION_POR_DEUDA",
                    "Hay un cambio en tu cuenta",
                    "Mirá qué pasó y cómo seguir en la app.",
                    EXPEDIENTES),
            hecho(
                    "RESTRICCION_POR_DEUDA_LEVANTADA",
                    "Buenas noticias sobre tu cuenta",
                    "Mirá qué cambió en la app.",
                    EXPEDIENTES),
            hecho("EXPEDIENTE_FIRME", "Terminó un plazo", "Mirá cómo seguir en la app.", EXPEDIENTES),
            hecho("EXPEDIENTE_ANULADO", "Hay una novedad en tu caso", "Mirala en la app.", EXPEDIENTES),
            hecho("APELACION_ACEPTADA", "Respondimos tu apelación", "Leé la respuesta en la app.", EXPEDIENTES),
            hecho("APELACION_RECHAZADA", "Hay una respuesta a tu apelación", "Leela en la app.", EXPEDIENTES),
            hecho("SANCION_NOTIFICADA", "Tenés una notificación importante", "Leela en la app.", BANDEJA),
            // Grupos
            hecho("INVITACION_A_GRUPO", "Te invitaron a un pasanaku", "Mirá las condiciones en la app.", BANDEJA),
            // CU-68: la campana lleva a los grupos, se haya aceptado o no.
            hecho("ADMISION_ACEPTADA", "Novedades de tu solicitud", "Mirá la respuesta en la app.", GRUPOS),
            hecho("ADMISION_NO_ACEPTADA", "Respondieron tu solicitud", "Mirá cómo quedó en la app.", GRUPOS),
            hecho("GRUPO_COMPLETO", "Tu grupo se completó", "Mirá cuándo arranca y tu turno.", GRUPOS),
            hecho("SORTEO_REALIZADO", "Ya salió el orden de turnos", "Mirá qué turno te tocó.", GRUPOS),
            hecho("TURNO_ASIGNADO", "Ya está el orden de tu pasanaku", "Mirá qué turno te tocó.", GRUPOS),
            // La cuenta de cobro de quien tiene un turno: sin decir que hay plata esperando.
            hecho(
                    "COBRO_FALTA_CUENTA_ANTES",
                    "Prepará tu cuenta de cobro",
                    "Mirá qué falta en la app.",
                    CUENTA_DE_COBRO),
            hecho("COBRO_FALTA_CUENTA", "Completá tu cuenta de cobro", "Mirá qué falta en la app.", CUENTA_DE_COBRO),
            hecho(
                    "COBRO_FALTA_CUENTA_RECORDATORIO",
                    "Acordate de tu cuenta de cobro",
                    "Mirá qué falta en la app.",
                    CUENTA_DE_COBRO),
            hecho(
                    "COBRO_CUENTA_SIN_VERIFICAR",
                    "Tu cuenta de cobro espera verificación",
                    "Mirá cómo va en la app.",
                    CUENTA_DE_COBRO),
            hecho(
                    "COBRO_CUENTA_EN_ESPERA",
                    "Novedades de tu cuenta de cobro",
                    "No tenés que hacer nada. Mirá el detalle en la app.",
                    CUENTA_DE_COBRO),
            hecho("ENTREGA_EN_ESPERA", "Novedades de tu turno", "Mirá cómo va en la app.", GRUPOS),
            hecho("ENTREGA_DESTRABADA", "Tu turno avanzó", "Mirá cómo va en la app.", GRUPOS),
            hecho("PAGO_SIN_APLICAR", "Recibimos tu pago", "Lo estamos revisando: no pagues de nuevo.", MI_ESTADO),
            hecho("PAGO_APLICADO_DESPUES", "Tu pago ya figura", "Miralo en la app.", MI_ESTADO),
            hecho("PAGO_DEVUELTO", "Resolvimos un pago tuyo", "Mirá cómo quedó en la app.", MI_ESTADO),
            hecho("PASANAKU_TERMINADO", "Tu pasanaku terminó", "Mirá cómo quedó en la app.", GRUPOS),
            hecho(
                    "PAGO_AUTOMATICO_APAGADO",
                    "Revisá cómo pagás tus cuotas",
                    "Cambió algo. Miralo en la app.",
                    MI_ESTADO),
            hecho("PAGO_AUTOMATICO_ENCENDIDO", "Cambiaste cómo pagás tus cuotas", "Miralo en la app.", MI_ESTADO),
            hecho("PAGO_AUTOMATICO_DESACTIVADO", "Volvés a pagar tus cuotas a mano", "Miralo en la app.", MI_ESTADO),
            hecho(
                    "RECLAMO_DE_ENTREGA_ABIERTO",
                    "Necesitamos tu respuesta",
                    "Es por una compra y tiene fecha. Mirala en la app.",
                    BANDEJA),
            hecho("RECLAMO_DE_ENTREGA_RESUELTO", "Se resolvió un reclamo", "Mirá cómo terminó en la app.", BANDEJA),
            hecho("TURNO_PROXIMO", "Se acerca tu turno", "Mirá la fecha en la app.", GRUPOS),
            hecho("ACUERDO_EN_VOTACION", "Tu grupo está votando", "Tu voto cuenta: entrá a votar.", GRUPOS),
            hecho(
                    "VOTACION_FRENADA",
                    "Hay novedades en tu grupo",
                    "Se detuvo una votación. Mirala en la app.",
                    BANDEJA),
            hecho("INSIGNIA_OTORGADA", "Ganaste una insignia", "Mirala en tu puntaje.", PUNTAJE),
            // Atencion
            hecho("TICKET_ACTUALIZADO", "Novedades en tu consulta", "Soporte actualizó tu caso.", BANDEJA),
            hecho("CHAT_MENSAJE_NUEVO", "Tenés un mensaje nuevo", "Leelo en tus conversaciones.", CONVERSACIONES));

    private AvisosDeCobranzaYGrupos() {}
}
