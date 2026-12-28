package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.DescripcionDeMovimiento;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio.Recorte;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta reciente, de solo lectura, del libro visible para el titular autenticado. */
@Service
public class ConsultarMovimientosBilletera {

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final MovimientoBilleteraRepositorio movimientos;
    private final ExtractoRepositorio extractos;
    private final Reloj reloj;
    private final int topeDeMovimientos;

    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");

    public ConsultarMovimientosBilletera(
            Datos datos,
            CuentaBilleteraRepositorio cuentas,
            MovimientoBilleteraRepositorio movimientos,
            ExtractoRepositorio extractos,
            Reloj reloj,
            @Value("${aportaya.billetera.tope-de-movimientos}") int topeDeMovimientos) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.extractos = extractos;
        this.reloj = reloj;
        this.topeDeMovimientos = topeDeMovimientos;
    }

    public Salida ejecutar(UUID cuentaId, Integer limite, ContextoSesion ctx) {
        return ejecutar(cuentaId, limite, ctx, false);
    }

    /** D2: los movimientos de una cuenta ajena exigen {@code BILLETERA_VER_TERCEROS} en el token. */
    @Transactional
    public Salida ejecutar(UUID cuentaId, Integer limite, ContextoSesion ctx, boolean tienePermisoDelegado) {
        return ejecutar(cuentaId, limite, ctx, tienePermisoDelegado, null);
    }

    /**
     * D9 (regla 90.2.7): leer los movimientos de OTRA persona deja rastro de lectura en la misma transaccion; sin
     * origen de la peticion no se lee. Ya no es {@code readOnly}: la lectura ajena inserta el rastro.
     */
    @Transactional
    public Salida ejecutar(
            UUID cuentaId, Integer limite, ContextoSesion ctx, boolean tienePermisoDelegado, String ipOrigen) {
        return ejecutar(cuentaId, limite, Periodo.TODO, ctx, tienePermisoDelegado, ipOrigen);
    }

    /** Con periodo: los dias son de Bolivia e incluyen los dos extremos; {@code antesDe} es la pagina siguiente. */
    @Transactional
    public Salida ejecutar(
            UUID cuentaId,
            Integer limite,
            Periodo periodo,
            ContextoSesion ctx,
            boolean tienePermisoDelegado,
            String ipOrigen) {
        int cantidad = limite == null ? 5 : limite;
        if (cantidad < 1 || cantidad > topeDeMovimientos) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 2), "El límite debe estar entre 1 y " + topeDeMovimientos + ".");
        }

        if (periodo.desde() != null
                && periodo.hasta() != null
                && periodo.desde().isAfter(periodo.hasta())) {
            throw new ErrorDeNegocio(CodigoError.de(13, 2), "El período empieza después de terminar.");
        }
        var recorte = new Recorte(
                inicioDe(periodo.desde()),
                inicioDe(periodo.hasta() == null ? null : periodo.hasta().plusDays(1)),
                periodo.antesDe());

        return datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.ver(dsl, cuentaId)
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(13, 1), "Esa cuenta no existe."));
            if (cuenta.usuarioId() != null && !cuenta.usuarioId().equals(ctx.usuarioId()) && !tienePermisoDelegado) {
                throw new ErrorDeNegocio(CodigoError.de(13, 1), "Esa cuenta no existe.");
            }
            if (cuenta.usuarioId() != null && !cuenta.usuarioId().equals(ctx.usuarioId())) {
                extractos.registrarLecturaAjena(
                        dsl,
                        ctx.usuarioId(),
                        cuenta.usuarioId(),
                        ipOrigen,
                        reloj.ahora().atOffset(ZoneOffset.UTC),
                        "CU-13: movimientos de otra persona (BILLETERA_VER_TERCEROS)");
            }
            // Se lee uno de mas para saber si hay pagina siguiente sin contar todo.
            var filas = movimientos.recientes(dsl, cuenta.id(), cuenta.moneda(), cantidad + 1, recorte);
            var pagina = filas.subList(0, Math.min(cantidad, filas.size()));
            var tipos = movimientos.tiposDe(
                    dsl, pagina.stream().map(m -> m.id()).toList());
            return new Salida(
                    cuenta.id(),
                    pagina.stream()
                            .map(m -> new Movimiento(
                                    m.id(),
                                    m.sentido(),
                                    m.monto(),
                                    m.saldoDisponiblePosterior(),
                                    m.saldoRetenidoPosterior(),
                                    m.glosa(),
                                    DescripcionDeMovimiento.de(
                                            tipos.getOrDefault(m.id(), ""), "CREDITO".equals(m.sentido()), m.glosa()),
                                    m.registradoEn()))
                            .toList(),
                    filas.size() > cantidad
                            ? Optional.of(pagina.get(pagina.size() - 1).id())
                            : Optional.empty());
        });
    }

    private static OffsetDateTime inicioDe(LocalDate dia) {
        return dia == null ? null : dia.atStartOfDay(LA_PAZ).toOffsetDateTime();
    }

    public record Periodo(LocalDate desde, LocalDate hasta, UUID antesDe) {
        public static final Periodo TODO = new Periodo(null, null, null);
    }

    public record Salida(UUID cuentaId, List<Movimiento> movimientos, Optional<UUID> siguiente) {}

    /** Una linea del libro, en terminos del caso de uso: la web no lee el registro del repositorio. */
    public record Movimiento(
            UUID id,
            String sentido,
            Dinero monto,
            Dinero saldoDisponiblePosterior,
            Dinero saldoRetenidoPosterior,
            String glosa,
            String descripcion,
            OffsetDateTime registradoEn) {}
}
