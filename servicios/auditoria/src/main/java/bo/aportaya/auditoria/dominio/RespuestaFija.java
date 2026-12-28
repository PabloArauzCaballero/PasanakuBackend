package bo.aportaya.auditoria.dominio;

import static bo.aportaya.auditoria.dominio.TipoDeSolicitud.ACCESO;
import static bo.aportaya.auditoria.dominio.TipoDeSolicitud.CANCELACION;
import static bo.aportaya.auditoria.dominio.TipoDeSolicitud.OPOSICION;
import static bo.aportaya.auditoria.dominio.TipoDeSolicitud.PORTABILIDAD;
import static bo.aportaya.auditoria.dominio.TipoDeSolicitud.RECTIFICACION;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Lo unico que se le puede contestar a una persona que pidio algo sobre sus datos (CU-07).
 *
 * <p>El texto es fijo y se elige: nadie lo escribe, asi que no puede contar quien miro sus datos ni si hay una revision. Por lo mismo,
 * quien pide VER o LLEVARSE sus datos recibe la misma frase sobre lo que no se muestra, haya o no algo reservado, y no existe una
 * respuesta «en parte por ley» para esos pedidos: recibirla ya diria que hay algo.
 */
public enum RespuestaFija {
    CUMPLIDO(SolicitudDeDatos.ATENDIDA, "", ACCESO, PORTABILIDAD, RECTIFICACION, OPOSICION),
    EN_PARTE_POR_LEY(
            SolicitudDeDatos.PARCIAL,
            "Hicimos una parte de lo que pediste. El resto lo tenemos que mantener porque la ley nos obliga.",
            RECTIFICACION,
            OPOSICION),
    EN_PARTE_SIN_RESPALDO(
            SolicitudDeDatos.PARCIAL,
            "Corregimos lo que pudimos comprobar. Para el resto, hacé otro pedido y contanos con qué documento lo respaldás.",
            RECTIFICACION),
    SIN_RESPALDO(
            SolicitudDeDatos.RECHAZADA,
            "No pudimos comprobar lo que pediste corregir. Hacé otro pedido y contanos con qué documento lo respaldás.",
            RECTIFICACION),
    YA_ESTABA_ASI(
            SolicitudDeDatos.RECHAZADA,
            "Lo revisamos y ya está como lo pediste: no hizo falta cambiar nada.",
            RECTIFICACION,
            OPOSICION),
    POR_LEY(
            SolicitudDeDatos.RECHAZADA,
            "No lo podemos hacer: la ley nos obliga a guardar o usar ese dato mientras tengas tu cuenta.",
            RECTIFICACION,
            OPOSICION),
    CUENTA_CON_PENDIENTES(
            SolicitudDeDatos.RECHAZADA,
            "Para borrar tus datos, tu cuenta no puede tener saldo, deudas ni grupos activos. Resolvelo y volvé a pedirlo.",
            CANCELACION),
    NO_ES_SOBRE_DATOS(
            SolicitudDeDatos.RECHAZADA,
            "Lo que escribiste no es un pedido sobre tus datos personales. Contanoslo desde Reclamos, así lo atiende el equipo que corresponde.",
            ACCESO,
            PORTABILIDAD,
            RECTIFICACION,
            OPOSICION,
            CANCELACION);

    private final String resultado;
    private final String texto;
    private final Set<TipoDeSolicitud> sirvePara;

    RespuestaFija(String resultado, String texto, TipoDeSolicitud... sirvePara) {
        this.resultado = resultado;
        this.texto = texto;
        this.sirvePara = Set.of(sirvePara);
    }

    public String resultado() {
        return resultado;
    }

    public boolean sirvePara(TipoDeSolicitud tipo) {
        return sirvePara.contains(tipo);
    }

    /** Lo que va a leer la persona. */
    public String para(TipoDeSolicitud tipo) {
        if (this != CUMPLIDO) {
            return texto;
        }
        return switch (tipo) {
            case ACCESO, PORTABILIDAD ->
                "Te entregamos la copia de tus datos. Hay información que la ley no nos deja mostrar: se lo decimos igual a todas las"
                        + " personas.";
            case RECTIFICACION -> "Corregimos lo que pediste.";
            case OPOSICION -> "Dejamos de usar tus datos para lo que pediste.";
            case CANCELACION ->
                throw new IllegalStateException("Un borrado se cumple con su constancia, no con una respuesta");
        };
    }

    public static List<RespuestaFija> de(TipoDeSolicitud tipo) {
        return Stream.of(values()).filter(r -> r.sirvePara(tipo)).toList();
    }
}
