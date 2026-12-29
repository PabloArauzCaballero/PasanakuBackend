package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.AvisosDeCompra;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.EntradaCompra;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.aplicacion.CU167EntregarConCodigo;
import bo.aportaya.publicidad.aplicacion.EsperaDeReintentos;
import bo.aportaya.publicidad.aplicacion.EventosDelReclamo;
import bo.aportaya.publicidad.aplicacion.ReclamoAlEntregar;
import bo.aportaya.publicidad.consumo.ConsumidorDeLiberacionesKafka;
import bo.aportaya.publicidad.infraestructura.CodigosDeEntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ReclamoDeEntregaRepositorio;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import bo.aportaya.publicidad.socios.aplicacion.AutorizacionDeEntrega;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/**
 * Armado comun de las pruebas de CU-139 (CORR-C H5) contra PostgreSQL real. {@code nucleo-financiero} es el DOBLE
 * DECLARADO {@link DobleDeNucleo} del contrato {@code BilleteraDeCompras} (regla 65). Datos SINTETICOS.
 */
abstract class BaseDeCompras extends BaseDeLaTienda {

    static final ObjectMapper JSON = new ObjectMapper();

    /** SINTETICO: solo de estas pruebas. */
    static final String SECRETO = "secreto-sintetico-de-las-pruebas-de-entrega";

    DobleDeNucleo nucleo;
    /** Cuanto adelanta el reloj del servicio: para llegar a un reintento o a un vencimiento sin esperar. */
    Duration adelanto = Duration.ZERO;

    CU139ComprarAAliado cu139;
    ConsumidorDeLiberacionesKafka consumidor;
    UUID socio;
    UUID comprador;
    UUID representante;
    UUID billetera;
    UUID oferta;

    @BeforeEach
    void prepararCompras() {
        nucleo = new DobleDeNucleo();
        var datos = new Datos(dsl);
        cu139 = new CU139ComprarAAliado(
                datos,
                new CompraAAliadoRepositorio(),
                nucleo,
                new CU167EntregarConCodigo(new CodigosDeEntregaRepositorio(), SECRETO, Duration.ofMinutes(10), 5),
                new SucursalesRepositorio(),
                new AutorizacionDeEntrega(new RolesDelSocio(new VinculosDelSocioRepositorio())),
                new EsperaDeReintentos(
                        Duration.ofMinutes(1),
                        Duration.ofMinutes(30),
                        3,
                        Duration.ofMinutes(10),
                        Duration.ofMinutes(2)),
                avisos(),
                new ReclamoAlEntregar(new ReclamoDeEntregaRepositorio(), eventosDelReclamo()),
                transaccion.getTransactionManager(),
                () -> Instant.now().plus(adelanto),
                7);
        consumidor = new ConsumidorDeLiberacionesKafka(datos, cu139, transaccion.getTransactionManager());
        socio = fixtura.socio("ACTIVO");
        UUID pieza = fixtura.piezaAprobada(anuncianteDe(socio));
        oferta = publicacion(socio, pieza, "120.00", 3, null);
        comprador = fixtura.usuario();
        representante = fixtura.usuario();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.representante_socio_comercial (id, socio_comercial_id, usuario_id, estado, rol, registrado_por, creado_en) VALUES (gen_random_uuid(), ?, ?, 'ACTIVO', 'ADMIN', ?, now())
                """,
                socio,
                representante,
                representante);
        billetera = UUID.randomUUID();
    }

    // ------------------------------------------------------------------ apoyo

    /** Lo que se publico de esa compra, en el orden de su {@code version}. */
    List<JsonNode> avisosDe(UUID compra) throws IOException {
        List<JsonNode> todos = new ArrayList<>();
        for (var f : dslFixtura.fetch(
                """
                SELECT payload::text FROM publicidad.evento_dominio
                 WHERE tipo = 'publicidad.compra_actualizada' AND agregado_id = ?
                """,
                compra)) {
            todos.add(JSON.readTree(f.get(0, String.class)));
        }
        todos.sort(Comparator.comparingInt(e -> e.path("version").asInt()));
        return todos;
    }

    List<String> hechosDe(UUID compra) throws IOException {
        return avisosDe(compra).stream().map(e -> e.path("hecho").asText()).toList();
    }

    EventosDelReclamo eventosDelReclamo() {
        return new EventosDelReclamo(new VinculosDelSocioRepositorio(), new Outbox("publicidad"), () -> Instant.now()
                .plus(adelanto));
    }

    AvisosDeCompra avisos() {
        return new AvisosDeCompra(new VinculosDelSocioRepositorio(), new Outbox("publicidad"), () -> Instant.now()
                .plus(adelanto));
    }

    Vista comprar(String clave, UUID publicacion, String monto) {
        return cu139.comprar(
                new EntradaCompra(
                        publicacion,
                        billetera,
                        new BigDecimal(monto),
                        "BOB",
                        Optional.empty(),
                        Optional.of("evidencia-sintetica")),
                clave,
                contextoDe(comprador));
    }

    /** El codigo que quien compro pide en su app cuando tiene el producto (CU-167). */
    String codigoDe(Vista compra) {
        return cu139.emitirCodigo(compra.compraId(), contextoDe(comprador)).codigo();
    }

    /** El negocio confirma con el codigo de quien compro; si la entrega ya se confirmo, el codigo no se pide de nuevo. */
    Vista confirmar(Vista compra, String clave, UUID quien) {
        String codigo = "RETENIDA".equals(estado(compra.compraId())) ? codigoDe(compra) : null;
        return cu139.confirmarEntrega(compra.compraId(), codigo, clave, contextoDe(quien));
    }

    String evento(Vista compra) {
        UUID retencion = UUID.fromString(dslFixtura
                .fetchOne("SELECT retencion_id::text FROM publicidad.compra_a_aliado WHERE id = ?", compra.compraId())
                .get(0, String.class));
        return "{\"retencionId\":\"" + retencion + "\",\"motivo\":\"COMPRA_A_ALIADO\",\"referenciaTipo\":"
                + "\"COMPRA_A_ALIADO\",\"referenciaId\":\"" + compra.compraId() + "\",\"monto\":\"120.00\"}";
    }

    static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    int stockReservado(UUID publicacion) {
        return contar("SELECT stock_reservado FROM publicidad.publicacion_comercial WHERE id = ?", publicacion);
    }

    String estado(UUID compraId) {
        return dslFixtura
                .fetchOne("SELECT estado FROM publicidad.compra_a_aliado WHERE id = ?", compraId)
                .get(0, String.class);
    }

    UUID idPorClave(String clave) {
        return dslFixtura
                .fetchOne("SELECT id FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave)
                .get(0, UUID.class);
    }

    String estadoPorClave(String clave) {
        return dslFixtura
                .fetchOne("SELECT estado FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave)
                .get(0, String.class);
    }

    UUID anuncianteDe(UUID socioId) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.anunciante (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en) VALUES (?, 'SOCIO_COMERCIAL', ?, 'Aliado de prueba', 'ACTIVO', now())
                """,
                id,
                socioId);
        return id;
    }

    UUID publicacion(UUID socioId, UUID piezaId, String precio, int entregaDias, Integer stock) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO publicidad.publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, precio, moneda, entrega_estimada_dias, vigente_desde, vigente_hasta, estado, stock_total) VALUES (?, ?, ?, ?::numeric, 'BOB', ?, ?::timestamptz, NULL, 'PUBLICADA', ?)
                """,
                id,
                socioId,
                piezaId,
                precio,
                entregaDias,
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(1),
                stock);
        return id;
    }

    Vista comprarEn(UUID publicacion, UUID sucursal) {
        return cu139.comprar(
                new EntradaCompra(
                        publicacion,
                        billetera,
                        new BigDecimal("120.00"),
                        "BOB",
                        Optional.of(sucursal),
                        Optional.of("evidencia-sintetica")),
                UUID.randomUUID().toString(),
                contextoDe(comprador));
    }

    static UUID sucursal(UUID socioId, String estado) {
        return dslFixtura
                .fetchOne(
                        """
                        INSERT INTO publicidad.sucursal_socio (socio_comercial_id, nombre, direccion, ciudad, latitud, longitud, horario, estado, clave_idempotencia, actualizada_en)
                        VALUES (?, gen_random_uuid()::text, 'Calle de prueba', 'La Paz', -16.5, -68.13, '[]', ?, gen_random_uuid()::text, now()) RETURNING id
                        """,
                        socioId,
                        estado)
                .get(0, UUID.class);
    }
}
