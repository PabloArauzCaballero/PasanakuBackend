package bo.aportaya.plataforma.web.idempotencia;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.SinContextoDeSesion;
import bo.aportaya.plataforma.web.seguridad.PermisoAntesDeRecibir;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.jooq.DSLContext;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * {@code Idempotency-Key} de verdad: reserva la clave, deja que la peticion corra una sola vez, guarda la
 * respuesta y la repite (F1.L5.M09, regla 91.1.4).
 *
 * <p>Hasta aca la clave llegaba al controlador y se descartaba: reintentar una mutacion repetia el efecto. Este
 * filtro lo resuelve una vez para todos los servicios de apoyo, sin tocar cada controlador:
 *
 * <ol>
 *   <li>La reserva se hace en una transaccion APARTE y se confirma antes de ejecutar nada: dos peticiones
 *       simultaneas con la misma clave se separan por el indice unico, y la segunda recibe {@code 409} (en
 *       proceso), nunca un segundo efecto.
 *   <li>La misma clave con OTRO cuerpo (o otra ruta) es {@code 409 AP-CU00-01}, no una reejecucion silenciosa. Lo que
 *       solo autoriza el pedido no cuenta como otro cuerpo ({@link CuerpoQueIdentifica}).
 *   <li>Solo una respuesta {@code 2xx} se guarda para repetirse. Un rechazo (4xx) o un fallo (5xx) LIBERA la
 *       reserva: el cliente corrige y reintenta con la misma clave sin quedar atado a un error de ayer.
 *   <li>El reintento recibe el mismo codigo y el mismo cuerpo, con {@code Idempotency-Replayed: true}.
 * </ol>
 *
 * <p>Lo que NO hace, a proposito: no hace atomico el efecto con el guardado de la respuesta (son dos
 * transacciones). Si el proceso muere entre ambos, la clave queda reservada hasta que expire
 * ({@code aportaya.idempotencia.vigencia}) y el reintento recibe {@code 409}: es preferible a repetir dinero. Una
 * operacion que ya es idempotente por si sola se declara retomable ({@link AjustesDeIdempotencia}).
 * Tampoco repite cabeceras de la respuesta original (p. ej. {@code Location}); repite codigo y cuerpo JSON.
 *
 * <p>No se anota {@code @Component}: lo declara {@code ConfiguracionComunWeb} solo si el servicio lo prende con
 * {@code aportaya.idempotencia.persistida=true}. Va DESPUES de la cadena de seguridad (orden por omision) porque
 * necesita saber quien opera: la identidad de la clave es (usuario, operacion, clave).
 */
public class FiltroDeIdempotenciaPersistida extends OncePerRequestFilter {

    public static final String CABECERA = "Idempotency-Key";
    public static final String CABECERA_REPETIDA = "Idempotency-Replayed";

    /** Despues de la cadena de seguridad (-100) y antes de cualquier filtro de aplicacion con orden por omision. */
    public static final int ORDEN = org.springframework.core.Ordered.LOWEST_PRECEDENCE - 100;

    private static final Set<String> METODOS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final int LARGO_OPERACION = 40;
    private static final int LARGO_CLAVE = 100;
    private static final Pattern SEGMENTO_VARIABLE =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}|[0-9]+");

    private final Idempotencia idempotencia;
    private final Datos datos;
    private final TransaccionAparte aparte;
    private final SesionDeLaPeticion sesion;
    private final HandlerExceptionResolver errores;
    private final CuerpoQueIdentifica identifica;
    private final AjustesDeIdempotencia ajustes;
    private final PermisoAntesDeRecibir permiso;

    public FiltroDeIdempotenciaPersistida(
            Idempotencia idempotencia,
            Datos datos,
            TransaccionAparte aparte,
            SesionDeLaPeticion sesion,
            HandlerExceptionResolver errores,
            AjustesDeIdempotencia ajustes,
            PermisoAntesDeRecibir permiso) {
        this.idempotencia = idempotencia;
        this.datos = datos;
        this.aparte = aparte;
        this.sesion = sesion;
        this.errores = errores;
        this.identifica = new CuerpoQueIdentifica(ajustes.camposQueAutorizan());
        this.ajustes = ajustes;
        this.permiso = permiso;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        String claveCruda = peticion.getHeader(CABECERA);
        if (!METODOS.contains(peticion.getMethod()) || claveCruda == null || claveCruda.isBlank()) {
            cadena.doFilter(peticion, respuesta);
            return;
        }
        ContextoSesion ctx;
        try {
            ctx = sesion.actual();
        } catch (SinContextoDeSesion sinSesion) {
            // Ruta publica o sin token: no hay quien sea dueño de la clave. Que decida la guardia.
            cadena.doFilter(peticion, respuesta);
            return;
        }

        HttpServletRequest repetible;
        String huella;
        if (esMultipart(peticion)) {
            if (!permiso.admite(peticion, respuesta)) {
                cadena.doFilter(peticion, respuesta); // sin permiso no se reciben los archivos: lo rechaza la guardia
                return;
            }
            // El contenedor arma las partes leyendo el MISMO flujo: leerlo aca lo dejaba vacio y toda subida con clave
            // respondia 400 (E7, C10). Se dejan armar primero y la huella sale de ellas: ademas, el separador del
            // multipart cambia en cada reintento y con los bytes crudos la misma subida parecia otra.
            try {
                huella = huellaDePartes(peticion);
            } catch (IllegalStateException | IOException | ServletException ilegible) {
                // Archivo mayor al tope o partes rotas: el contenedor repite el mismo rechazo cuando Spring las pide.
                cadena.doFilter(peticion, respuesta);
                return;
            }
            repetible = peticion;
        } else {
            byte[] cuerpo = peticion.getInputStream().readAllBytes();
            repetible = new PeticionRepetible(peticion, cuerpo);
            huella = huellaDe(peticion, identifica.de(cuerpo));
        }
        String operacion = operacionDe(peticion.getMethod(), peticion.getRequestURI());
        ClaveIdempotencia clave = claveDe(claveCruda.strip());

        UUID testigo;
        try {
            testigo = aparte.en(() -> datos.conContexto(
                    ctx,
                    dsl -> ajustes.operacionesRetomables().contains(operacion)
                            ? idempotencia.exigirRetomable(dsl, ctx, operacion, clave, huella, ajustes.enProceso())
                            : idempotencia.exigirNueva(dsl, ctx, operacion, clave, huella)));
        } catch (RuntimeException rechazo) {
            responder(peticion, respuesta, rechazo);
            return;
        }

        ContentCachingResponseWrapper envuelta = new ContentCachingResponseWrapper(respuesta);
        boolean propia;
        try {
            cadena.doFilter(repetible, envuelta);
        } catch (IOException | ServletException | RuntimeException fallo) {
            if (enSuTransaccion(ctx, dsl -> idempotencia.liberar(dsl, testigo))) {
                throw fallo;
            }
            responder(peticion, respuesta, loQueQuedo(ctx, operacion, clave));
            return;
        }

        int estado = envuelta.getStatus();
        byte[] salida = envuelta.getContentAsByteArray();
        if (estado >= 200 && estado < 300 && esJson(envuelta, salida)) {
            String json = salida.length == 0 ? "null" : new String(salida, StandardCharsets.UTF_8);
            propia = enSuTransaccion(ctx, dsl -> idempotencia.guardarRespuesta(dsl, testigo, estado, json));
        } else {
            // Un rechazo o un fallo no se repite: libera la reserva para que el reintento se ejecute.
            propia = enSuTransaccion(ctx, dsl -> idempotencia.liberar(dsl, testigo));
        }
        if (propia) {
            envuelta.copyBodyToResponse();
            return;
        }
        // Tardo tanto que otro reintento la retomo: no contesta lo suyo, que podria no ser lo que quedo guardado.
        responder(peticion, respuesta, loQueQuedo(ctx, operacion, clave));
    }

    private RuntimeException loQueQuedo(ContextoSesion ctx, String operacion, ClaveIdempotencia clave) {
        return enSuTransaccion(ctx, dsl -> idempotencia.loQueQuedo(dsl, ctx, operacion, clave));
    }

    private <T> T enSuTransaccion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return aparte.en(() -> datos.conContexto(ctx, trabajo));
    }

    /**
     * OperacionRepetida / IdempotenciaEnProceso / IdempotenciaConflicto: el manejador global ya sabe
     * como responder cada una (200 con la original, 409, 409). Se reutiliza, no se duplica.
     */
    private void responder(HttpServletRequest peticion, HttpServletResponse respuesta, RuntimeException rechazo) {
        if (rechazo instanceof OperacionRepetida) {
            respuesta.setHeader(CABECERA_REPETIDA, "true");
        }
        if (errores.resolveException(peticion, respuesta, null, rechazo) == null) {
            throw rechazo;
        }
    }

    private static boolean esJson(HttpServletResponse respuesta, byte[] salida) {
        if (salida.length == 0) {
            return true;
        }
        String tipo = respuesta.getContentType();
        return tipo != null && tipo.toLowerCase().contains("json");
    }

    /** {@code POST /grupos/{id}/x}: los segmentos que son un UUID o un numero pasan a {@code {id}}. */
    static String operacionDe(String metodo, String uri) {
        StringBuilder ruta = new StringBuilder();
        for (String segmento : uri.split("/")) {
            if (segmento.isEmpty()) {
                continue;
            }
            ruta.append('/').append(SEGMENTO_VARIABLE.matcher(segmento).matches() ? "{id}" : segmento);
        }
        String completa = metodo + " " + ruta;
        if (completa.length() <= LARGO_OPERACION) {
            return completa;
        }
        return completa.substring(0, LARGO_OPERACION - 9) + "~"
                + sha256(completa).substring(0, 8);
    }

    private static ClaveIdempotencia claveDe(String cruda) {
        if (cruda.length() <= LARGO_CLAVE) {
            return new ClaveIdempotencia(cruda);
        }
        return new ClaveIdempotencia("h:" + sha256(cruda).substring(0, 62));
    }

    /** La huella cubre metodo, ruta completa, consulta y cuerpo: otra ruta con la misma clave es otra peticion. */
    private static String huellaDe(HttpServletRequest peticion, byte[] cuerpo) {
        MessageDigest resumen = resumen();
        resumen.update(cabezaDe(peticion));
        resumen.update(cuerpo);
        return HexFormat.of().formatHex(resumen.digest());
    }

    private static byte[] cabezaDe(HttpServletRequest peticion) {
        String cabeza = peticion.getMethod() + " " + peticion.getRequestURI() + "?"
                + (peticion.getQueryString() == null ? "" : peticion.getQueryString()) + "\n";
        return cabeza.getBytes(StandardCharsets.UTF_8);
    }

    private static boolean esMultipart(HttpServletRequest peticion) {
        String tipo = peticion.getContentType();
        return tipo != null && tipo.toLowerCase(java.util.Locale.ROOT).startsWith("multipart/");
    }

    /** Cada parte aporta su nombre, su largo y el resumen de su contenido, en el orden en que llego. */
    private static String huellaDePartes(HttpServletRequest peticion) throws IOException, ServletException {
        MessageDigest resumen = resumen();
        resumen.update(cabezaDe(peticion));
        byte[] tramo = new byte[8192];
        for (Part parte : peticion.getParts()) {
            MessageDigest contenido = resumen();
            try (var flujo = parte.getInputStream()) {
                for (int n = flujo.read(tramo); n >= 0; n = flujo.read(tramo)) {
                    contenido.update(tramo, 0, n);
                }
            }
            resumen.update((parte.getName() + "\n" + parte.getSize() + "\n").getBytes(StandardCharsets.UTF_8));
            resumen.update(contenido.digest());
        }
        return HexFormat.of().formatHex(resumen.digest());
    }

    private static String sha256(String texto) {
        return HexFormat.of().formatHex(resumen().digest(texto.getBytes(StandardCharsets.UTF_8)));
    }

    private static MessageDigest resumen() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
