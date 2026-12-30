package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera.Salida;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientosSinBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DevolucionRepositorio.Via;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio.Original;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El banco devolvio una entrega ya asentada ({@code entregas.entrega_reversada}): el contra-asiento y, en la MISMA transaccion,
 * el espejo del movimiento de billetera. La plata sale de la custodia y vuelve al grupo (y del fondo, si la entrega lo repuso).
 *
 * <p>Las patas son las del movimiento original invertidas, no las del evento. Si aquel pago nunca movio la billetera (es
 * anterior a {@link AsentarConBilletera}), la plata nunca salio de ahi: queda solo el contra-asiento.
 *
 * <p>No deja {@code reverso_transaccion}: ese expediente exige una persona que autorice (R-SEG-04) y aca nadie decide, el banco
 * informa un hecho. El enlace es el del mayor: el espejo apunta al contra-asiento, y este al asiento original. Si queda anotado
 * como devolucion de su movimiento (R-BIL-51): ni CU-14 lo devuelve otra vez, ni esto lo que ya volvio por otra via.
 */
@Service
public class ReversarConBilletera {

    public static final String EVENTO = "entregas.entrega_reversada";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e8");
    private static final HechoConBilletera HECHO = HechoConBilletera.ENTREGA;

    private final Datos datos;
    private final ConsumoDeAsientos asentar;
    private final AsientoRepositorio asientos;
    private final CuentaBilleteraRepositorio cuentas;
    private final BilleterasDelHecho billeteras;
    private final AsientosSinBilleteraRepositorio movimientos;
    private final ReversoRepositorio reversos;
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();
    private final LibroDeBilletera libro;
    private final Reloj reloj;

    public ReversarConBilletera(
            Datos datos,
            ConsumoDeAsientos asentar,
            AsientoRepositorio asientos,
            CuentaBilleteraRepositorio cuentas,
            BilleterasDelHecho billeteras,
            AsientosSinBilleteraRepositorio movimientos,
            ReversoRepositorio reversos,
            LibroDeBilletera libro,
            Reloj reloj) {
        this.datos = datos;
        this.asentar = asentar;
        this.asientos = asientos;
        this.cuentas = cuentas;
        this.billeteras = billeteras;
        this.movimientos = movimientos;
        this.reversos = reversos;
        this.libro = libro;
        this.reloj = reloj;
    }

    /** Los candados, en el mismo orden que la entrega: el origen, las billeteras, la clave. */
    @Transactional
    public Salida procesar(EventoRecibido evento) {
        UUID origenId = LecturaDelHecho.origen(evento);
        int numero = LecturaDelHecho.numeroDePago(evento);
        var ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(evento.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            asientos.bloquearOrigen(dsl, HECHO.origenDelAsiento(), origenId);
            LecturaDelHecho.grupo(evento)
                    .ifPresent(grupo -> billeteras.bloquear(dsl, grupo, LecturaDelHecho.moneda(evento)));
            var pagos = new PagosDelOrigen(asientos.delOrigen(dsl, HECHO.origenDelAsiento(), origenId));
            UUID original = pagos.pago(numero)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(24, 6),
                            "El pago que el banco devolvio todavia no esta en el mayor: se reintenta.",
                            Map.of("origenId", origenId.toString(), "numeroDePago", Integer.toString(numero))));
            Optional<UUID> previo = pagos.contraDe(original);
            previo.ifPresent(id -> asentar.anotarAtendido(dsl, evento));
            UUID contra = previo.or(() -> asentar.procesar(evento).asientoId())
                    .orElseThrow(() ->
                            new ErrorDeNegocio(CodigoError.de(24, 7), "El evento no trae un asiento que reversar."));
            return movimientos
                    .movimientoDe(dsl, HECHO, original)
                    .flatMap(id -> reversos.original(dsl, id))
                    .map(movimiento -> devolver(dsl, movimiento, contra))
                    .orElseGet(() -> new Salida(Resultado.SIN_MOVIMIENTO, Optional.empty(), Optional.of(contra)));
        });
    }

    private Salida devolver(DSLContext dsl, Original movimiento, UUID contra) {
        String clave = "entrega-devuelta:" + contra;
        Optional<UUID> sinTitular = Optional.empty();
        libro.bloquearIdempotencia(dsl, sinTitular, "AJUSTE", clave);
        var previa = libro.porClaveIdempotencia(dsl, sinTitular, "AJUSTE", clave);
        var queda = devoluciones.devolvible(dsl, movimiento.id());
        boolean yaReversada = reversos.yaFueReversada(dsl, movimiento.id());
        // La segunda condicion: una persona ya reverso ese movimiento con CU-14 y la plata volvio. Si el reverso dejo
        // una
        // restitucion pendiente, la plata no volvio: eso no se da por hecho.
        if (previa.isPresent()
                || (yaReversada && queda.signum() == 0 && !devoluciones.dejoRestitucion(dsl, movimiento.id()))) {
            return new Salida(Resultado.YA_APLICADA, previa, Optional.of(contra));
        }
        if (yaReversada || movimiento.montoTotal().monto().compareTo(queda) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(14, 1),
                    "Esa entrega ya volvio, entera o en parte, por otra via: no se devuelve otra vez.",
                    Map.of("origenId", movimiento.origenId().toString()));
        }
        List<Pata> espejo = movimiento.patas().stream()
                .map(p -> new Pata(p.cuentaId(), p.sentidoInverso(), p.monto(), "Devuelta por el banco: " + p.glosa()))
                .toList();
        for (Pata sale : espejo) {
            var cuenta = cuentas.ver(dsl, sale.cuentaId()).orElseThrow();
            if ("DEBITO".equals(sale.sentido())
                    && sale.monto().esMayorQue(cuenta.disponible())
                    && !cuenta.permiteNegativo()) {
                // El fondo que esa entrega repuso ya se uso: no se deja a medias, va a la cola muerta y lo ve una
                // persona.
                throw new ErrorDeNegocio(
                        CodigoError.de(12, 1),
                        "Una de las billeteras que tiene que devolver no tiene esa plata.",
                        Map.of("origenId", movimiento.origenId().toString()));
            }
        }
        UUID grupo = asientos.porId(dsl, movimiento.asientoId().orElseThrow())
                .orElseThrow()
                .grupoId();
        UUID transaccionId = libro.registrarVinculada(
                dsl,
                UUID.randomUUID(),
                "REVERSO",
                "AJUSTE",
                movimiento.id(),
                "API",
                movimiento.montoTotal(),
                clave,
                sinTitular,
                espejo,
                new Vinculos(Optional.ofNullable(grupo), Optional.of(contra)),
                OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC));
        devoluciones.anotar(dsl, movimiento.id(), Via.REVERSO, movimiento.montoTotal(), transaccionId);
        return new Salida(Resultado.APLICADA, Optional.of(transaccionId), Optional.of(contra));
    }
}
