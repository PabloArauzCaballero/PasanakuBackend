package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.CotizacionManual;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.infraestructura.CotizacionManualRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Condicion 102 · la cotizacion del dolar de un dia en que falta la oficial: una persona de Tesoreria la pide con su fuente y
 * OTRA la autoriza (R-TAR-28). Al autorizarla queda en el catalogo con fuente {@code MANUAL}, en la misma transaccion.
 *
 * <p>Sirve para medir operaciones en bolivianos (CU-41, CU-42). Para cobrar comisiones se sigue usando solo la oficial
 * ({@link ConversionConTipoDeCambioOficial}). Si la oficial llega despues, entra igual y es la que rige.
 */
@Service
public class CargarCotizacionManual {

    static final String FUENTE = "MANUAL";
    private static final CodigoError REINTENTO_DISTINTO = CodigoError.de(30, 7);
    private static final CodigoError YA_HAY_OFICIAL = CodigoError.de(30, 8);
    private static final CodigoError FECHA_NO_ADMITIDA = CodigoError.de(30, 9);
    private static final CodigoError MISMA_PERSONA = CodigoError.de(30, 10);
    private static final CodigoError NO_RESOLUBLE = CodigoError.de(30, 11);
    private static final CodigoError YA_HAY_UN_PEDIDO = CodigoError.de(30, 12);
    private static final int ULTIMAS = 50;

    public record Pedido(LocalDate fecha, BigDecimal bolivianosPorDolar, String fuenteNombre, String fuenteUrl) {}

    public record Panorama(
            Optional<TipoDeCambioOficial> oficial, int vigenciaEnDias, List<CotizacionManual> cargadas) {}

    private final Datos datos;
    private final CotizacionManualRepositorio manuales;
    private final TipoDeCambioRepositorio catalogo;
    private final Reloj reloj;
    private final int vigenciaEnDias;

    public CargarCotizacionManual(
            Datos datos,
            CotizacionManualRepositorio manuales,
            TipoDeCambioRepositorio catalogo,
            Reloj reloj,
            @Value("${aportaya.tarifas.tipo-cambio.antiguedad-maxima-dias}") int vigenciaEnDias) {
        this.datos = datos;
        this.manuales = manuales;
        this.catalogo = catalogo;
        this.reloj = reloj;
        this.vigenciaEnDias = vigenciaEnDias;
    }

    @Transactional(readOnly = true)
    public Panorama panorama(ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> new Panorama(ultimaOficial(dsl, reloj.hoy()), vigenciaEnDias, manuales.ultimas(dsl, ULTIMAS)));
    }

    @Transactional
    public CotizacionManual solicitar(Pedido pedido, UUID clave, ContextoSesion ctx) {
        var nueva = new CotizacionManual(
                UUID.randomUUID(),
                pedido.fecha(),
                pedido.bolivianosPorDolar(),
                pedido.fuenteNombre().strip(),
                pedido.fuenteUrl(),
                CotizacionManual.PEDIDA,
                ctx.usuarioId(),
                ahora(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
        return datos.conContexto(ctx, dsl -> {
            var repetida = manuales.porClave(dsl, clave);
            if (repetida.isPresent()) {
                return laMisma(repetida.get(), nueva);
            }
            LocalDate hoy = reloj.hoy();
            if (nueva.fecha().isAfter(hoy) || nueva.fecha().isBefore(hoy.minusDays(vigenciaEnDias))) {
                throw new ErrorDeNegocio(
                        FECHA_NO_ADMITIDA,
                        "Solo se carga la cotizacion de hoy o de los ultimos " + vigenciaEnDias + " dias.");
            }
            exigirSinOficial(dsl, nueva.fecha());
            if (manuales.agregar(dsl, nueva, clave)) {
                return nueva;
            }
            // Entre la lectura y la escritura entro otro: el mismo pedido repetido, o el de otra persona para ese dia.
            return manuales.porClave(dsl, clave)
                    .map(otra -> laMisma(otra, nueva))
                    .orElseThrow(() -> new ErrorDeNegocio(
                            YA_HAY_UN_PEDIDO, "Ese dia ya tiene una cotizacion pedida o autorizada."));
        });
    }

    @Transactional
    public CotizacionManual autorizar(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var pedida = paraResolver(dsl, id, CotizacionManual.AUTORIZADA, ctx);
            if (!CotizacionManual.PEDIDA.equals(pedida.estado())) {
                return pedida;
            }
            exigirSinOficial(dsl, pedida.fecha());
            var resuelta = resolver(dsl, id, CotizacionManual.AUTORIZADA, null, ctx);
            var guardado = catalogo.registrar(
                    dsl,
                    new TipoDeCambioOficial(
                            Moneda.USD, Moneda.BOB, pedida.bolivianosPorDolar(), pedida.fecha(), FUENTE),
                    pedida.fuenteUrl(),
                    ahora());
            if (guardado == Guardado.DIVERGE) {
                throw new ErrorDeNegocio(YA_HAY_UN_PEDIDO, "Ese dia ya tiene otra cotizacion cargada a mano.");
            }
            return resuelta;
        });
    }

    @Transactional
    public CotizacionManual rechazar(UUID id, String motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var pedida = paraResolver(dsl, id, CotizacionManual.RECHAZADA, ctx);
            return CotizacionManual.PEDIDA.equals(pedida.estado())
                    ? resolver(dsl, id, CotizacionManual.RECHAZADA, motivo.strip(), ctx)
                    : pedida;
        });
    }

    /** Quien la pidio, para que la capa web lo compare con quien resuelve ({@code CuatroOjos}). */
    @Transactional(readOnly = true)
    public UUID pedidaPor(UUID id, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> manuales.ver(dsl, id)
                .orElseThrow(CargarCotizacionManual::noResoluble)
                .pedidaPor());
    }

    /** La pedida, o la ya resuelta si es la misma persona repitiendo lo mismo. */
    private CotizacionManual paraResolver(DSLContext dsl, UUID id, String como, ContextoSesion ctx) {
        var c = manuales.ver(dsl, id).orElseThrow(CargarCotizacionManual::noResoluble);
        if (c.laResolvio(ctx.usuarioId(), como)) {
            return c;
        }
        if (!CotizacionManual.PEDIDA.equals(c.estado())) {
            throw noResoluble();
        }
        if (ctx.esSistema() || c.laPidio(ctx.usuarioId())) {
            throw new ErrorDeNegocio(MISMA_PERSONA, "La cotizacion la resuelve otra persona que quien la pidio.");
        }
        return c;
    }

    private CotizacionManual resolver(DSLContext dsl, UUID id, String como, String motivo, ContextoSesion ctx) {
        if (!manuales.resolver(dsl, id, como, ctx.usuarioId(), motivo, ahora())) {
            throw noResoluble();
        }
        return manuales.ver(dsl, id).orElseThrow();
    }

    private void exigirSinOficial(DSLContext dsl, LocalDate dia) {
        if (ultimaOficial(dsl, dia).filter(o -> o.fecha().equals(dia)).isPresent()) {
            throw new ErrorDeNegocio(YA_HAY_OFICIAL, "Ese dia ya tiene la cotizacion oficial: no hace falta cargarla.");
        }
    }

    private Optional<TipoDeCambioOficial> ultimaOficial(DSLContext dsl, LocalDate hasta) {
        return catalogo.ultimo(dsl, Moneda.USD, Moneda.BOB, hasta, CargarTipoDeCambioOficial.FUENTE);
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }

    private static CotizacionManual laMisma(CotizacionManual previa, CotizacionManual nueva) {
        if (!previa.esElMismoPedido(nueva)) {
            throw new ErrorDeNegocio(REINTENTO_DISTINTO, "Esa clave ya identifica otro pedido.");
        }
        return previa;
    }

    private static ErrorDeNegocio noResoluble() {
        return new ErrorDeNegocio(NO_RESOLUBLE, "Ese pedido no existe o ya lo resolvio otra persona.");
    }
}
