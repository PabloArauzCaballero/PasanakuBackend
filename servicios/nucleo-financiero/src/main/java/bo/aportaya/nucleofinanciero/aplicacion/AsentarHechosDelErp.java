package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.Anulacion;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.EnEspera;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.Recibido;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R-CTB-23 · las compras, los pagos, las ventas y los cobros de la empresa, del ERP al libro.
 *
 * <p>En dos pasos y dos transacciones. {@link #recibir} guarda el aviso como llego. {@link #asentar} escribe el asiento, y si
 * todavia no puede lo dice con AP-CU24-10: el hecho queda en espera y se vuelve a intentar. Asi un aviso no se pierde por algo
 * que se arregla despues: una cuenta sin definir, un mes sin abrir, una anulacion que llego antes que su documento.
 */
@Service
public class AsentarHechosDelErp {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e2");

    private final Datos datos;
    private final HechosDelErpRepositorio hechos;
    private final CU24RegistrarAsiento cu24;
    private final AsientoRepositorio asientos;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;
    private final Reloj reloj;

    public AsentarHechosDelErp(
            Datos datos,
            HechosDelErpRepositorio hechos,
            CU24RegistrarAsiento cu24,
            AsientoRepositorio asientos,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas,
            Reloj reloj) {
        this.datos = datos;
        this.hechos = hechos;
        this.cu24 = cu24;
        this.asientos = asientos;
        this.plan = plan;
        this.logicas = logicas;
        this.reloj = reloj;
    }

    /** {@code false} si ya estaba, igual. El mismo documento con otros datos no es una repeticion: se rechaza. */
    @Transactional
    public boolean recibir(HechoDelErp hecho, UUID eventoId, UUID correlacionId) {
        return datos.conContexto(sistema(correlacionId), dsl -> {
            if (hechos.guardar(dsl, hecho, eventoId, correlacionId)) {
                return true;
            }
            exigirIgual(hecho, hechos.hecho(dsl, hecho.tipo().origen(), hecho.origenId()));
            return false;
        });
    }

    @Transactional
    public boolean recibir(Anulacion anulacion, UUID eventoId, UUID correlacionId) {
        return datos.conContexto(sistema(correlacionId), dsl -> {
            if (hechos.guardar(dsl, anulacion, eventoId, correlacionId)) {
                return true;
            }
            exigirIgual(anulacion, hechos.anulacion(dsl, anulacion.tipo().origen(), anulacion.origenId()));
            return false;
        });
    }

    private static <T> void exigirIgual(T llegado, Optional<Recibido<T>> guardado) {
        if (guardado.map(Recibido::aviso).filter(llegado::equals).isEmpty()) {
            throw new IllegalArgumentException("Ese documento ya tenia un hecho y este dice otra cosa");
        }
    }

    /** Pone en el libro lo que le falte a ese documento: su asiento, su contra-asiento, los dos o nada. */
    @Transactional
    public void asentar(OrigenAsiento origen, UUID origenId) {
        datos.conContexto(sistema(UUID.randomUUID()), dsl -> {
            asientos.bloquearOrigen(dsl, origen.name(), origenId);
            var hecho = hechos.hecho(dsl, origen, origenId)
                    .orElseThrow(() -> enEspera("la anulacion llego antes que su documento"));
            var delLibro = asientos.delOrigen(dsl, origen.name(), origenId);
            UUID original = delLibro.stream()
                    .filter(a -> a.asientoReversaId() == null)
                    .map(AsientoRepositorio.AsientoDelOrigen::id)
                    .findFirst()
                    .orElseGet(() -> escribir(dsl, hecho));
            boolean yaReversado = delLibro.stream().anyMatch(a -> a.asientoReversaId() != null);
            var anulacion = hechos.anulacion(dsl, origen, origenId);
            if (anulacion.isPresent() && !yaReversado) {
                var a = anulacion.get();
                var reversa = cu24.reversar(
                        dsl,
                        original,
                        "se anulo " + a.aviso().tipo() + " " + origenId,
                        enFecha(a.aviso().fecha()),
                        sistema(a.correlacionId()));
                exigirPeriodo(dsl, reversa.asientoId());
            }
            return null;
        });
    }

    private UUID escribir(DSLContext dsl, Recibido<HechoDelErp> recibido) {
        HechoDelErp hecho = recibido.aviso();
        var regla = hecho.regla().orElseThrow(() -> enEspera("no hay una regla contable para ese hecho"));
        Dinero total = hecho.total();
        String debe = hecho.cuentaGastoId()
                .filter(c -> hecho.tipo() == HechoDelErp.Tipo.FACTURA_APROBADA)
                .map(c -> plan.gastoDeMovimiento(dsl, c, total.moneda().name())
                        .orElseThrow(() -> enEspera("la cuenta de gasto elegida no sirve")))
                .orElseGet(() -> codigoDe(dsl, regla.debe(), total));
        var asiento = cu24.ejecutar(
                dsl,
                new EntradaAsiento(
                        hecho.tipo().origen(),
                        hecho.origenId(),
                        List.of(
                                new Partida(debe, total.monto(), BigDecimal.ZERO, total.moneda()),
                                new Partida(
                                        codigoDe(dsl, regla.haber(), total),
                                        BigDecimal.ZERO,
                                        total.monto(),
                                        total.moneda())),
                        "ERP " + hecho.tipo() + " " + hecho.origenId()),
                enFecha(hecho.fecha()),
                sistema(recibido.correlacionId()));
        exigirPeriodo(dsl, asiento.asientoId());
        return asiento.asientoId();
    }

    private String codigoDe(DSLContext dsl, String logica, Dinero importe) {
        return logicas.codigoDe(logica, importe.moneda())
                .filter(c -> plan.porCodigo(dsl, c)
                        .filter(p -> p.moneda().equals(importe.moneda().name()))
                        .isPresent())
                .orElseThrow(() -> enEspera("falta la cuenta " + logica + " en " + importe.moneda()));
    }

    /** Medianoche de Bolivia: el dia del documento cae en su mes. Uno con fecha futura espera a que llegue. */
    private OffsetDateTime enFecha(LocalDate fecha) {
        if (fecha.isAfter(reloj.hoy())) {
            throw enEspera("la fecha del documento todavia no llego");
        }
        return fecha.atStartOfDay(Reloj.ZONA).toOffsetDateTime();
    }

    /** Sin un mes abierto el asiento quedaria fuera de todo balance, o adentro de uno sellado: se deshace y espera. */
    private void exigirPeriodo(DSLContext dsl, UUID asientoId) {
        if (!asientos.tienePeriodo(dsl, asientoId)) {
            throw enEspera("no hay un mes abierto para su fecha");
        }
    }

    /** Un repetido cuyo asiento ya esta: se vuelve a avisar, por si el primer aviso se perdio. En espera, no hay que avisar. */
    @Transactional
    public void volverAAvisar(OrigenAsiento origen, UUID origenId, boolean anulacion, UUID correlacionId) {
        var ctx = sistema(correlacionId);
        datos.conContexto(ctx, dsl -> {
            asientos.delOrigen(dsl, origen.name(), origenId).stream()
                    .filter(a -> (a.asientoReversaId() != null) == anulacion)
                    .findFirst()
                    .ifPresent(a -> cu24.volverAAvisar(dsl, a, origen, origenId, ctx));
            return null;
        });
    }

    @Transactional(readOnly = true)
    public List<EnEspera> enEspera(OffsetDateTime despuesDe, UUID despuesDelId, int tope) {
        return datos.conContexto(
                sistema(UUID.randomUUID()), dsl -> hechos.enEspera(dsl, despuesDe, despuesDelId, tope));
    }

    private static ErrorDeNegocio enEspera(String motivo) {
        return new ErrorDeNegocio(
                CodigoError.de(24, 10), "El hecho del ERP queda en espera: " + motivo + ".", Map.of("motivo", motivo));
    }

    private static ContextoSesion sistema(UUID correlacionId) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacionId.toString()));
    }
}
