package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.tarifas.dominio.CotizacionManual;
import bo.aportaya.tarifas.dominio.CotizacionManual.Correccion;
import bo.aportaya.tarifas.dominio.TipoDeCambioOficial;
import bo.aportaya.tarifas.infraestructura.CotizacionManualRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio;
import bo.aportaya.tarifas.infraestructura.TipoDeCambioRepositorio.Guardado;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
 *
 * <p>Una equivocada no se edita: se corrige con otra, tambien entre dos personas. La anterior queda REEMPLAZADA y
 * {@code cumplimiento} vuelve a medir lo que habia medido con ella.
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
    private static final CodigoError FALTA_EL_MOTIVO = CodigoError.de(30, 13);
    private static final int ULTIMAS = 50;

    public record Pedido(
            LocalDate fecha,
            BigDecimal bolivianosPorDolar,
            String fuenteNombre,
            String fuenteUrl,
            Optional<Correccion> corrige) {}

    public record Panorama(Optional<TipoDeCambioOficial> oficial, int vigenciaEnDias, List<CargadaAMano> cargadas) {}

    /** Con la oficial contra la que se compara, si hay, y si el valor se aparta tanto que autorizarlo exige un motivo. */
    public record CargadaAMano(
            CotizacionManual cotizacion, Optional<BigDecimal> desvioPorciento, boolean exigeMotivo) {}

    private final Datos datos;
    private final CotizacionManualRepositorio manuales;
    private final TipoDeCambioRepositorio catalogo;
    private final Reloj reloj;
    private final int vigenciaEnDias;
    private final BigDecimal desvioMaximo;

    public CargarCotizacionManual(
            Datos datos,
            CotizacionManualRepositorio manuales,
            TipoDeCambioRepositorio catalogo,
            Reloj reloj,
            @Value("${aportaya.tarifas.tipo-cambio.antiguedad-maxima-dias}") int vigenciaEnDias,
            @Value("${aportaya.tarifas.tipo-cambio.manual.desvio-maximo-porciento}") BigDecimal desvioMaximo) {
        if (desvioMaximo.signum() < 0) {
            throw new IllegalStateException("El desvio maximo de una cotizacion manual no puede ser negativo");
        }
        this.desvioMaximo = desvioMaximo;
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
                dsl -> new Panorama(
                        ultimaOficial(dsl, reloj.hoy()),
                        vigenciaEnDias,
                        manuales.ultimas(dsl, ULTIMAS).stream()
                                .map(c -> comparar(dsl, c))
                                .toList()));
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
                Optional.empty(),
                Optional.empty(),
                pedido.corrige(),
                Optional.empty());
        return datos.conContexto(ctx, dsl -> {
            var repetida = manuales.porClave(dsl, clave);
            if (repetida.isPresent()) {
                return laMisma(repetida.get(), nueva);
            }
            if (nueva.corrige().isPresent()) {
                exigirQueCorrijaLaVigente(dsl, nueva);
            } else {
                exigirDiaSinCotizacion(dsl, nueva);
            }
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

    /** Una nueva: un dia reciente y sin oficial. Si ya hay una autorizada, se la corrige; no se carga otra al lado. */
    private void exigirDiaSinCotizacion(DSLContext dsl, CotizacionManual nueva) {
        LocalDate hoy = reloj.hoy();
        if (nueva.fecha().isAfter(hoy) || nueva.fecha().isBefore(hoy.minusDays(vigenciaEnDias))) {
            throw new ErrorDeNegocio(
                    FECHA_NO_ADMITIDA,
                    "Solo se carga la cotizacion de hoy o de los ultimos " + vigenciaEnDias + " dias.");
        }
        exigirSinOficial(dsl, nueva.fecha());
        exigirSinAutorizada(dsl, nueva.fecha());
    }

    private void exigirSinAutorizada(DSLContext dsl, LocalDate dia) {
        if (manuales.autorizadaDe(dsl, dia).isPresent()) {
            throw new ErrorDeNegocio(YA_HAY_UN_PEDIDO, "Ese dia ya tiene una cotizacion autorizada: corregila.");
        }
    }

    /**
     * Una correccion apunta a la autorizada de ese mismo dia. No importa cuantos dias pasaron ni que haya llegado la oficial: lo
     * medido con la equivocada hay que medirlo de nuevo igual.
     */
    private void exigirQueCorrijaLaVigente(DSLContext dsl, CotizacionManual nueva) {
        UUID corregida = nueva.corrige().orElseThrow().cotizacionId();
        if (manuales.autorizadaDe(dsl, nueva.fecha())
                .filter(vigente -> vigente.id().equals(corregida))
                .isEmpty()) {
            throw noResoluble();
        }
    }

    /**
     * @param motivo obligatorio si el valor se aparta de la ultima oficial mas de lo configurado, o si no hay ninguna con que
     *     compararlo (AP-CU30-13). Si viene, se guarda siempre; uno muy corto se rechaza, no se descarta
     */
    @Transactional
    public CotizacionManual autorizar(UUID id, Optional<String> motivo, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            var pedida = paraResolver(dsl, id, CotizacionManual.AUTORIZADA, ctx);
            if (!CotizacionManual.PEDIDA.equals(pedida.estado())) {
                return pedida;
            }
            if (pedida.corrige().isEmpty()) {
                exigirSinOficial(dsl, pedida.fecha());
                exigirSinAutorizada(dsl, pedida.fecha());
            }
            Optional<String> explicado = motivo.map(String::strip).filter(m -> !m.isEmpty());
            if (explicado.filter(m -> m.length() < 10).isPresent()) {
                throw new ErrorDeNegocio(
                        FALTA_EL_MOTIVO, "Ese motivo es muy corto: explicalo con al menos 10 caracteres.");
            }
            if (explicado.isEmpty() && comparar(dsl, pedida).exigeMotivo()) {
                throw new ErrorDeNegocio(
                        FALTA_EL_MOTIVO,
                        "Ese valor se aparta de la ultima oficial, o no hay ninguna: para autorizarlo hay que explicar por que.");
            }
            OffsetDateTime ahora = ahora();
            if (pedida.corrige().isPresent()) {
                if (!manuales.reemplazar(dsl, pedida.corrige().get().cotizacionId(), ahora)) {
                    throw noResoluble();
                }
                catalogo.reemplazar(dsl, pedida.fecha(), FUENTE, ahora);
            }
            var resuelta = resolver(dsl, id, CotizacionManual.AUTORIZADA, explicado.orElse(null), ctx);
            var guardado = catalogo.registrar(
                    dsl,
                    new TipoDeCambioOficial(
                            Moneda.USD, Moneda.BOB, pedida.bolivianosPorDolar(), pedida.fecha(), FUENTE),
                    pedida.fuenteUrl(),
                    ahora);
            if (guardado != Guardado.NUEVA) {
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

    /** La misma cotizacion, con lo que hay que saber para resolverla. */
    @Transactional(readOnly = true)
    public CargadaAMano comparada(CotizacionManual c, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> comparar(dsl, c));
    }

    /** Contra la ultima oficial hasta ese dia; si ese dia no habia ninguna, contra la mas nueva que haya. */
    private CargadaAMano comparar(DSLContext dsl, CotizacionManual c) {
        Optional<BigDecimal> desvio = ultimaOficial(dsl, c.fecha())
                .or(() -> ultimaOficial(dsl, reloj.hoy()))
                .map(oficial -> c.bolivianosPorDolar()
                        .subtract(oficial.tasa())
                        .movePointRight(2)
                        .divide(oficial.tasa(), 2, RoundingMode.HALF_EVEN));
        return new CargadaAMano(
                c, desvio, desvio.map(d -> d.abs().compareTo(desvioMaximo) > 0).orElse(true));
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
