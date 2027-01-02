package bo.aportaya.notificaciones.dominio;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
    public static final String SIN_ACREDITAR = "RECARGA_SIN_ACREDITAR";
    /** Los titulos son unicos por hecho: por el se reconoce este al armar el push. */
    public static final String SIN_ACREDITAR_TITULO = "Recibimos tu recarga";
    private static final String EXTRACTO = "/billetera/extracto";
    static final String MI_ESTADO = "/pasanaku/mi-estado";
    /** «Tus casos»: ver el expediente por mora, responder y apelar. */
    static final String EXPEDIENTES = "/pasanaku/expedientes";

    static final String GRUPOS = "/pasanaku";
    static final String PUNTAJE = "/pasanaku/mi-puntaje";
    static final String CONVERSACIONES = "/conversaciones";
    static final String PERFIL = "/identidad/perfil";
    private static final String DISPOSITIVOS = "/identidad/dispositivos";
    private static final String ACCESO = "/identidad/contrasena";
    static final String AYUDA = "/soporte/ayuda";
    static final String CUENTA_DE_COBRO = "/pasanaku/mi-cuenta-de-cobro";
    /** Frenar una recuperacion que no se pidio: pide la sesion de la duena y no mueve dinero. */
    private static final String RECUPERACION = "/identidad/recuperacion";

    private static final String MIS_COMPRAS = "/alianzas/tienda/mis-compras";

    /** Todo lo que un push puede abrir. Lo que no esta aca, no sale. */
    /** CU-245: lo que se le va a cobrar y el plazo para reclamar. Reclamar no mueve dinero. */
    private static final String COBROS = "/billetera/cobros-por-reclamar";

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
            RECUPERACION,
            CUENTA_DE_COBRO,
            COBROS);

    private static final Map<String, AvisoEnPantallaBloqueada> DE_CUENTA_Y_DINERO = Map.ofEntries(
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
            hecho("INCIDENTE_CON_TUS_DATOS", "Un aviso de seguridad para vos", "Leelo en la app.", BANDEJA),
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
                    SIN_ACREDITAR,
                    SIN_ACREDITAR_TITULO,
                    "La estamos revisando: no pagues de nuevo.",
                    EXTRACTO),
            hecho("RECARGO_ANULADO", "Quitamos un cargo de tu aporte", "Mirá el detalle en la app.", MI_ESTADO),
            hecho(
                    "RECARGO_ANULADO_POR_SUSPENSION",
                    "Quitamos un cargo que se te había sumado",
                    "Mirá el detalle en la app.",
                    MI_ESTADO),
            hecho("RECARGO_REPUESTO", "Volvimos a sumar un cargo a tu aporte", "Mirá el detalle en la app.", MI_ESTADO),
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
            hecho(
                    "REEMBOLSO_ATENDIDO_POR_REVERSA",
                    "Se cerró un pedido de reembolso",
                    "Mirá qué pasó en tus movimientos.",
                    EXTRACTO),
            hecho("REVERSO_APLICADO", "Reversamos una operación", "Mirá cuál y por qué en tus movimientos.", EXTRACTO),
            hecho("RESTITUCION_HABILITADA", "Tenés un cobro para revisar", "Mirá el plazo para reclamar.", COBROS),
            hecho(
                    "RESTITUCION_DE_NEGOCIO_HABILITADA",
                    "Hay un cobro para tu negocio",
                    "Mirá el plazo para reclamar.",
                    COBROS),
            hecho("COMISION_COBRADA", "Se cobró una comisión", "El detalle está en tu extracto.", EXTRACTO),
            hecho("FACTURA_EMITIDA", "Tu factura está lista", "La encontrás en la app.", BANDEJA),
            // Compras: sin producto, negocio ni importe
            hecho(
                    "COMPRA_EN_CONFIRMACION",
                    "Tu compra está en confirmación",
                    "No compres de nuevo. Mirá el detalle en la app.",
                    BANDEJA),
            hecho("COMPRA_CONFIRMADA", "Tu compra quedó confirmada", "Mirá el detalle en la app.", BANDEJA),
            hecho("COMPRA_NO_REALIZADA", "Una compra no se hizo", "Mirá qué pasó en la app.", BANDEJA),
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
            hecho("VENTA_ANULADA", "Se anuló una venta", "No la entregues. Mirá cuál es en la app.", BANDEJA));

    private static final Map<String, AvisoEnPantallaBloqueada> POR_HECHO = Stream.of(
                    DE_CUENTA_Y_DINERO, AvisosDeCobranzaYGrupos.POR_HECHO)
            .flatMap(mapa -> mapa.entrySet().stream())
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));

    public AvisoEnPantallaBloqueada {
        if (titulo == null || titulo.isBlank() || cuerpo == null || cuerpo.isBlank()) {
            throw new IllegalArgumentException("Un aviso push necesita titulo y cuerpo");
        }
        if (!DESTINOS.contains(ruta) && !esRecarga(ruta)) {
            throw new IllegalArgumentException("Un aviso push solo abre un destino de la app: " + ruta);
        }
    }

    /** El texto y el destino de ese hecho, o vacio si el catalogo sumo un hecho que todavia no tiene texto seguro. */
    public static Optional<AvisoEnPantallaBloqueada> de(String tipoDeEvento) {
        return Optional.ofNullable(tipoDeEvento).map(POR_HECHO::get);
    }

    /** El unico destino que nombra algo: la orden de recarga de la que habla el aviso. */
    private static final Pattern RECARGA = Pattern.compile("/billetera/recargas/[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    /**
     * La pantalla a la que lleva el aviso desde la bandeja: la de su hecho, salvo la recarga sin acreditar, que abre esa orden
     * (su comprobante). La bandeja no se enlaza a si misma.
     */
    public static Optional<String> rutaEnBandeja(String tipo, Map<String, String> variables) {
        if (SIN_ACREDITAR.equals(tipo)) {
            var deLaOrden = Optional.ofNullable(variables.get("comprobante"))
                    .map(orden -> "/billetera/recargas/" + orden)
                    .filter(AvisoEnPantallaBloqueada::esRecarga);
            if (deLaOrden.isPresent()) {
                return deLaOrden;
            }
        }
        return de(tipo).map(AvisoEnPantallaBloqueada::ruta).filter(ruta -> !BANDEJA.equals(ruta));
    }

    public static boolean esRecarga(String ruta) {
        return ruta != null && RECARGA.matcher(ruta).matches();
    }

    static Map.Entry<String, AvisoEnPantallaBloqueada> hecho(String tipo, String titulo, String cuerpo, String ruta) {
        return Map.entry(tipo, new AvisoEnPantallaBloqueada(titulo, cuerpo, ruta));
    }
}
