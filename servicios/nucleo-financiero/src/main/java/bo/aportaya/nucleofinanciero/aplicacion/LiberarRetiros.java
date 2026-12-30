package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.RetiroPendiente.Liberacion;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetirosPendientesRepositorio.Firmado;
import bo.aportaya.nucleofinanciero.socios.aplicacion.BanderaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-149 (condiciones 133 y 188) · los retiros de negocio pedidos antes de encender el despacho no salen solos: Tesoreria los
 * libera, de a uno o en lote, con dos personas. Liberar no paga: el despacho los toma despues, con enfriamiento, encaje y freno.
 *
 * <p>Ninguna de las dos puede ser quien pidio el retiro, ni ser o haber sido parte del negocio en los ultimos doce meses. Eso se le
 * pregunta a {@code publicidad} antes de abrir la transaccion que firma (invariante 6); si no contesta, no se firma. El lote es
 * todo o nada, y repetir la misma firma no cambia nada.
 */
@Service
public class LiberarRetiros {

    private static final CodigoError NO_SE_PUEDE = CodigoError.de(11, 23);
    private static final CodigoError OTRA_PERSONA = CodigoError.de(11, 24);

    /** Para todas las preguntas de una firma juntas: la mitad de lo que dura un pedido. */
    private static final Duration PREGUNTAR = Duration.ofSeconds(10);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final RetirosPendientesRepositorio retiros;
    private final BanderaDeRetirosDeSocio negocios;
    private final VinculosDelNegocio vinculos;
    private final Outbox outbox;

    public LiberarRetiros(
            Datos datos,
            PlatformTransactionManager transacciones,
            RetirosPendientesRepositorio retiros,
            BanderaDeRetirosDeSocio negocios,
            VinculosDelNegocio vinculos,
            Outbox outbox) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.retiros = retiros;
        this.negocios = negocios;
        this.vinculos = vinculos;
        this.outbox = outbox;
    }

    /**
     * La primera firma.
     *
     * @param sinParte declara no tener parte en esos negocios. {@code publicidad} no conoce a todos los que la tienen: la
     *     declaracion cubre lo que ella no sabe, y queda registrada con la firma.
     * @return cuantos quedaron propuestos ahora; los que ya lo estaban no cuentan.
     */
    public int proponer(List<UUID> ordenes, boolean sinParte, ContextoSesion ctx) {
        exigirDeclaracion(sinParte);
        exigirAjena(ctx.usuarioId(), leer(ordenes, ctx), new QuienTieneParte(vinculos, PREGUNTAR));
        return bloqueados(ordenes, ctx, (dsl, filas) -> {
            int nuevos = 0;
            for (Firmado f : filas) {
                exigirQueNoLoPidio(f, ctx);
                if (!f.retiro().liberacionPropuesta()
                        && retiros.proponer(dsl, f.retiro().ordenId(), ctx.usuarioId()) == 1) {
                    anotar(dsl, f, "PROPUESTA", ctx.usuarioId(), ctx);
                    nuevos++;
                }
            }
            return nuevos;
        });
    }

    /**
     * La segunda, de otra persona. Quien propuso se comprueba otra vez: pudo sumarse al negocio despues de firmar.
     *
     * @return cuantos quedaron liberados ahora.
     */
    public int autorizar(List<UUID> ordenes, boolean sinParte, ContextoSesion ctx) {
        exigirDeclaracion(sinParte);
        var antes = leer(ordenes, ctx);
        var parte = new QuienTieneParte(vinculos, PREGUNTAR);
        exigirAjena(ctx.usuarioId(), antes, parte);
        exigirQueQuienPropusoSigaAjena(antes, parte, ctx);
        Map<UUID, Optional<UUID>> comprobadas = new HashMap<>();
        antes.forEach(f -> comprobadas.put(f.retiro().ordenId(), f.propuestaPor()));
        return bloqueados(ordenes, ctx, (dsl, filas) -> {
            int nuevos = 0;
            for (Firmado f : filas) {
                UUID primera = f.propuestaPor()
                        .orElseThrow(() ->
                                new ErrorDeNegocio(NO_SE_PUEDE, "Falta que otra persona proponga la liberacion."));
                if (!f.propuestaPor().equals(comprobadas.get(f.retiro().ordenId()))) {
                    throw new ErrorDeNegocio(NO_SE_PUEDE, "La propuesta cambio recien. Actualiza la lista.");
                }
                if (primera.equals(ctx.usuarioId())) {
                    throw new ErrorDeNegocio(OTRA_PERSONA, "La segunda firma tiene que ser de otra persona.");
                }
                exigirQueNoLoPidio(f, ctx);
                if (!f.retiro().liberado() && retiros.liberar(dsl, f.retiro().ordenId(), ctx.usuarioId()) == 1) {
                    anotar(dsl, f, "LIBERACION", ctx.usuarioId(), ctx);
                    nuevos++;
                }
            }
            return nuevos;
        });
    }

    /**
     * Dentro de la transaccion que pone la orden en camino: la que espera firmas no sale, la llame quien la llame. La lista del
     * despacho ya no la trae; esto cubre cualquier otro camino.
     */
    void exigirLiberado(DSLContext dsl, UUID orden) {
        boolean espera = Datos.comoSistema(dsl, () -> retiros.bloquear(dsl, List.of(orden))).stream()
                .map(f -> f.retiro().liberacion(negocios.salenDesde()))
                .anyMatch(l -> l == Liberacion.FALTA_PROPONER || l == Liberacion.PROPUESTA);
        if (espera) {
            throw new ErrorDeNegocio(NO_SE_PUEDE, "Este retiro espera que Tesoreria lo libere.");
        }
    }

    private static void exigirAjena(UUID persona, List<Firmado> filas, QuienTieneParte parte) {
        filas.stream().flatMap(f -> f.negocio().stream()).distinct().forEach(negocio -> {
            if (parte.en(negocio, persona)) {
                throw new ErrorDeNegocio(
                        OTRA_PERSONA,
                        "Tenes o tuviste parte en uno de esos negocios: lo tiene que firmar otra persona.");
            }
        });
    }

    /** Si ya no lo es, su propuesta se retira y hay que hacerla de nuevo; si no, el retiro quedaria trabado. */
    private void exigirQueQuienPropusoSigaAjena(List<Firmado> filas, QuienTieneParte parte, ContextoSesion ctx) {
        var conParte = filas.stream()
                .filter(f -> !f.retiro().liberado() && f.negocio().isPresent())
                .filter(f -> f.propuestaPor()
                        // Si a quien propuso le falta declarar (vencio o cambio el representante), su firma tampoco
                        // sigue.
                        .filter(quien -> parte.estado(f.negocio().get(), quien) != VinculosDelNegocio.Vinculo.AJENA)
                        .isPresent())
                .toList();
        if (conParte.isEmpty()) {
            return;
        }
        transaccion.executeWithoutResult(t -> datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> {
                    conParte.forEach(f -> retirar(dsl, f, ctx));
                    return null;
                })));
        throw new ErrorDeNegocio(
                NO_SE_PUEDE,
                "Quien propuso alguno de esos retiros tiene parte en el negocio: la propuesta se retiro y hay que hacerla de nuevo.");
    }

    /** Deja dicho que la primera firma se borro y por que: si no, el rastro terminaria en una propuesta que la orden ya no tiene. */
    private void retirar(DSLContext dsl, Firmado f, ContextoSesion ctx) {
        UUID propuso = f.propuestaPor().orElseThrow();
        if (retiros.retirarPropuesta(dsl, f.retiro().ordenId(), propuso) == 1) {
            anotarRetiro(dsl, f, propuso, ctx);
        }
    }

    private static void exigirDeclaracion(boolean sinParte) {
        if (!sinParte) {
            throw new ErrorDeNegocio(OTRA_PERSONA, "Para firmar hay que declarar que no tenes parte en esos negocios.");
        }
    }

    /** La firma y su declaracion, en la misma transaccion. Sin importe ni negocio: la orden los identifica. */
    private void anotar(DSLContext dsl, Firmado f, String firma, UUID persona, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.liberacion_firmada",
                        "orden_retiro",
                        f.retiro().ordenId(),
                        Map.of("firma", firma, "firmadaPor", persona.toString(), "declaraSinParte", "true"),
                        UUID.fromString(ctx.traza().id())));
    }

    /** La que deja de valer: de quien era y quien estaba firmando cuando se vio. No declara nada: dice lo contrario. */
    private void anotarRetiro(DSLContext dsl, Firmado f, UUID propuso, ContextoSesion ctx) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "nucleo_financiero.liberacion_firmada",
                        "orden_retiro",
                        f.retiro().ordenId(),
                        Map.of(
                                "firma",
                                "RETIRADA_POR_TENER_PARTE",
                                "firmadaPor",
                                propuso.toString(),
                                "retiradaAlFirmar",
                                ctx.usuarioId().toString(),
                                "declaraSinParte",
                                "false"),
                        UUID.fromString(ctx.traza().id())));
    }

    private static void exigirQueNoLoPidio(Firmado f, ContextoSesion ctx) {
        if (f.pedidoPor().filter(ctx.usuarioId()::equals).isPresent()) {
            throw new ErrorDeNegocio(OTRA_PERSONA, "Quien pidio el retiro no puede firmar su liberacion.");
        }
    }

    private List<Firmado> leer(List<UUID> ordenes, ContextoSesion ctx) {
        return bloqueados(ordenes, ctx, (dsl, filas) -> filas);
    }

    private <T> T bloqueados(List<UUID> ordenes, ContextoSesion ctx, BiFunction<DSLContext, List<Firmado>, T> hacer) {
        return transaccion.execute(t -> datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(
                        dsl, () -> hacer.apply(dsl, esperando(retiros.bloquear(dsl, ordenes), ordenes)))));
    }

    private List<Firmado> esperando(List<Firmado> filas, List<UUID> pedidas) {
        boolean todas = filas.size() == pedidas.stream().distinct().count()
                && filas.stream()
                        .allMatch(f -> f.retiro().liberacion(negocios.salenDesde()) != Liberacion.NO_HACE_FALTA);
        if (!todas) {
            throw new ErrorDeNegocio(
                    NO_SE_PUEDE,
                    "Alguno de esos retiros no espera una liberacion. Actualiza la lista y volve a elegirlos.");
        }
        return filas;
    }
}
