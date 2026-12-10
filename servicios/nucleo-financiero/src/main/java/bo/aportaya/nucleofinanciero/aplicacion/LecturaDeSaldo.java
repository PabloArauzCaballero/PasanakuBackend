package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ExtractoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La parte propia de la consulta de saldo: lo que dice el libro, con la hora del corte.
 *
 * <p>Es de solo lectura y aun asi abre transaccion: el contexto de sesion viaja con
 * {@code SET LOCAL} dentro de ella (invariante 3), y sin transaccion la politica de
 * fila no se aplica — la consulta no falla, devuelve las cuentas de todos.
 *
 * <p>Vive aparte de {@link ConsultarSaldo} porque lo que {@code ConsultarSaldo} le pregunta a
 * {@code aportes} es una llamada de red, y esa va FUERA de la transaccion (invariante 6).
 */
@Service
public class LecturaDeSaldo {

    private final Datos datos;
    private final CuentaBilleteraRepositorio cuentas;
    private final ExtractoRepositorio extractos;
    private final Reloj reloj;

    public LecturaDeSaldo(Datos datos, CuentaBilleteraRepositorio cuentas, ExtractoRepositorio extractos, Reloj reloj) {
        this.datos = datos;
        this.cuentas = cuentas;
        this.extractos = extractos;
        this.reloj = reloj;
    }

    /** Sin permiso delegado: solo la cuenta propia (o la que la politica de fila deje ver sin titular persona). */
    public ConsultarSaldo.Salida ejecutar(UUID cuentaId, ContextoSesion ctx) {
        return ejecutar(cuentaId, ctx, false);
    }

    /**
     * D2 (Pablo, 2026-12-08): la billetera de OTRA persona exige {@code BILLETERA_VER_TERCEROS} en el token
     * ({@code tienePermisoDelegado}). Sin el, la cuenta ajena responde igual que una inexistente (AP-CU13-01): no
     * revela de quien es.
     */
    @Transactional
    public ConsultarSaldo.Salida ejecutar(UUID cuentaId, ContextoSesion ctx, boolean tienePermisoDelegado) {
        return ejecutar(cuentaId, ctx, tienePermisoDelegado, null);
    }

    /**
     * D9 (regla 90.2.7): leer el saldo de OTRA persona deja rastro de lectura, escrito aca en el servidor y en la misma
     * transaccion: si el rastro no se escribe (sin origen de la peticion), no se devuelve el saldo. Por eso ya no es
     * {@code readOnly}: la lectura ajena inserta en {@code registro_acceso_datos}. El rastro dice quien, de quien y
     * desde donde; nunca el importe.
     */
    @Transactional
    public ConsultarSaldo.Salida ejecutar(
            UUID cuentaId, ContextoSesion ctx, boolean tienePermisoDelegado, String ipOrigen) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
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
                        ahora,
                        "CU-13: saldo de otra persona (BILLETERA_VER_TERCEROS)");
            }
            return new ConsultarSaldo.Salida(
                    cuenta.id(), cuenta.disponible(), cuenta.retenido(), ahora, cuenta.usuarioId(), null);
        });
    }
}
