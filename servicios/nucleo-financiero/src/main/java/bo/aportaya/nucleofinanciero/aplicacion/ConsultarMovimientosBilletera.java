package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.DescripcionDeMovimiento;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
        int cantidad = limite == null ? 5 : limite;
        if (cantidad < 1 || cantidad > topeDeMovimientos) {
            throw new ErrorDeNegocio(
                    CodigoError.de(13, 2), "El límite debe estar entre 1 y " + topeDeMovimientos + ".");
        }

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
            var recientes = movimientos.recientes(dsl, cuenta.id(), cuenta.moneda(), cantidad);
            var tipos = movimientos.tiposDe(
                    dsl, recientes.stream().map(m -> m.id()).toList());
            return new Salida(
                    cuenta.id(),
                    recientes.stream()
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
                            .toList());
        });
    }

    public record Salida(UUID cuentaId, List<Movimiento> movimientos) {}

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
