package bo.aportaya.plataforma.web.errores;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.idempotencia.IdempotenciaConflicto;
import bo.aportaya.plataforma.web.idempotencia.IdempotenciaEnProceso;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.Publico;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Un controlador que existe solo para que el manejador global tenga algo que manejar.
 *
 * <p>No se prueba el manejador llamandolo a mano: llamarlo a mano saltea el
 * {@code DispatcherServlet}, y entonces lo que se prueba es un metodo, no el
 * comportamiento de la API. La mitad de los casos —el JSON roto, el verbo equivocado,
 * el tipo de contenido, la ruta inexistente— <b>solo existen</b> pasando por la
 * infraestructura MVC.
 *
 * <p>Vive en las fuentes de prueba: no se despliega, no aparece en ningun contrato y
 * ningun servicio lo carga.
 */
@RestController
@org.springframework.validation.annotation.Validated
public class ControladorDeEnsayo {

    /** Lo que devuelve el camino feliz, con dinero adentro para probar la frontera. */
    public record Salida(UUID id, String nombre, Dinero saldo) {}

    /** Entrada con las tres validaciones tipicas del proyecto. */
    public record Entrada(@NotBlank String nombre, @Email String correo, @Size(min = 8) String clave, Dinero monto) {}

    @PostMapping("/ensayo/recursos")
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<Salida> crear(@Valid @RequestBody Entrada entrada) {
        return ResponseEntity.status(201)
                .body(new Salida(
                        UUID.fromString("00000000-0000-4000-8000-00000000000a"),
                        entrada.nombre(),
                        Dinero.de("120.50", Moneda.BOB)));
    }

    @GetMapping("/ensayo/recursos/{id}")
    @Permiso("BILLETERA_VER")
    public Salida ver(@PathVariable UUID id) {
        return new Salida(id, "recurso", Dinero.de("0.00", Moneda.BOB));
    }

    @GetMapping("/ensayo/abierto")
    @Publico("es el endpoint con el que se prueba que @Publico realmente abre")
    public Map<String, String> abierto() {
        return Map.of("estado", "abierto");
    }

    /** Un cuerpo con lo que se mira al leer: listas, texto y fechas. */
    public record Lectura(
            java.util.List<String> textos,
            java.util.Set<String> unicos,
            java.time.LocalDate dia,
            java.time.OffsetDateTime instante) {}

    @PostMapping("/ensayo/lectura")
    @Publico("prueba de la lectura del cuerpo: no guarda nada")
    public Map<String, String> lectura(@RequestBody Lectura cuerpo) {
        return Map.of("estado", "leido");
    }

    @GetMapping("/ensayo/dia")
    @Publico("prueba de la lectura de una fecha: no lee ni escribe nada")
    public Map<String, String> dia(
            @RequestParam
                    @org.springframework.format.annotation.DateTimeFormat(
                            iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                    java.time.LocalDate dia) {
        return Map.of("dia", dia.toString());
    }

    @GetMapping("/ensayo/archivo-enorme")
    @Publico("prueba del archivo por encima del limite")
    public void archivoEnorme() {
        throw new org.springframework.web.multipart.MaxUploadSizeExceededException(1);
    }

    @GetMapping("/ensayo/archivo-ilegible")
    @Publico("prueba del envio ilegible")
    public void archivoIlegible() {
        throw new org.springframework.web.multipart.MultipartException("ilegible");
    }

    @GetMapping("/ensayo/archivo-ausente")
    @Publico("prueba de la parte que falta")
    public void archivoAusente() throws Exception {
        throw new org.springframework.web.multipart.support.MissingServletRequestPartException("archivo");
    }

    /** Una descarga: la ruta solo da una imagen. */
    @GetMapping(value = "/ensayo/archivo", produces = "image/png")
    @Publico("prueba del tipo de respuesta: bytes fijos")
    public byte[] archivo() {
        return new byte[] {(byte) 0x89, 'P', 'N', 'G'};
    }

    /**
     * R5-12 · lo que hace media docena de casos de uso: guardar la traza como UUID ({@code UUID.fromString}). Con un
     * {@code X-Request-Id} de cliente que no era UUID, esto era un 500 AP-INT-01.
     */
    @GetMapping("/ensayo/traza-como-uuid")
    @Publico("prueba del filtro de traza: no lee ni escribe nada")
    public Map<String, String> trazaComoUuid() {
        return Map.of(
                "traza",
                UUID.fromString(bo.aportaya.plataforma.web.traza.Traza.actual()).toString());
    }

    @GetMapping("/ensayo/solo-rol")
    @Permiso("ORGANIZADOR")
    public Map<String, String> soloRol() {
        return Map.of("estado", "ok");
    }

    /** Dos poblaciones, dos codigos: el rol de grupo PARTICIPANTE y el permiso de operacion de backoffice. */
    @GetMapping("/ensayo/dos-puertas")
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo("SOLICITUD_INGRESO_VER")
    public Map<String, String> dosPuertas() {
        return Map.of("estado", "ok");
    }

    /** Una ruta de la lista cerrada de CU-134: la puede usar una sesion con alcance restringido. */
    @GetMapping("/ensayo/en-restriccion")
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public Map<String, String> enRestriccion() {
        return Map.of("estado", "ok");
    }

    @GetMapping("/ensayo/en-restriccion/con-interruptor")
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion(interruptor = "ensayo.suspendida.puede")
    public String enRestriccionConInterruptor() {
        return "ok";
    }

    @GetMapping("/ensayo/con-parametro")
    @Permiso("BILLETERA_VER")
    public Map<String, String> conParametro(@RequestParam String desde) {
        return Map.of("desde", desde);
    }

    @GetMapping("/ensayo/con-parametro-restringido")
    @Permiso("BILLETERA_VER")
    public Map<String, String> conParametroRestringido(
            @RequestParam @Pattern(regexp = "^\\d{4}-\\d{2}$") String periodo) {
        return Map.of("periodo", periodo);
    }

    @PostMapping("/ensayo/con-cabecera")
    @Permiso("BILLETERA_OPERAR")
    public Map<String, String> conCabecera(@RequestHeader("Idempotency-Key") UUID clave) {
        return Map.of("clave", clave.toString());
    }

    // ---------------------------------------------------------------- fallos --

    @GetMapping("/ensayo/regla-de-negocio")
    @Permiso("BILLETERA_VER")
    public Salida reglaDeNegocio() {
        throw new ErrorDeNegocio(CodigoError.de(21, 3), "El aporte no cubre la obligacion.", Map.of("faltan", "35.00"));
    }

    @GetMapping("/ensayo/conflicto-de-estado")
    @Permiso("BILLETERA_VER")
    public Salida conflictoDeEstado() {
        throw new bo.aportaya.plataforma.dominio.ConflictoDeEstado(
                CodigoError.de(21, 8), "El recurso ya esta resuelto.", Map.of("estado", "APROBADA"));
    }

    @GetMapping("/ensayo/retirada")
    @Permiso("BILLETERA_VER")
    public Salida retirada() {
        throw new OperacionRetirada(CodigoError.de(21, 9), "Esa operacion ya no existe.");
    }

    @GetMapping("/ensayo/servicio-no-disponible")
    @Permiso("BILLETERA_VER")
    public Salida servicioNoDisponible() {
        throw new ServicioNoDisponible(CodigoError.de(64, 9), "No pudimos verificar tu identidad ahora.", 60);
    }

    @GetMapping("/ensayo/regla-del-dominio")
    @Permiso("BILLETERA_VER")
    public Salida reglaDelDominio() {
        throw new ErrorDeDominio("un monto negativo no es un monto");
    }

    @GetMapping("/ensayo/restriccion-conocida")
    @Permiso("BILLETERA_VER")
    public Salida restriccionConocida() {
        throw new DataIntegrityViolationException(
                "ERROR: duplicate key value violates unique constraint \"uq_envio_idempotencia\"");
    }

    @GetMapping("/ensayo/restriccion-desconocida")
    @Permiso("BILLETERA_VER")
    public Salida restriccionDesconocida() {
        throw new DataIntegrityViolationException(
                "ERROR: null value in column \"columna_que_el_catalogo_no_conoce\" of relation \"tabla_secreta\"");
    }

    /** Una unicidad que el catalogo no conoce y cuyo mensaje trae el VALOR repetido (sintetico). */
    @GetMapping("/ensayo/restriccion-con-valor")
    @Permiso("BILLETERA_VER")
    public Salida restriccionConValor() {
        throw new DataIntegrityViolationException(
                "ERROR: duplicate key value violates unique constraint \"uq_sin_catalogo\"\n"
                        + "  Detail: Key (telefono)=(+59170000000) already exists.");
    }

    /**
     * Lo que lanzan de verdad los servicios: la excepcion de jOOQ, con la de JDBC
     * adentro y su SQLSTATE. El {@code DSLContext} del proyecto no traduce a la de
     * Spring, asi que esta es la forma en que llega un rechazo real de la base.
     */
    @GetMapping("/ensayo/jooq/{sqlState}")
    @Permiso("BILLETERA_VER")
    public Salida rechazoDeJooq(@PathVariable String sqlState, @RequestParam(defaultValue = "") String restriccion) {
        String mensaje = restriccion.isEmpty()
                ? "ERROR: algo fallo"
                : "ERROR: duplicate key value violates unique constraint \"" + restriccion + "\"\n"
                        + "  Detail: Key (correo)=(persona@ejemplo.test) already exists.";
        throw new org.jooq.exception.IntegrityConstraintViolationException(
                "SQL [insert into tabla_secreta ...]; " + mensaje, new java.sql.SQLException(mensaje, sqlState));
    }

    /** El RAISE EXCEPTION de un disparador: la regla adelante y, detras, valores de la fila. */
    @GetMapping("/ensayo/disparador")
    @Permiso("BILLETERA_VER")
    public Salida rechazoDeDisparador(@RequestParam String regla) {
        String mensaje = "ERROR: " + regla + ": la fila de persona@ejemplo.test no se toca";
        throw new org.jooq.exception.DataAccessException(
                "SQL [update tabla_secreta]; " + mensaje, new java.sql.SQLException(mensaje, "P0001"));
    }

    @GetMapping("/ensayo/jooq-sin-sqlstate")
    @Permiso("BILLETERA_VER")
    public Salida rechazoDeJooqSinSqlState() {
        throw new org.jooq.exception.DataAccessException("SQL [select 1]; conexion cerrada");
    }

    @GetMapping("/ensayo/idempotencia-conflicto")
    @Permiso("BILLETERA_VER")
    public Salida idempotenciaConflicto() {
        throw new IdempotenciaConflicto();
    }

    @GetMapping("/ensayo/idempotencia-en-proceso")
    @Permiso("BILLETERA_VER")
    public Salida idempotenciaEnProceso() {
        throw new IdempotenciaEnProceso();
    }

    @GetMapping("/ensayo/fallo-no-previsto")
    @Permiso("BILLETERA_VER")
    public Salida falloNoPrevisto() {
        throw new IllegalStateException("jdbc:postgresql://interna:5432/pasanaku password=supersecreto");
    }
}
