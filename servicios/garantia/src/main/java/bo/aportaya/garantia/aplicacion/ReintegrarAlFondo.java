package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.dominio.AsientosDeLaCobertura;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PartidasAAclarar;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 · lo que vuelve al fondo por una cuota que el habia cubierto, y su reversa. Siempre contra la deuda de ESA
 * cuota: el fondo de un grupo no cobra ni paga lo de otro.
 *
 * <ul>
 *   <li><b>Reposicion</b>: la persona paga su deuda. El dinero ya entro a la billetera del fondo y el libro ya cancelo la
 *       cuenta por cobrar (nucleo, {@code destino = FONDO_REPOSICION}): aca se descuenta la deuda y sube el saldo.
 *   <li><b>Sobrante</b>: la persona habia pagado la cuota que el fondo tambien cubrio. El dinero esta en el pozo: se
 *       descuenta la deuda y {@code garantia.cobertura_reintegrada} propone moverlo ({@code D POZO / H CUENTA POR COBRAR}).
 *   <li><b>Reversa</b> del cobro de una reposicion: la deuda vuelve y el saldo baja, con un contra-movimiento. El libro lo
 *       contra-asienta la reversa misma.
 * </ul>
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class ReintegrarAlFondo {

    public static final String REINTEGRADA = "garantia.cobertura_reintegrada";
    static final String CONSUMIDOR = "garantia.reintegros-al-fondo";
    static final String CONSUMIDOR_REVERSAS = "garantia.reintegros-reversados";
    /** Una reversa que llego antes que su cobro: el cobro, cuando llegue, ya no abona. */
    static final String MARCA_REVERSADA = "garantia.reintegro-reversado-antes";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f2");

    public enum Resultado {
        ABONADO,
        DUPLICADO,
        /** La deuda ya no existe o ya esta saldada: nada se abona dos veces. */
        SIN_DEUDA,
        REVERSADO_ANTES,
        REVERTIDO,
        NO_ERA_DEL_FONDO
    }

    /** {@code referenciaId}: la transaccion de billetera de la reposicion, o la cobertura de la que sobro. */
    public record Vuelta(
            UUID eventoId,
            UUID correlationId,
            UUID grupoId,
            UUID obligacionId,
            UUID referenciaId,
            UUID participanteId,
            Dinero monto) {}

    private final Datos datos;
    private final DeudaRepositorio deudas;
    private final DeudaDeLaCuotaRepositorio porCuota;
    private final FondoRepositorio fondos;
    private final Outbox outbox;
    private final Reloj reloj;
    private final AnotarElAporteAlFondo aportes;
    private final PartidasAAclarar partidas = new PartidasAAclarar();
    private final Consumidos consumidos = new Consumidos("garantia");

    public ReintegrarAlFondo(
            Datos datos,
            DeudaRepositorio deudas,
            DeudaDeLaCuotaRepositorio porCuota,
            FondoRepositorio fondos,
            Outbox outbox,
            Reloj reloj,
            AnotarElAporteAlFondo aportes) {
        this.datos = datos;
        this.deudas = deudas;
        this.porCuota = porCuota;
        this.fondos = fondos;
        this.outbox = outbox;
        this.reloj = reloj;
        this.aportes = aportes;
    }

    static String clave(UUID referenciaId) {
        return "REINTEGRO|" + referenciaId;
    }

    @Transactional
    public Resultado reposicion(Vuelta v) {
        return abonar(v, false);
    }

    @Transactional
    public Resultado sobrante(Vuelta v) {
        return abonar(v, true);
    }

    private Resultado abonar(Vuelta v, boolean moverDelPozo) {
        return datos.conContexto(contexto(v.correlationId()), dsl -> {
            fondos.serializarPorTransaccion(dsl, v.referenciaId());
            if (!consumidos.registrar(dsl, v.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (porCuota.marcado(dsl, v.referenciaId(), MARCA_REVERSADA)) {
                return Resultado.REVERSADO_ANTES;
            }
            if (porCuota.abonoPorClave(dsl, clave(v.referenciaId())).isPresent()) {
                return Resultado.DUPLICADO;
            }
            var deuda = porCuota.bloquear(dsl, v.obligacionId()).orElse(null);
            Dinero debido = deuda == null ? Dinero.cero(v.monto().moneda()) : deuda.saldo();
            var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            if (v.monto().esMayorQue(debido)) {
                // Lo que no tiene deuda que abonar no se pierde: queda a aclarar (ALR-86).
                UUID grupo = deuda == null ? v.grupoId() : deuda.grupoId();
                var origen = moverDelPozo ? PartidasAAclarar.Origen.SOBRANTE : PartidasAAclarar.Origen.REPOSICION;
                partidas.anotar(
                        dsl, grupo, v.referenciaId(), v.monto().menos(debido), origen, v.participanteId(), ahora);
            }
            if (debido.esCero()) {
                return Resultado.SIN_DEUDA;
            }
            Dinero monto = v.monto().esMayorQue(deuda.saldo()) ? deuda.saldo() : v.monto();
            var fondo = bloquearElFondo(dsl, deuda.grupoId());
            var movimiento = fondos.registrarMovimiento(
                    dsl,
                    fondo.id(),
                    "RECUPERACION_ACREDITADA",
                    monto,
                    fondo.saldoDisponible().mas(monto),
                    "DEUDA",
                    deuda.id(),
                    "Recuperacion de una cobertura",
                    null,
                    clave(v.referenciaId()),
                    ahora);
            if (movimiento.isEmpty()) {
                return Resultado.DUPLICADO;
            }
            deudas.registrarAbono(
                    dsl,
                    deuda.id(),
                    null,
                    monto,
                    monto,
                    deuda.saldo().menos(monto),
                    movimiento.get(),
                    clave(v.referenciaId()),
                    ahora);
            if (!deudas.abonar(dsl, deuda.id(), monto, deuda.version())
                    || !fondos.acreditarRecuperacion(dsl, fondo.id(), monto, fondo.version())) {
                throw new IllegalStateException("La deuda o el fondo cambiaron de version bajo candado.");
            }
            if (moverDelPozo) {
                proponerElReintegro(dsl, v, deuda, monto);
            }
            new LevantamientoPorPago(outbox).despuesDeAbonar(dsl, deuda.id(), v.correlationId(), ahora);
            return Resultado.ABONADO;
        });
    }

    /** El cobro de una reposicion se deshizo. Si todavia no habia llegado, queda anotado para que no abone. */
    @Transactional
    public Resultado reversar(UUID eventoId, UUID correlationId, UUID transaccionOriginalId) {
        return datos.conContexto(contexto(correlationId), dsl -> {
            fondos.serializarPorTransaccion(dsl, transaccionOriginalId);
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR_REVERSAS)) {
                return Resultado.DUPLICADO;
            }
            boolean habiaPartida =
                    partidas.anular(dsl, transaccionOriginalId, reloj.ahora().atOffset(ZoneOffset.UTC));
            if (habiaPartida) {
                // Una entrega tardia del mismo cobro no vuelve a imputar lo que ya se revirtio.
                consumidos.registrar(dsl, transaccionOriginalId, MARCA_REVERSADA);
            }
            var abono =
                    porCuota.abonoPorClave(dsl, clave(transaccionOriginalId)).orElse(null);
            if (abono == null) {
                if (aportes.revertir(dsl, transaccionOriginalId) || habiaPartida) {
                    return Resultado.REVERTIDO;
                }
                consumidos.registrar(dsl, transaccionOriginalId, MARCA_REVERSADA);
                return Resultado.NO_ERA_DEL_FONDO;
            }
            var cuota = porCuota.cuotaDe(dsl, abono.deudaId()).orElseThrow();
            var deuda = porCuota.bloquear(dsl, cuota).orElseThrow();
            var fondo = bloquearElFondo(dsl, deuda.grupoId());
            Dinero monto = abono.monto();
            if (monto.esMayorQue(fondo.saldoDisponible())) {
                // El fondo ya gasto esa plata: se reintenta, no se deja el saldo en negativo.
                throw new IllegalStateException("El fondo " + fondo.id() + " no alcanza para la reversa.");
            }
            var movimiento = fondos.registrarMovimiento(
                    dsl,
                    fondo.id(),
                    "AJUSTE_CONTABLE",
                    monto,
                    fondo.saldoDisponible().menos(monto),
                    "DEUDA",
                    deuda.id(),
                    "Reversa de una recuperacion",
                    null,
                    "REVERSA_REINTEGRO|" + transaccionOriginalId,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            if (movimiento.isEmpty()) {
                return Resultado.DUPLICADO;
            }
            Dinero cero = Dinero.cero(monto.moneda());
            if (!fondos.moverSaldo(dsl, fondo.id(), cero.menos(monto), cero, fondo.version())) {
                throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
            }
            porCuota.reabrir(dsl, deuda.id(), monto);
            return Resultado.REVERTIDO;
        });
    }

    private void proponerElReintegro(DSLContext dsl, Vuelta v, DeudaDeLaCuotaRepositorio.Deuda deuda, Dinero monto) {
        var asiento = new AsientosDeLaCobertura(monto).reintegroComoCarga(v.referenciaId());
        outbox.emitir(
                dsl,
                new EventoDominio(
                        REINTEGRADA,
                        "deuda_participante",
                        deuda.id(),
                        Map.of(
                                "grupoId", deuda.grupoId().toString(),
                                "deudaId", deuda.id().toString(),
                                "coberturaId", v.referenciaId().toString(),
                                "monto", monto.toString(),
                                "moneda", monto.moneda().name(),
                                "asiento", asiento),
                        v.correlationId()));
    }

    private FondoRepositorio.Fondo bloquearElFondo(DSLContext dsl, UUID grupoId) {
        return fondos.bloquear(dsl, fondos.delGrupo(dsl, grupoId).orElseThrow().id())
                .orElseThrow();
    }

    private static ContextoSesion contexto(UUID correlationId) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlationId.toString()));
    }
}
