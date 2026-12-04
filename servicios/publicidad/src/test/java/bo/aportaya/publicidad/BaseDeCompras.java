package bo.aportaya.publicidad;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.EntradaCompra;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado.Vista;
import bo.aportaya.publicidad.consumo.ConsumidorDeLiberacionesKafka;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;

/**
 * Armado comun de las pruebas de CU-139 (CORR-C H5) contra PostgreSQL real. {@code nucleo-financiero} es el DOBLE
 * DECLARADO {@link DobleDeNucleo} del contrato {@code BilleteraDeCompras} (regla 65). Datos SINTETICOS.
 */
abstract class BaseDeCompras extends BaseDePublicidad {

    DobleDeNucleo nucleo;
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
                transaccion.getTransactionManager(),
                Reloj.delSistema(),
                7);
        consumidor = new ConsumidorDeLiberacionesKafka(datos, cu139, transaccion.getTransactionManager());
        socio = fixtura.socio("ACTIVO");
        UUID pieza = fixtura.piezaAprobada(anuncianteDe(socio));
        oferta = publicacion(socio, pieza, "120.00", 3, null);
        comprador = fixtura.usuario();
        representante = fixtura.usuario();
        dslFixtura.execute(
                "INSERT INTO publicidad.representante_socio_comercial"
                        + " (id, socio_comercial_id, usuario_id, estado, registrado_por, creado_en)"
                        + " VALUES (gen_random_uuid(), ?, ?, 'ACTIVO', ?, now())",
                socio,
                representante,
                representante);
        billetera = UUID.randomUUID();
    }

    // ------------------------------------------------------------------ apoyo

    Vista comprar(String clave, UUID publicacion, String monto) {
        return cu139.comprar(
                new EntradaCompra(publicacion, billetera, new BigDecimal(monto), "BOB"), clave, contextoDe(comprador));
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

    String estadoPorClave(String clave) {
        return dslFixtura
                .fetchOne("SELECT estado FROM publicidad.compra_a_aliado WHERE clave_idempotencia = ?", clave)
                .get(0, String.class);
    }

    UUID anuncianteDe(UUID socioId) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                "INSERT INTO publicidad.anunciante (id, tipo, socio_comercial_id, razon_social_facturacion, estado,"
                        + " creado_en) VALUES (?, 'SOCIO_COMERCIAL', ?, 'Aliado de prueba', 'ACTIVO', now())",
                id,
                socioId);
        return id;
    }

    UUID publicacion(UUID socioId, UUID piezaId, String precio, int entregaDias, Integer stock) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                "INSERT INTO publicidad.publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, precio, moneda,"
                        + " entrega_estimada_dias, vigente_desde, vigente_hasta, estado, stock_total)"
                        + " VALUES (?, ?, ?, ?::numeric, 'BOB', ?, ?::timestamptz, NULL, 'PUBLICADA', ?)",
                id,
                socioId,
                piezaId,
                precio,
                entregaDias,
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(1),
                stock);
        return id;
    }
}
