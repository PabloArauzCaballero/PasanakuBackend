package bo.aportaya.notificaciones.dominio;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Lo que un push dice en la pantalla bloqueada y la pantalla que abre, por hecho del catalogo. Puro.
 *
 * <p>La pantalla bloqueada la lee cualquiera que este al lado del telefono. Por eso estos textos son <b>fijos</b>: no
 * tienen variables, y ninguno lleva importes, saldos, codigos, nombres ni el grupo (regla 90.2). El detalle —la
 * plantilla renderizada— queda en la bandeja, detras del ingreso. No se reusa la plantilla PUSH del catalogo porque su
 * cuerpo lleva importes, y una version nueva propuesta desde el backoffice podria volver a ponerlos.
 *
 * <p>Los hechos que hablan de deuda, sancion o restriccion se dicen en neutro: que alguien este en mora es un dato
 * sensible aunque no se diga cuanto. Tambien los que delatan que alguien acaba de recibir plata (la entrega de la bolsa,
 * una transferencia): quien esta al lado no tiene por que enterarse.
 *
 * <p>La ruta es de la app y solo lleva a mirar: ningun destino mueve dinero (regla 91.3). La app la vuelve a validar
 * contra su lista ({@code navegacion/ruta_del_aviso.dart}); un destino nuevo se agrega en los dos lados.
 */
public record AvisoEnPantallaBloqueada(String titulo, String cuerpo, String ruta) {

    public static final String BANDEJA = "/notificaciones/bandeja";
    private static final String EXTRACTO = "/billetera/extracto";
    private static final String MI_ESTADO = "/pasanaku/mi-estado";
    /** «Tus casos»: ver el expediente por mora, responder y apelar. */
    private static final String EXPEDIENTES = "/pasanaku/expedientes";

    private static final String GRUPOS = "/pasanaku";
    private static final String PUNTAJE = "/pasanaku/mi-puntaje";
    private static final String CONVERSACIONES = "/conversaciones";
    private static final String PERFIL = "/identidad/perfil";
    private static final String DISPOSITIVOS = "/identidad/dispositivos";
    private static final String ACCESO = "/identidad/contrasena";
    private static final String AYUDA = "/soporte/ayuda";
    /** Frenar una recuperacion que no se pidio: pide la sesion de la duena y no mueve dinero. */
    private static final String RECUPERACION = "/identidad/recuperacion";

    private static final String MIS_COMPRAS = "/alianzas/tienda/mis-compras";

    /** Todo lo que un push puede abrir. Lo que no esta aca, no sale. */
    public static final Set<String> DESTINOS = Set.of(
            BANDEJA,
            EXTRACTO,
            MI_ESTADO,
            GRUPOS,
            PUNTAJE,
            CONVERSACIONES,
            PERFIL,
            DISPOSITIVOS,
            ACCESO,
            AYUDA,
            MIS_COMPRAS,
            EXPEDIENTES,
            RECUPERACION);

    private static final Map<String, AvisoEnPantallaBloqueada> POR_HECHO = Map.ofEntries(
            // Seguridad
            hecho(
                    "INICIO_SESION_NUEVO_DISPOSITIVO",
                    "Inicio de sesión nuevo",
                    "Entraron a tu cuenta desde otro dispositivo. Si no fuiste vos, revisalo ahora.",
                    DISPOSITIVOS),
            hecho(
                    "SEGUNDO_FACTOR_SOLICITADO",
                    "Hay un código de verificación",
                    "Abrí la app para verlo. No lo compartas con nadie.",
                    BANDEJA),
            hecho(
                    "CONTRASENA_CAMBIADA",
                    "Tu contraseña cambió",
                    "Si no la cambiaste vos, recuperá el acceso ahora.",
                    ACCESO),
            hecho(
                    "INTENTOS_DE_INGRESO",
                    "Probaron entrar a tu cuenta",
                    "No compartas ningún código. Si no fuiste vos, cambiá tu contraseña.",
                    ACCESO),
            hecho(
                    "RECUPERACION_ASISTIDA_EN_ESPERA",
                    "Pidieron recuperar tu cuenta",
                    "Si no fuiste vos, entrá a la app y frenalo ahora.",
                    RECUPERACION),
            hecho(
                    "RECUPERACION_ASISTIDA_SIN_RESOLVER",
                    "Hay un caso sin resolver",
                    "Miralo en la bandeja del equipo.",
                    BANDEJA),
            hecho("TELEFONO_CAMBIADO", "Tu teléfono cambió", "Si no lo cambiaste vos, avisanos ahora.", PERFIL),
            hecho(
                    "DISPOSITIVO_AUTORIZADO",
                    "Dispositivo de confianza nuevo",
                    "Se autorizó un dispositivo en tu cuenta. Revisá que sea tuyo.",
                    DISPOSITIVOS),
            hecho("CUENTA_BLOQUEADA", "Protegimos tu cuenta", "Entrá a la app para ver cómo desbloquearla.", AYUDA),
            // Dinero: que paso, nunca cuanto
            hecho("RECARGA_ACREDITADA", "Tu recarga se acreditó", "Ya la podés ver en tus movimientos.", EXTRACTO),
            hecho("APORTE_ACREDITADO", "Registramos tu aporte", "Mirá el comprobante en la app.", MI_ESTADO),
            hecho(
                    "APORTE_RECHAZADO",
                    "No pudimos registrar tu aporte",
                    "No se descontó nada. Mirá el motivo en la app.",
                    MI_ESTADO),
            hecho(
                    "APORTE_REVERTIDO",
                    "Hay un cambio en tu aporte",
                    "Mirá qué pasó y cómo seguir en la app.",
                    MI_ESTADO),
            hecho("APORTE_ANULADO", "Hay un cambio en una de tus cuotas", "Mirá qué pasó en la app.", MI_ESTADO),
            hecho(
                    "TRANSFERENCIA_RECIBIDA",
                    "Novedades en tu billetera",
                    "Mirá el detalle en tus movimientos.",
                    EXTRACTO),
            hecho("RETIRO_EJECUTADO", "Tu retiro está en camino", "Seguilo desde tus movimientos.", EXTRACTO),
            hecho(
                    "RETIRO_FALLIDO",
                    "Tu retiro no se completó",
                    "El dinero volvió a tu billetera. Mirá el motivo en la app.",
                    EXTRACTO),
            hecho(
                    "ENTREGA_NO_ENVIADA",
                    "Revisá tu cuenta de cobro",
                    "Un envío no se completó. Mirá qué corregir.",
                    BANDEJA),
            hecho(
                    "ENTREGA_DEVUELTA",
                    "Corregí tu cuenta de cobro",
                    "Hay algo que corregir. Miralo en la app.",
                    BANDEJA),
            hecho(
                    "RECARGA_SIN_ACREDITAR",
                    "Recibimos tu recarga",
                    "La estamos revisando: no pagues de nuevo.",
                    EXTRACTO),
            hecho("RECARGO_ANULADO", "Quitamos un cargo de tu aporte", "Mirá el detalle en la app.", MI_ESTADO),
            hecho("RECARGO_POR_DEVOLVER", "Te vamos a devolver un cargo", "Mirá el detalle en la app.", MI_ESTADO),
            hecho("RECARGA_NO_CONFIRMADA", "Tu recarga no se confirmó", "Mirá qué pasó en la app.", EXTRACTO),
            hecho("RETIRO_SOLICITADO", "Pediste un retiro", "¿No fuiste vos? Tocá acá y avisanos ahora.", AYUDA),
            hecho(
                    "CUENTA_DE_RETIRO_REGISTRADA",
                    "Hay una cuenta nueva para retirar",
                    "¿No la registraste vos? Tocá acá y avisanos ahora.",
                    AYUDA),
            hecho(
                    "CUENTA_DE_COBRO_EN_REVISION",
                    "Pediste revisar una cuenta",
                    "¿No fuiste vos? Tocá acá y avisanos ahora.",
                    AYUDA),
            hecho(
                    "CUENTA_DE_NEGOCIO_CAMBIADA",
                    "Cambió la cuenta de cobro del negocio",
                    "¿No fue nadie del negocio? Tocá acá y avisanos ahora.",
                    AYUDA),
            hecho(
                    "RETIRO_DEL_NEGOCIO_SOLICITADO",
                    "Pediste un retiro del negocio",
                    "¿No fuiste vos? Tocá acá y avisanos ahora.",
                    AYUDA),
            hecho(
                    "RETIRO_DEL_NEGOCIO_EJECUTADO",
                    "El retiro del negocio está en camino",
                    "Mirá el detalle en la app.",
                    BANDEJA),
            hecho(
                    "RETIRO_DEL_NEGOCIO_FALLIDO",
                    "El retiro del negocio no se completó",
                    "El dinero volvió al saldo del negocio.",
                    BANDEJA),
            // La plata va a la cuenta del banco: en los movimientos de la billetera no esta.
            hecho("ENTREGA_ACREDITADA", "Novedades de tu pasanaku", "Mirá el detalle en la app.", BANDEJA),
            hecho(
                    "REPARTO_COMPLETA_BOLSA",
                    "Terminó tu pasanaku y hay novedades",
                    "Mirá qué pasó en tus movimientos.",
                    EXTRACTO),
            hecho(
                    "REPARTO_DEVOLUCION",
                    "Novedades de un pasanaku anterior",
                    "Mirá qué pasó en tus movimientos.",
                    EXTRACTO),
            hecho("REVERSO_APLICADO", "Reversamos una operación", "Mirá cuál y por qué en tus movimientos.", EXTRACTO),
            hecho("COMISION_COBRADA", "Se cobró una comisión", "El detalle está en tu extracto.", EXTRACTO),
            hecho("FACTURA_EMITIDA", "Tu factura está lista", "La encontrás en la app.", BANDEJA),
            // Compras: sin producto, negocio ni importe
            hecho("COMPRA_ENTREGADA", "Entrega confirmada", "¿No la recibiste? Mirá el detalle en la app.", BANDEJA),
            hecho("COMPRA_CANCELADA", "Cancelaste una compra", "Mirá el detalle en la app.", BANDEJA),
            hecho("COMPRA_DEVUELTA", "Novedades de tu compra", "Mirá qué pasó en la app.", BANDEJA),
            hecho("COMPRA_REEMBOLSADA", "Hay un cambio en una compra", "Mirá qué pasó en la app.", BANDEJA),
            hecho("VENTA_REVERTIDA", "Hay un cambio en una venta", "Mirá el detalle en la app.", BANDEJA),
            hecho("VENTA_NUEVA", "Tenés una venta por entregar", "Mirá el detalle en la app.", BANDEJA),
            hecho("VENTA_COBRADA", "Novedades de una venta", "Mirá el saldo del negocio en la app.", BANDEJA),
            hecho(
                    "VENTA_PAGO_EN_REVISION",
                    "Estamos revisando un pago",
                    "No tenés que hacer nada. Miralo en la app.",
                    BANDEJA),
            hecho("VENTA_EN_LOCAL", "Recibiste un pago en tu local", "Miralo en la app antes de entregar.", BANDEJA),
            hecho("VENTA_ANULADA", "Se anuló una venta", "No la entregues. Mirá cuál es en la app.", BANDEJA),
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
            hecho("APELACION_ACEPTADA", "Respondimos tu apelación", "Leé la respuesta en la app.", EXPEDIENTES),
            hecho("APELACION_RECHAZADA", "Hay una respuesta a tu apelación", "Leela en la app.", EXPEDIENTES),
            hecho("SANCION_NOTIFICADA", "Tenés una notificación importante", "Leela en la app.", BANDEJA),
            // Grupos
            hecho("INVITACION_A_GRUPO", "Te invitaron a un pasanaku", "Mirá las condiciones en la app.", BANDEJA),
            hecho("GRUPO_COMPLETO", "Tu grupo se completó", "Mirá cuándo arranca y tu turno.", GRUPOS),
            hecho("SORTEO_REALIZADO", "Ya salió el orden de turnos", "Mirá qué turno te tocó.", GRUPOS),
            hecho("TURNO_ASIGNADO", "Ya está el orden de tu pasanaku", "Mirá qué turno te tocó.", GRUPOS),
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

    public AvisoEnPantallaBloqueada {
        if (titulo == null || titulo.isBlank() || cuerpo == null || cuerpo.isBlank()) {
            throw new IllegalArgumentException("Un aviso push necesita titulo y cuerpo");
        }
        if (!DESTINOS.contains(ruta)) {
            throw new IllegalArgumentException("Un aviso push solo abre un destino de la app: " + ruta);
        }
    }

    /** El texto y el destino de ese hecho, o vacio si el catalogo sumo un hecho que todavia no tiene texto seguro. */
    public static Optional<AvisoEnPantallaBloqueada> de(String tipoDeEvento) {
        return Optional.ofNullable(tipoDeEvento).map(POR_HECHO::get);
    }

    private static Map.Entry<String, AvisoEnPantallaBloqueada> hecho(
            String tipo, String titulo, String cuerpo, String ruta) {
        return Map.entry(tipo, new AvisoEnPantallaBloqueada(titulo, cuerpo, ruta));
    }
}
