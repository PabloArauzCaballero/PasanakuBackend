package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.ComprobanteQr;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.EntradaPagoQr;
import bo.aportaya.nucleofinanciero.aplicacion.QrInterno.QrLeido;
import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios;
import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios.Habilitado;
import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios.NoHabilitado;
import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios.NoVerificable;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * CU-12 · leer y pagar un QR interno, cobre una persona o un negocio. Reparte: entre personas es la transferencia de siempre
 * ({@link QrInterno}); a un negocio, {@link PagarANegocioPorQr}.
 *
 * <p>No abre transaccion: si el que cobra es un negocio le pregunta a {@code publicidad} si sigue ACTIVO, en cada lectura y
 * en cada pago (invariante 6).
 */
@Service
public class CobroPorQr {

    private static final Logger BITACORA = LoggerFactory.getLogger(CobroPorQr.class);

    private final QrInterno internos;
    private final PagarAPersonaPorQr personas;
    private final PagarANegocioPorQr negocios;
    private final DirectorioDeNegocios directorio;
    private final AutorizacionDePago autorizacion;

    public CobroPorQr(
            QrInterno internos,
            PagarAPersonaPorQr personas,
            PagarANegocioPorQr negocios,
            DirectorioDeNegocios directorio,
            AutorizacionDePago autorizacion) {
        this.internos = internos;
        this.personas = personas;
        this.negocios = negocios;
        this.directorio = directorio;
        this.autorizacion = autorizacion;
    }

    public Lectura leer(String contenido, ContextoSesion ctx) {
        QrLeido qr = internos.leer(contenido, ctx);
        return new Lectura(qr, qr.negocioId().map(id -> new Negocio(id, exigirHabilitado(id))));
    }

    /**
     * Varios toques mandan la misma clave a la vez. El que se cruza con otro que ya pago encuentra el QR usado, el codigo gastado o
     * el saldo descontado: antes de contestar ese rechazo se mira si esta clave ya tiene su pago, y se devuelve.
     */
    public Pago pagar(EntradaPagoQr entrada, ContextoSesion ctx) {
        Optional<UUID> negocio = internos.negocioQueCobra(entrada.contenido(), ctx);
        var hecho = yaPagado(entrada, negocio, ctx);
        if (hecho.isPresent()) {
            return hecho.get();
        }
        try {
            return cobrar(entrada, negocio, ctx);
        } catch (ErrorDeNegocio rechazo) {
            return yaPagado(entrada, negocio, ctx).orElseThrow(() -> rechazo);
        }
    }

    private Pago cobrar(EntradaPagoQr entrada, Optional<UUID> negocio, ContextoSesion ctx) {
        var permiso = confirmado(entrada, ctx);
        if (negocio.isEmpty()) {
            return new Pago(personas.pagar(entrada, permiso, ctx), Optional.empty());
        }
        String nombre = exigirHabilitado(negocio.get());
        return new Pago(negocios.pagar(entrada, permiso, ctx), Optional.of(new Negocio(negocio.get(), nombre)));
    }

    /** Ya se pago: el comprobante no depende de que el negocio siga activo ni de que publicidad conteste hoy. */
    private Optional<Pago> yaPagado(EntradaPagoQr entrada, Optional<UUID> negocio, ContextoSesion ctx) {
        if (negocio.isEmpty()) {
            return personas.previo(entrada, ctx).map(c -> new Pago(c, Optional.empty()));
        }
        UUID id = negocio.get();
        return negocios.previo(entrada, ctx)
                .map(c -> new Pago(
                        c,
                        directorio.consultar(id) instanceof Habilitado h
                                ? Optional.of(new Negocio(id, h.nombre()))
                                : Optional.empty()));
    }

    /** El segundo factor de este pago, y de ningun otro. Un pago ya hecho no llega aca: se devuelve sin pedirlo. */
    private AutorizacionDePago.Permiso confirmado(EntradaPagoQr entrada, ContextoSesion ctx) {
        return autorizacion.exigir(internos.acto(entrada, ctx), entrada.evidenciaMfa(), ctx);
    }

    private String exigirHabilitado(UUID socioId) {
        return exigirHabilitado(directorio, socioId);
    }

    static String exigirHabilitado(DirectorioDeNegocios directorio, UUID socioId) {
        return switch (directorio.consultar(socioId)) {
            case Habilitado h -> h.nombre();
            case NoHabilitado nh ->
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 13), "Este negocio no puede cobrar en este momento. No se te cobro nada.");
            case NoVerificable nv -> {
                BITACORA.warn("CU-12 negocio no verificable: socio={} causa={}", socioId, nv.causa());
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 12),
                        "No pudimos confirmar el negocio en este momento. Volve a intentar en un momento.");
            }
        };
    }

    public record Negocio(UUID socioId, String nombre) {}

    public record Lectura(QrLeido qr, Optional<Negocio> negocio) {}

    public record Pago(ComprobanteQr comprobante, Optional<Negocio> negocio) {}
}
