package bo.aportaya.plataforma.web.errores;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.SinContextoDeSesion;
import bo.aportaya.plataforma.web.idempotencia.IdempotenciaConflicto;
import bo.aportaya.plataforma.web.idempotencia.IdempotenciaEnProceso;
import bo.aportaya.plataforma.web.idempotencia.OperacionRepetida;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Traduce, y no deja pasar nada crudo.
 *
 * <p>El mapeo es el de {@code errores-api}: {@code 400} para el esquema,
 * {@code 422} para la regla de negocio, {@code 410} para la operacion retirada, {@code 409} para lo que rechaza la base,
 * {@code 403} sin permiso y {@code 500} con **solo** la traza.
 *
 * <p>Una restriccion que dispara y no tiene regla sale con el codigo de su clase de
 * falla ({@link FallaDeLaBase}, {@code AP-BD-0n}) y queda en la bitacora como WARN con
 * su nombre: el cliente necesita distinguir un duplicado de una caida, y el equipo
 * necesita encontrar el caso que nadie valido antes de escribir. Solo lo que no trae
 * SQLSTATE reconocible sigue saliendo {@code 500}.
 */
@RestControllerAdvice
public class ManejadorGlobalDeErrores {

    private static final Logger BITACORA = LoggerFactory.getLogger(ManejadorGlobalDeErrores.class);

    private final TraduccionDeRestricciones traduccion;

    public ManejadorGlobalDeErrores(TraduccionDeRestricciones traduccion) {
        this.traduccion = traduccion;
    }

    /** Regla del caso de uso: 422 con su AP-CU<NN>-<nn>. */
    @ExceptionHandler(ErrorDeNegocio.class)
    public ResponseEntity<ErrorApi> reglaDeNegocio(ErrorDeNegocio e) {
        BITACORA.info("regla de negocio {}: {}", e.codigo(), e.getMessage());
        return ResponseEntity.unprocessableEntity()
                .body(new ErrorApi(e.codigo().valor(), e.getMessage(), e.detalle(), Traza.actual()));
    }

    /**
     * El recurso ya esta en un estado que no admite la operacion: 409 con su AP-CU<NN>-<nn> y sin efecto (F1.L4.M20).
     * Mas especifico que {@code reglaDeNegocio}: Spring lo prioriza por tipo.
     */
    @ExceptionHandler(ConflictoDeEstado.class)
    public ResponseEntity<ErrorApi> conflictoDeEstado(ConflictoDeEstado e) {
        BITACORA.info("conflicto de estado {}: {}", e.codigo(), e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorApi(e.codigo().valor(), e.getMessage(), e.detalle(), Traza.actual()));
    }

    /**
     * Una operacion que el producto retiro: 410 con su AP-CU<NN>-<nn> y sin efecto (regla 98.1.3). Mas especifico
     * que {@code reglaDelDominio}: Spring lo prioriza por tipo.
     */
    @ExceptionHandler(OperacionRetirada.class)
    public ResponseEntity<ErrorApi> operacionRetirada(OperacionRetirada e) {
        BITACORA.info("operacion retirada {}", e.codigo());
        return ResponseEntity.status(HttpStatus.GONE)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** Un servicio del que depende la decision no contesto: 503 con su codigo y {@code Retry-After} (regla 98.2.4). */
    @ExceptionHandler(ServicioNoDisponible.class)
    public ResponseEntity<ErrorApi> servicioNoDisponible(ServicioNoDisponible e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header("Retry-After", String.valueOf(e.reintentarEnSegundos()))
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /**
     * Clave de idempotencia repetida: 200 con LA RESPUESTA ORIGINAL, integra.
     *
     * <p>No es un 409: el cliente hizo lo correcto al reintentar, y la red hizo lo
     * que hace. Devolverle un conflicto lo obligaria a distinguir un fallo real de
     * un duplicado, que es justo lo que la clave existe para ahorrarle.
     */
    @ExceptionHandler(OperacionRepetida.class)
    public ResponseEntity<String> operacionRepetida(OperacionRepetida e) {
        return ResponseEntity.status(e.codigoHttp())
                .header("Content-Type", "application/json")
                .body(e.cuerpo());
    }

    /**
     * Misma clave e igual operacion, otro cuerpo: {@code 409}, no {@code 200} y no el
     * {@code 422} generico de {@link ErrorDeNegocio} — mas especifico que
     * {@code reglaDeNegocio}, Spring lo prioriza por tipo (H1.S1.M4).
     */
    @ExceptionHandler(IdempotenciaConflicto.class)
    public ResponseEntity<ErrorApi> conflictoDeIdempotencia(IdempotenciaConflicto e) {
        BITACORA.info("idempotencia: {} con otro cuerpo", e.codigo());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** Hay una carrera (misma identidad reservada, sin respuesta final todavia): {@code 409}. */
    @ExceptionHandler(IdempotenciaEnProceso.class)
    public ResponseEntity<ErrorApi> idempotenciaEnProceso(IdempotenciaEnProceso e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de("AP-CU00-02", e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(SinContextoDeSesion.class)
    public ResponseEntity<ErrorApi> sinSesion(SinContextoDeSesion e) {
        BITACORA.warn("consulta sin contexto de sesion");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorApi.de("AP-SES-01", "Inicia sesion para continuar.", Traza.actual()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorApi> sinPermiso(AccessDeniedException e) {
        // Sin detalles: decir por que se niega ya es contar que el recurso existe.
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de("AP-SEG-01", "No tenes acceso a este recurso.", Traza.actual()));
    }

    /** Demasiadas consultas del mismo actor: 429 con cuanto esperar. Sin eco de lo que preguntaba. */
    @ExceptionHandler(LimiteDeUsoExcedido.class)
    public ResponseEntity<ErrorApi> limiteDeUso(LimiteDeUsoExcedido e) {
        BITACORA.info(
                "limite de uso excedido; reintentar en {} s", e.reintentarEn().toSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(
                        "Retry-After",
                        String.valueOf(Math.max(1, e.reintentarEn().toSeconds())))
                .body(ErrorApi.de("AP-LIM-01", "Hiciste demasiadas consultas. Esperá un momento.", Traza.actual()));
    }

    /**
     * Lo que rechaza la BASE: 409 con la regla traducida, o el codigo de su clase de
     * falla si la restriccion no tiene regla.
     *
     * <p>Atrapa las DOS jerarquias. Los servicios hablan con la base por jOOQ y un
     * {@code DSLContext} propio ({@code ConfiguracionDeDatos}) que no traduce a la de
     * Spring: atrapar solo {@code org.springframework.dao.DataAccessException} dejaba
     * pasar todo rechazo real de la base a {@code falloNoPrevisto}, como {@code 500}.
     * Asi salio el alta con correo repetido (2026-10-15, {@code uq_usuario_correo}).
     *
     * <p>La bitacora lleva el nombre de la restriccion y el SQLSTATE, nunca el mensaje
     * crudo: el de PostgreSQL trae {@code Key (correo)=(...)}, el valor que se violo.
     */
    @ExceptionHandler({DataAccessException.class, org.jooq.exception.DataAccessException.class})
    public ResponseEntity<ErrorApi> restriccionDeLaBase(RuntimeException e) {
        String mensajeCrudo = raiz(e).getMessage();
        String restriccion = RastroSeguro.restriccionDe(mensajeCrudo);
        String sqlState = FallaDeLaBase.sqlState(e).orElse("-");
        var regla = traduccion.traducir(mensajeCrudo);
        if (regla.isPresent()) {
            BITACORA.info("restriccion {} rechazo la escritura", regla.get().codigo());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ErrorApi.de(regla.get().codigo(), regla.get().mensaje() + ".", Traza.actual()));
        }
        return FallaDeLaBase.de(e)
                .map(falla -> {
                    // WARN y no INFO: una restriccion sin regla es un caso que el caso de
                    // uso no valido antes de escribir. El cliente recibe un codigo estable;
                    // el equipo tiene que poder encontrarlo para curarlo.
                    BITACORA.warn(
                            "rechazo de la base sin regla en el catalogo: codigo={} sqlstate={} restriccion={}",
                            falla.codigo(),
                            sqlState,
                            restriccion);
                    return ResponseEntity.status(falla.estado())
                            .body(ErrorApi.de(falla.codigo(), falla.mensaje(), Traza.actual()));
                })
                .orElseGet(() -> {
                    // Ni el mensaje del driver ni la excepcion entera: ahi viaja el valor que violo
                    // la restriccion. Se deja el nombre de la restriccion y el rastro (RastroSeguro).
                    BITACORA.error(
                            "falla de la base sin SQLSTATE catalogado: sqlstate={} restriccion={} trazaId={} causa={}",
                            sqlState,
                            RastroSeguro.restriccionDe(mensajeCrudo),
                            Traza.actual(),
                            RastroSeguro.de(e));
                    return sinPrevision();
                });
    }

    /** Entrada invalida por el contrato: 400 con la lista de campos. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorApi> entradaInvalida(MethodArgumentNotValidException e) {
        Map<String, Object> campos = new LinkedHashMap<>();
        e.getBindingResult()
                .getFieldErrors()
                .forEach(error -> campos.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest()
                .body(new ErrorApi("AP-VAL-01", "Revisa los datos del formulario.", campos, Traza.actual()));
    }

    /**
     * Lo que el cliente mando mal, y **no es un fallo del servidor**.
     *
     * <p>Un JSON roto, una fecha que no es una fecha, un UUID que no es un UUID, un
     * parametro que falta. Sin esto todo eso caia en {@code falloNoPrevisto} y salia
     * como {@code 500}: se descubrio corriendo la coleccion de humo, mandando una
     * {@code fechaNacimiento} invalida al registro.
     *
     * <p>Se atrapa tambien {@link ConstraintViolationException}: cuando un parametro de
     * consulta o de ruta viola su restriccion del contrato —un {@code pattern}, un
     * {@code minimum}—, la validacion NO llega como excepcion de Spring MVC sino como
     * la de Jakarta, porque la lanza el proxy de {@code @Validated} de la interfaz
     * generada. Sin este caso salia {@code 500}: un fallo del servidor por un
     * {@code periodo} mal escrito, en todo endpoint con parametros restringidos.
     *
     * <p>Se atrapa {@link ServletRequestBindingException} y no solo el parametro que
     * falta: de ahi cuelga tambien la <b>cabecera</b> que falta, y ese caso salia como
     * {@code 500}. No era teorico — {@code Idempotency-Key} es obligatoria en toda
     * operacion con efecto, y olvidarla es el error mas facil de cometer contra esta
     * API. Devolvia un fallo del servidor por algo que el cliente puede arreglar solo,
     * y encima escribia ERROR en la bitacora, que es como una alerta real se pierde
     * entre el ruido.
     *
     * <p>Importa por tres cosas distintas. Al cliente le decimos que se equivoco el, no
     * nosotros. La bitacora deja de llenarse de ERROR por peticiones malformadas, que
     * es como una alerta real se pierde entre el ruido. Y cualquiera que mande basura a
     * proposito deja de poder simular una caida.
     *
     * <p>El detalle es corto a proposito: **no se devuelve el mensaje del parser**.
     * Trae nombres de clases y de campos internos, y eso es contarle al que prueba como
     * esta hecho el servidor por dentro.
     */
    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class,
        ServletRequestBindingException.class,
        ConstraintViolationException.class,
        HandlerMethodValidationException.class
    })
    public ResponseEntity<ErrorApi> entradaMalFormada(Exception e) {
        BITACORA.info("entrada mal formada: {}", e.getClass().getSimpleName());
        return ResponseEntity.badRequest()
                .body(ErrorApi.de("AP-VAL-02", "Revisa el formato de los datos enviados.", Traza.actual()));
    }

    /** El verbo no existe para esa ruta. Es 405, no 500 ni 404. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorApi> metodoNoSoportado(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(ErrorApi.de("AP-VAL-03", "Ese metodo no aplica a esta ruta.", Traza.actual()));
    }

    /** El cuerpo vino en un formato que no servimos. */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorApi> tipoNoSoportado(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(ErrorApi.de("AP-VAL-04", "El cuerpo tiene que ser application/json.", Traza.actual()));
    }

    /**
     * La ruta no existe. Sale con el mismo cuerpo que todo lo demas.
     *
     * <p>Un 404 con la pagina de Tomcat cuenta la version del servidor y que hay un
     * Tomcat. No es grave por si solo; es un dato gratis para quien esta mirando.
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorApi> rutaInexistente(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "Esa ruta no existe.", Traza.actual()));
    }

    @ExceptionHandler(ErrorDeDominio.class)
    public ResponseEntity<ErrorApi> reglaDelDominio(ErrorDeDominio e) {
        return ResponseEntity.unprocessableEntity().body(ErrorApi.de("AP-DOM-01", e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorApi> falloNoPrevisto(Exception e) {
        BITACORA.error("fallo no previsto trazaId={} causa={}", Traza.actual(), RastroSeguro.de(e));
        return sinPrevision();
    }

    /** Solo la traza. Nada mas: el error no ensena la arquitectura. */
    private ResponseEntity<ErrorApi> sinPrevision() {
        return ResponseEntity.internalServerError()
                .body(ErrorApi.de("AP-INT-01", "No pudimos completar la operacion. Volve a intentar.", Traza.actual()));
    }

    private Throwable raiz(Throwable e) {
        Throwable actual = e;
        while (actual.getCause() != null && actual.getCause() != actual) {
            actual = actual.getCause();
        }
        return actual;
    }
}
