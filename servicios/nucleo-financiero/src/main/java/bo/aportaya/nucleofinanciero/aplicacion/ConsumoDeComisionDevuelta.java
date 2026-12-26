package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.AsientoDelOrigen;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.MovimientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regla 91.6.4 · El contra-asiento de una comision DEVUELTA ({@code tarifas.comision_devuelta}, CU-33).
 *
 * <p>El devengo ya esta en el mayor: {@code tarifas.comision_devengada} lo asento con origen {@code COMISION} y
 * {@code origenId = devengoId} (D 1.2.01 por cobrar / H 4.1.01 ingreso / H 2.2.01 impuesto). Devolver no edita ese asiento
 * (append-only, regla 91.1.3): se escribe su inverso, en la moneda del devengo, con el MISMO origen.
 *
 * <ul>
 *   <li><b>Devolucion de todo el devengo, sin devoluciones previas</b>: es la reversa exacta, con CU-24 ({@code
 *       reversar}), que enlaza {@code asiento_reversa_id}.
 *   <li><b>Devolucion parcial</b>: el inverso PROPORCIONAL de cada linea del devengo ({@code monto / total}), a dos
 *       decimales con {@link RoundingMode#HALF_EVEN}; el residuo de cada lado va a su linea de mayor importe, asi que el
 *       asiento cuadra por construccion. La devolucion que AGOTA el devengo toma, cuenta por cuenta, exactamente lo que
 *       queda: tras devolver todo, el devengo suma cero en cada cuenta (el residuo nunca se pierde, regla 91.6.5). El
 *       desglose proporcional del impuesto es un supuesto registrado (A1 del plan), a confirmar con tributario.
 *   <li><b>Una sola vez</b>: la marca {@code evento_consumido} (clave unica) y el asiento van en la MISMA transaccion;
 *       las devoluciones del mismo devengo se serializan con un candado de aviso, para que dos replicas no calculen lo
 *       que queda sobre la misma foto.
 *   <li><b>Rechazos sin marca</b> (el reproceso reintenta): devengo todavia no asentado (AP-CU24-06); monto no
 *       positivo, con mas de dos decimales o de otra moneda (AP-CU24-07); monto mayor que lo que queda del devengo
 *       (AP-CU24-05).
 *   <li><b>El campo {@code total} no decide</b>: las devoluciones de un mismo devengo no llegan en orden garantizado
 *       (cada una es otra clave de Kafka), asi que lo que agota el devengo se mide contra el mayor, no contra la foto
 *       que tarifas tenia al autorizar.
 * </ul>
 */
@Service
public class ConsumoDeComisionDevuelta {

    /** Quien consume, para la marca de eventos ya procesados. */
    public static final String CONSUMIDOR = "nucleo-financiero.comision-devuelta";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e6");

    private static final String ORIGEN = OrigenAsiento.COMISION.name();

    public enum Resultado {
        /** Devolucion de todo el devengo: la reversa exacta de CU-24. */
        REVERSADO,
        /** Devolucion parcial (o la que agota el devengo tras otras): inverso proporcional. */
        REGISTRADO,
        DUPLICADO
    }

    public record Salida(Resultado resultado, Optional<UUID> asientoId) {}

    private final Datos datos;
    private final CU24RegistrarAsiento cu24;
    private final AsientoRepositorio asientos;
    private final CuentaContableRepositorio plan;
    private final Consumidos consumidos = new Consumidos("nucleo_financiero");

    public ConsumoDeComisionDevuelta(
            Datos datos, CU24RegistrarAsiento cu24, AsientoRepositorio asientos, CuentaContableRepositorio plan) {
        this.datos = datos;
        this.cu24 = cu24;
        this.asientos = asientos;
        this.plan = plan;
    }

    @Transactional
    public Salida procesar(ComisionDevueltaEvento e) {
        ContextoSesion ctx =
                ContextoSesion.deSistema(PROCESO, new Traza(e.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            if (e.monto().signum() <= 0 || e.monto().stripTrailingZeros().scale() > 2) {
                throw ilegible("El monto devuelto tiene que ser positivo y con dos decimales a lo sumo.", e);
            }
            asientos.bloquearOrigen(dsl, ORIGEN, e.devengoId());
            if (!consumidos.registrar(dsl, e.eventoId(), CONSUMIDOR)) {
                return new Salida(Resultado.DUPLICADO, Optional.empty());
            }

            List<AsientoDelOrigen> delDevengo = asientos.delOrigen(dsl, ORIGEN, e.devengoId());
            AsientoDelOrigen original = delDevengo.stream()
                    .filter(a -> a.asientoReversaId() == null)
                    .findFirst()
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(24, 6),
                            "El devengo de esta comision todavia no esta asentado: se reintenta.",
                            datosDe(e)));
            List<MovimientoExistente> lineas = asientos.movimientosDe(dsl, original.id());
            Moneda moneda = Moneda.valueOf(lineas.get(0).moneda());
            if (e.moneda().isPresent() && e.moneda().get() != moneda) {
                throw ilegible("La devolucion declara otra moneda que su devengo (regla 91.1.2).", e);
            }

            BigDecimal total = sumaDebe(lineas);
            Map<UUID, BigDecimal> yaDevuelto = new HashMap<>();
            BigDecimal devueltoTotal = BigDecimal.ZERO;
            for (AsientoDelOrigen previa : delDevengo) {
                if (previa.numero() <= original.numero()) {
                    continue;
                }
                for (MovimientoExistente m : asientos.movimientosDe(dsl, previa.id())) {
                    yaDevuelto.merge(m.cuentaId(), m.debe().add(m.haber()), BigDecimal::add);
                    devueltoTotal = devueltoTotal.add(m.debe());
                }
            }
            BigDecimal queda = total.subtract(devueltoTotal);
            BigDecimal monto = e.monto().setScale(2, RoundingMode.UNNECESSARY);
            if (monto.compareTo(queda) > 0) {
                throw conflicto("La devolucion supera lo que queda del devengo en el mayor.", e);
            }
            // Se agota por IMPORTE, no por el campo `total`: cada devolucion es su propio agregado en el outbox de
            // tarifas (otra clave, otra particion), asi que dos devoluciones del mismo devengo pueden llegar en
            // cualquier orden. La que llegue ultima toma el remanente; el resultado no depende del orden.
            boolean agota = monto.compareTo(queda) == 0;

            String motivo = "devolucion de comision " + e.devolucionId();
            if (devueltoTotal.signum() == 0 && agota) {
                var reversa = cu24.reversar(dsl, original.id(), motivo, ctx);
                return new Salida(Resultado.REVERSADO, Optional.of(reversa.asientoId()));
            }

            List<Partida> partidas = inversoProporcional(dsl, lineas, yaDevuelto, total, monto, agota, moneda, e);
            Optional<UUID> grupo = asientos.porId(dsl, original.id()).map(AsientoRepositorio.AsientoExistente::grupoId);
            String glosa = "Devolucion de comision " + e.devolucionId() + " (evento " + e.eventoId() + ")";
            var registrado = cu24.ejecutar(
                    dsl, new EntradaAsiento(OrigenAsiento.COMISION, e.devengoId(), partidas, glosa, grupo), ctx);
            return new Salida(Resultado.REGISTRADO, Optional.of(registrado.asientoId()));
        });
    }

    /**
     * El inverso de cada linea del devengo por la parte devuelta. Cada lado del inverso suma exactamente {@code monto}:
     * si el redondeo deja diferencia, va a la linea de mayor importe de ese lado (desempate estable por cuenta).
     */
    private List<Partida> inversoProporcional(
            DSLContext dsl,
            List<MovimientoExistente> lineas,
            Map<UUID, BigDecimal> yaDevuelto,
            BigDecimal total,
            BigDecimal monto,
            boolean agota,
            Moneda moneda,
            ComisionDevueltaEvento e) {
        List<Linea> inverso = new ArrayList<>();
        for (MovimientoExistente m : lineas) {
            boolean eraDebe = m.debe().signum() > 0;
            BigDecimal original = eraDebe ? m.debe() : m.haber();
            BigDecimal parte = agota
                    ? original.subtract(yaDevuelto.getOrDefault(m.cuentaId(), BigDecimal.ZERO))
                    : original.multiply(monto).divide(total, 2, RoundingMode.HALF_EVEN);
            inverso.add(new Linea(m.cuentaId(), !eraDebe, original, parte));
        }
        ajustarResiduo(inverso, true, monto);
        ajustarResiduo(inverso, false, monto);

        List<Partida> partidas = new ArrayList<>();
        for (Linea l : inverso) {
            if (l.parte().signum() < 0) {
                throw conflicto("Las devoluciones previas de este devengo no son coherentes con su asiento.", e);
            }
            if (l.parte().signum() == 0) {
                continue; // el mayor no admite una linea de importe cero (CHECK monto > 0)
            }
            String codigo = plan.codigoDe(dsl, l.cuenta()).orElseThrow();
            partidas.add(
                    l.alDebe()
                            ? new Partida(codigo, l.parte(), BigDecimal.ZERO, moneda)
                            : new Partida(codigo, BigDecimal.ZERO, l.parte(), moneda));
        }
        return partidas;
    }

    private static void ajustarResiduo(List<Linea> inverso, boolean alDebe, BigDecimal monto) {
        BigDecimal suma = inverso.stream()
                .filter(l -> l.alDebe() == alDebe)
                .map(Linea::parte)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal residuo = monto.subtract(suma);
        if (residuo.signum() == 0) {
            return;
        }
        Linea mayor = inverso.stream()
                .filter(l -> l.alDebe() == alDebe)
                .max(Comparator.comparing(Linea::original)
                        .thenComparing(l -> l.cuenta().toString()))
                .orElseThrow();
        inverso.set(inverso.indexOf(mayor), mayor.con(mayor.parte().add(residuo)));
    }

    private static BigDecimal sumaDebe(List<MovimientoExistente> lineas) {
        return lineas.stream().map(MovimientoExistente::debe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static ErrorDeNegocio ilegible(String mensaje, ComisionDevueltaEvento e) {
        return new ErrorDeNegocio(CodigoError.de(24, 7), mensaje, datosDe(e));
    }

    private static ErrorDeNegocio conflicto(String mensaje, ComisionDevueltaEvento e) {
        return new ErrorDeNegocio(CodigoError.de(24, 5), mensaje, datosDe(e));
    }

    /** Identificadores, nunca importes (regla 90.2). */
    private static Map<String, Object> datosDe(ComisionDevueltaEvento e) {
        return Map.of(
                "devengoId",
                e.devengoId().toString(),
                "devolucionId",
                e.devolucionId().toString());
    }

    /** Una linea del inverso: la cuenta, de que lado va, el importe original y la parte devuelta. */
    private record Linea(UUID cuenta, boolean alDebe, BigDecimal original, BigDecimal parte) {
        Linea con(BigDecimal otra) {
            return new Linea(cuenta, alDebe, original, otra);
        }
    }
}
