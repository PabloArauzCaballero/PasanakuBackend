package bo.aportaya.inversiones;

import bo.aportaya.inversiones.aplicacion.CU122ConsultarOrdenes;
import bo.aportaya.inversiones.aplicacion.CU122ResolverSinRespuesta;
import bo.aportaya.inversiones.aplicacion.CU122ResolverSinRespuesta.Pedido;
import bo.aportaya.inversiones.aplicacion.Suscripcion;
import bo.aportaya.inversiones.aplicacion.VistaOrden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.assertj.core.api.Assertions;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;

/** Una orden de Bs 1.000 que el aliado no contesto, el trabajo que vuelve a preguntar y dos personas de Tesoreria. */
abstract class BaseDeOrdenesSinRespuesta extends BaseDeInversiones {

    protected static final String IP = "192.0.2.10";
    protected static final String MOTIVO = "El aliado respondio por nota escrita";

    protected CU122ConsultarOrdenes reloj;
    protected CU122ResolverSinRespuesta tesoreria;
    protected ContextoSesion pide;
    protected ContextoSesion autoriza;

    @BeforeEach
    void armarElCierre() {
        // Las ordenes abiertas de otras pruebas comparten la base: se dejan sin turno para que el trabajo no las tome.
        dslFixtura.execute("update inversiones.orden_inversion set proxima_consulta = '2999-01-01Z'");
        reloj = consultarCon(true);
        tesoreria = new CU122ResolverSinRespuesta(
                datos,
                tx,
                ordenes,
                catalogo,
                consultas,
                resoluciones,
                desenlace,
                cu122,
                RELOJ,
                Duration.ofHours(24),
                Duration.ofMinutes(1));
        pide = deTesoreria();
        autoriza = deTesoreria();
        conSaldo("5000.00");
    }

    protected CU122ConsultarOrdenes consultarCon(boolean habilitadas) {
        return new CU122ConsultarOrdenes(
                datos,
                tx,
                consultas,
                resoluciones,
                cu122,
                aliado,
                RELOJ,
                new SimpleMeterRegistry(),
                Duration.ofMinutes(1),
                Duration.ofHours(1),
                Duration.ofSeconds(45),
                50,
                habilitadas);
    }

    protected static ContextoSesion deTesoreria() {
        return ContextoSesion.de(
                UUID.randomUUID(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    /** Ordenada con el aliado en ese modo; vuelve a contestar bien despues. */
    protected UUID orden(String producto, AliadoDoble.Modo modo) {
        aliado.modo(modo);
        VistaOrden o = ordenar(producto, "1000.00");
        aliado.modo(AliadoDoble.Modo.CAIDO);
        return o.ordenId();
    }

    protected UUID sinRespuesta() {
        return orden(PRODUCTO_DPF, AliadoDoble.Modo.CAIDO);
    }

    protected static void pasan(Duration cuanto) {
        AHORA.set(AHORA.get().plus(cuanto));
    }

    protected Pedido noInvertida(UUID orden) {
        return new Pedido(orden, "NO_INVERTIDA", "NOTA-2026-77", MOTIVO, Optional.empty());
    }

    protected Pedido confirmada(UUID orden, String monto) {
        return new Pedido(
                orden,
                "CONFIRMADA",
                "NOTA-2026-78",
                MOTIVO,
                Optional.of(new Suscripcion(
                        "TX-" + orden,
                        "POS-" + orden,
                        new BigDecimal(monto),
                        LocalDate.of(2026, 10, 12),
                        Optional.of(LocalDate.of(2026, 10, 12)),
                        Optional.of(LocalDate.of(2027, 4, 10)),
                        Optional.empty(),
                        Optional.empty())));
    }

    protected UUID pedir(Pedido p) {
        UUID cierre = tesoreria.solicitar(p, UUID.randomUUID().toString(), pide).id();
        pasan(Duration.ofMinutes(1));
        return cierre;
    }

    protected String estado(UUID orden) {
        return dslFixtura
                .fetchValue("select estado from inversiones.orden_inversion where id = ?", orden)
                .toString();
    }

    protected int inversiones() {
        return contar("select count(*)::int from inversiones.posicion_inversion where usuario_id = ?", usuario);
    }

    /** El rastro de lectura exige personas que existan: se crean las de la lista, sinteticas, y quien la mira. */
    protected CU122ResolverSinRespuesta.Lista listar() {
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado,
                       nivel_kyc, idioma, zona_horaria, fecha_registro)
                SELECT p.id, upper(left(md5(p.id::text), 10)), 'Inversion', 'Prueba',
                       '+591' || translate(left(md5(p.id::text), 11), 'abcdef', '012345'), DATE '1990-01-01', 'ACTIVO', 'BASICO', 'es',
                       'America/La_Paz', now()
                  FROM (SELECT DISTINCT usuario_id AS id FROM inversiones.orden_inversion UNION SELECT ?) p
                ON CONFLICT DO NOTHING
                """,
                pide.usuarioId());
        return tesoreria.listar(200, pide, IP);
    }

    /** disponible/retenido/total de la billetera, segun el libro. */
    protected String saldos() {
        return Stream.of(libro.disponible(cuenta), libro.retenido(cuenta), libro.total(cuenta))
                .map(m -> m.setScale(2).toPlainString())
                .collect(Collectors.joining("/"));
    }

    protected static String codigoDe(ThrowingCallable intento) {
        return Assertions.catchThrowableOfType(ErrorDeNegocio.class, intento)
                .codigo()
                .valor();
    }
}
