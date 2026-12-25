package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.TopesDeCompraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-211 · Desde que importe una compra lleva dos aprobaciones (R-CTB-56). Lo propone una persona y lo confirma otra; rige
 * desde su fecha y no cambia lo que ya se aprobo. Por ahora las compras son solo en bolivianos (R-CTB-12).
 */
@Service
public class CU211FijarTopeDeCompra {

    private static final String MONEDA = "BOB";

    private final Datos datos;
    private final TopesDeCompraRepositorio topes;
    private final Reloj reloj;

    public CU211FijarTopeDeCompra(Datos datos, TopesDeCompraRepositorio topes, Reloj reloj) {
        this.datos = datos;
        this.topes = topes;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Topes consultar(ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> new Topes(
                        topes.vigente(dsl, MONEDA),
                        MONEDA,
                        topes.ultimos(dsl, ctx.usuarioId(), MONEDA).stream()
                                .map(CU211FijarTopeDeCompra::tope)
                                .toList()));
    }

    /** @param cancelaA el programado que quien propone vio y acepta cancelar; tiene que ser el que hay */
    @Transactional
    public UUID proponer(
            BigDecimal monto, LocalDate desde, String motivo, Optional<UUID> cancelaA, ContextoSesion ctx) {
        if (monto.signum() <= 0 || monto.stripTrailingZeros().scale() > 2 || motivo.isBlank()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(211, 1), "El tope es mayor que cero, con hasta dos decimales, y dice su motivo.");
        }
        if (desde.isBefore(reloj.hoy())) {
            throw haciaAtras();
        }
        return conRechazos(() -> datos.conContexto(
                ctx,
                dsl -> topes.proponer(
                        dsl,
                        monto,
                        MONEDA,
                        desde,
                        motivo.strip(),
                        cancelaA,
                        ctx.usuarioId(),
                        reloj.ahora().atOffset(ZoneOffset.UTC))));
    }

    @Transactional
    public void resolver(UUID topeId, boolean confirmar, ContextoSesion ctx) {
        boolean respondido = conRechazos(() -> datos.conContexto(
                ctx,
                dsl -> topes.resolver(
                        dsl,
                        topeId,
                        confirmar ? "CONFIRMADO" : "DESCARTADO",
                        ctx.usuarioId(),
                        reloj.ahora().atOffset(ZoneOffset.UTC))));
        if (!respondido) {
            throw nadaQueResolver();
        }
    }

    private static Tope tope(TopesDeCompraRepositorio.Tope t) {
        return new Tope(
                t.id(),
                t.monto(),
                t.vigenteDesde(),
                t.estado(),
                t.motivo(),
                t.propuestoEn(),
                t.propuestoPorLaSesion(),
                t.cancelaA());
    }

    /** Las reglas se escriben una vez, en la base; aca se dicen con palabras. */
    private static <T> T conRechazos(Supplier<T> accion) {
        try {
            return accion.get();
        } catch (org.jooq.exception.DataAccessException | org.springframework.dao.DataAccessException e) {
            String texto = String.valueOf(e.getMessage());
            if (texto.contains("R-CTB-56/MISMA_PERSONA")) {
                throw new ErrorDeNegocio(CodigoError.de(211, 3), "Lo confirma otra persona que quien lo propuso.");
            }
            if (texto.contains("R-CTB-56/YA_PROPUESTO")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(211, 2),
                        "Ya hay un cambio del tope esperando respuesta: primero se responde ese.");
            }
            if (texto.contains("R-CTB-56/CAMBIO_LO_PROGRAMADO")) {
                throw new ErrorDeNegocio(
                        CodigoError.de(211, 5),
                        "El tope programado cambio desde que se propuso: hay que mirarlo de nuevo.");
            }
            if (texto.contains("R-CTB-56/HACIA_ATRAS")) {
                throw haciaAtras();
            }
            if (texto.contains("R-CTB-56/NADA_QUE_RESOLVER")) {
                throw nadaQueResolver();
            }
            throw e;
        }
    }

    private static ErrorDeNegocio haciaAtras() {
        return new ErrorDeNegocio(CodigoError.de(211, 1), "Un tope rige desde hoy o despues, nunca hacia atras.");
    }

    private static ErrorDeNegocio nadaQueResolver() {
        return new ErrorDeNegocio(CodigoError.de(211, 4), "Ese cambio no existe o ya se respondio.");
    }

    /**
     * @param estado PROVISORIO, PENDIENTE, PROGRAMADO, CONFIRMADO, CANCELADO o DESCARTADO
     * @param cancelaA el programado que cancela, o cancelo, al confirmarse
     */
    public record Tope(
            UUID id,
            BigDecimal monto,
            LocalDate vigenteDesde,
            String estado,
            String motivo,
            OffsetDateTime propuestoEn,
            boolean propuestoPorLaSesion,
            Optional<UUID> cancelaA) {}

    /** @param vigente vacio si no hay tope: entonces ninguna compra pide otra firma */
    public record Topes(Optional<BigDecimal> vigente, String moneda, List<Tope> ultimos) {}
}
