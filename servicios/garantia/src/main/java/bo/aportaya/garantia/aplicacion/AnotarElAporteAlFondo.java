package bo.aportaya.garantia.aplicacion;

import bo.aportaya.garantia.infraestructura.AporteDelFondoRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaDeLaCuotaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.PartidasAAclarar;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ADR-056 A1 · el aporte al fondo ya entro a la billetera del fondo ({@code destino = FONDO_APORTE}): se anota a nombre de
 * quien lo puso, que es lo que se le devuelve al cierre. Una vez por transaccion; su reversa lo resta con un
 * contra-movimiento.
 */
@Service
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class AnotarElAporteAlFondo {

    static final String CONSUMIDOR = "garantia.aportes-al-fondo";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f4");

    public enum Resultado {
        ANOTADO,
        DUPLICADO,
        REVERSADO_ANTES,
        /** El fondo ya cerro: la plata quedo en la billetera, anotada como partida a aclarar. */
        SIN_FONDO_ACTIVO
    }

    public record Pagado(
            UUID eventoId, UUID correlationId, UUID grupoId, UUID participanteId, UUID transaccionId, Dinero monto) {}

    private final Datos datos;
    private final FondoRepositorio fondos;
    private final AporteDelFondoRepositorio aportes;
    private final DeudaDeLaCuotaRepositorio marcas;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("garantia");

    public AnotarElAporteAlFondo(
            Datos datos,
            FondoRepositorio fondos,
            AporteDelFondoRepositorio aportes,
            DeudaDeLaCuotaRepositorio marcas,
            Reloj reloj) {
        this.datos = datos;
        this.fondos = fondos;
        this.aportes = aportes;
        this.marcas = marcas;
        this.reloj = reloj;
    }

    static String clave(UUID transaccionId) {
        return "APORTE|" + transaccionId;
    }

    @Transactional
    public Resultado anotar(Pagado p) {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(p.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            fondos.serializarPorTransaccion(dsl, p.transaccionId());
            if (!consumidos.registrar(dsl, p.eventoId(), CONSUMIDOR)) {
                return Resultado.DUPLICADO;
            }
            if (marcas.marcado(dsl, p.transaccionId(), ReintegrarAlFondo.MARCA_REVERSADA)) {
                return Resultado.REVERSADO_ANTES;
            }
            var del = fondos.delGrupo(dsl, p.grupoId())
                    .orElseThrow(
                            () -> new IllegalStateException("El grupo " + p.grupoId() + " todavia no tiene fondo."));
            var fondo = fondos.bloquear(dsl, del.id()).orElseThrow();
            if ("CERRADO".equals(fondo.estado())) {
                // La plata ya esta en la billetera del fondo: queda a aclarar y la ve Tesoreria (ALR-86).
                new PartidasAAclarar()
                        .anotar(
                                dsl,
                                p.grupoId(),
                                p.transaccionId(),
                                p.monto(),
                                PartidasAAclarar.Origen.APORTE,
                                p.participanteId(),
                                reloj.ahora().atOffset(ZoneOffset.UTC));
                return Resultado.SIN_FONDO_ACTIVO;
            }
            var movimiento = fondos.registrarMovimiento(
                    dsl,
                    fondo.id(),
                    "APORTE_PERIODICO",
                    p.monto(),
                    fondo.saldoDisponible().mas(p.monto()),
                    "PARTICIPANTE",
                    p.participanteId(),
                    "Aporte al fondo",
                    null,
                    clave(p.transaccionId()),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            if (movimiento.isEmpty()) {
                return Resultado.DUPLICADO;
            }
            if (!aportes.moverAporte(dsl, fondo.id(), p.monto(), fondo.version())) {
                throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
            }
            return Resultado.ANOTADO;
        });
    }

    /** Dentro de la transaccion de la reversa. {@code false}: esa transaccion no era un aporte al fondo. */
    boolean revertir(DSLContext dsl, UUID transaccionId) {
        var anotado = aportes.porClave(dsl, clave(transaccionId)).orElse(null);
        if (anotado == null) {
            return false;
        }
        var fondo = fondos.bloquear(dsl, anotado.fondoId()).orElseThrow();
        Dinero monto = Dinero.de(anotado.monto(), fondo.moneda());
        if (monto.esMayorQue(fondo.saldoDisponible())) {
            throw new IllegalStateException("El fondo " + fondo.id() + " no alcanza para la reversa.");
        }
        var movimiento = fondos.registrarMovimiento(
                dsl,
                fondo.id(),
                "AJUSTE_CONTABLE",
                monto,
                fondo.saldoDisponible().menos(monto),
                "APORTE_REVERSADO",
                anotado.participanteId(),
                "Reversa de un aporte al fondo",
                null,
                "REVERSA_APORTE|" + transaccionId,
                reloj.ahora().atOffset(ZoneOffset.UTC));
        if (movimiento.isPresent()
                && !aportes.moverAporte(
                        dsl, fondo.id(), Dinero.cero(fondo.moneda()).menos(monto), fondo.version())) {
            throw new IllegalStateException("El fondo " + fondo.id() + " cambio de version bajo candado.");
        }
        return true;
    }
}
