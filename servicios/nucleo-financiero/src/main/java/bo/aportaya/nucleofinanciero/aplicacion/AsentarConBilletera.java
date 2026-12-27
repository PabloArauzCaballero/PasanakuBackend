package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.AsientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.MovimientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.AsientosSinBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientosSinBilleteraRepositorio.Pendiente;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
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
 * La entrega del pozo y la cobertura del fondo ({@link HechoConBilletera}): escribe el asiento que propone el evento y, en la
 * MISMA transaccion, mueve esa plata entre las billeteras.
 *
 * <p>Antes solo se escribia el asiento: despues de una entrega el mayor bajaba y la billetera del grupo seguia diciendo que la
 * plata estaba, y un reembolso posterior se pagaba con dinero que ya habia salido.
 *
 * <p>Las patas se leen de las lineas del asiento, no del evento: es lo que permite completar un hecho viejo, que tiene su
 * asiento y no su movimiento, sin inventar ni editar nada.
 *
 * <p>Los candados se toman siempre en el mismo orden (el origen, las billeteras, la clave), venga del evento o del trabajo que
 * completa: al reves se traban entre si.
 */
@Service
public class AsentarConBilletera {

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e7");

    public enum Resultado {
        APLICADA,
        /** Ese hecho ya movio la billetera, aunque el evento sea otro. */
        YA_APLICADA,
        /** Evento anterior al campo {@code grupoId}: se asienta igual, pero no se sabe de que billetera sale. */
        SIN_GRUPO,
        /** La devolucion de un pago que nunca movio la billetera: queda el contra-asiento y no hay plata que devolver. */
        SIN_MOVIMIENTO
    }

    public record Salida(Resultado resultado, Optional<UUID> transaccionId, Optional<UUID> asientoId) {}

    private final Datos datos;
    private final ConsumoDeAsientos asentar;
    private final AsientoRepositorio asientos;
    private final CuentaBilleteraRepositorio cuentas;
    private final BilleterasDelHecho billeteras;
    private final AsientosSinBilleteraRepositorio pendientes;
    private final LibroDeBilletera libro;
    private final Reloj reloj;

    public AsentarConBilletera(
            Datos datos,
            ConsumoDeAsientos asentar,
            AsientoRepositorio asientos,
            CuentaBilleteraRepositorio cuentas,
            BilleterasDelHecho billeteras,
            AsientosSinBilleteraRepositorio pendientes,
            LibroDeBilletera libro,
            Reloj reloj) {
        this.datos = datos;
        this.asentar = asentar;
        this.asientos = asientos;
        this.cuentas = cuentas;
        this.billeteras = billeteras;
        this.pendientes = pendientes;
        this.libro = libro;
        this.reloj = reloj;
    }

    @Transactional
    public Salida procesar(EventoRecibido evento) {
        HechoConBilletera hecho = HechoConBilletera.delEvento(evento.tipo())
                .orElseThrow(() -> new IllegalArgumentException("No mueve billeteras: " + evento.tipo()));
        UUID origenId = LecturaDelHecho.origen(evento);
        int numero = LecturaDelHecho.numeroDePago(evento);
        return datos.conContexto(contexto(evento.correlationId()), dsl -> {
            // El mismo hecho con otro eventoId tampoco deja un segundo asiento: manda el hecho, no el mensaje.
            asientos.bloquearOrigen(dsl, hecho.origenDelAsiento(), origenId);
            LecturaDelHecho.grupo(evento)
                    .ifPresent(grupo -> billeteras.bloquear(dsl, grupo, LecturaDelHecho.moneda(evento)));
            var pagos = new PagosDelOrigen(asientos.delOrigen(dsl, hecho.origenDelAsiento(), origenId));
            Optional<UUID> previo = pagos.pago(numero);
            // Aunque no quede nada por asentar, el mensaje se atendio: sin anotarlo figuraria como plata sin aplicar.
            previo.ifPresent(id -> asentar.anotarAtendido(dsl, evento));
            if (previo.flatMap(pagos::contraDe).isPresent()) {
                // Un aviso viejo de un pago que el banco ya devolvio: volver a asentarlo sacaria la plata otra vez.
                return new Salida(Resultado.YA_APLICADA, Optional.empty(), previo);
            }
            if (previo.isEmpty() && !pagos.toca(numero)) {
                throw new ErrorDeNegocio(
                        CodigoError.de(24, 6),
                        "Es un pago nuevo de esa entrega y la devolucion del anterior todavia no llego: se reintenta.",
                        Map.of("origenId", origenId.toString(), "numeroDePago", Integer.toString(numero)));
            }
            UUID asientoId = previo.or(() -> asentar.procesar(evento).asientoId())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(24, 7),
                            "El evento no trae un asiento que registrar.",
                            Map.of("origenId", origenId.toString())));
            return mover(dsl, hecho, asientos.porId(dsl, asientoId).orElseThrow(), evento.correlationId());
        });
    }

    /** Los asientos de ese hecho que no movieron la billetera, desde el siguiente a ese numero. */
    @Transactional(readOnly = true)
    public List<Pendiente> sinBilletera(HechoConBilletera hecho, long despuesDelNumero, int limite) {
        return datos.conContexto(
                contexto(UUID.randomUUID()), dsl -> pendientes.de(dsl, hecho, despuesDelNumero, limite));
    }

    /** Completa uno de ellos a partir de su asiento. Repetirlo no vuelve a mover la plata. */
    @Transactional
    public Salida completar(HechoConBilletera hecho, UUID asientoId) {
        UUID correlacion = UUID.randomUUID();
        return datos.conContexto(contexto(correlacion), dsl -> {
            AsientoExistente asiento = asientos.porId(dsl, asientoId).orElseThrow();
            asientos.bloquearOrigen(dsl, hecho.origenDelAsiento(), asiento.origenId());
            var pagos = new PagosDelOrigen(asientos.delOrigen(dsl, hecho.origenDelAsiento(), asiento.origenId()));
            if (pagos.contraDe(asientoId).isPresent()) {
                // Lo reversaron entre que se listo y ahora: esa plata ya no tiene que salir.
                return new Salida(Resultado.YA_APLICADA, Optional.empty(), Optional.of(asientoId));
            }
            return mover(dsl, hecho, asiento, correlacion);
        });
    }

    private Salida mover(DSLContext dsl, HechoConBilletera hecho, AsientoExistente asiento, UUID correlacion) {
        Optional<UUID> asientoId = Optional.of(asiento.id());
        if (asiento.grupoId() == null) {
            return new Salida(Resultado.SIN_GRUPO, Optional.empty(), asientoId);
        }
        List<MovimientoExistente> lineas = asientos.movimientosDe(dsl, asiento.id());
        Moneda moneda = Moneda.valueOf(lineas.get(0).moneda());
        billeteras.bloquear(dsl, asiento.grupoId(), moneda);

        // Por asiento y no por entrega: si el banco devolvio el pago, la misma entrega vuelve a salir con otro asiento.
        String clave = hecho.prefijoDeClave() + asiento.id();
        Optional<UUID> sinTitular = Optional.empty();
        libro.bloquearIdempotencia(dsl, sinTitular, hecho.origenDeTransaccion(), clave);
        // Por el enlace, que encuentra tambien los movimientos escritos con la clave anterior (la del origen).
        var previa = pendientes.movimientoDe(dsl, hecho, asiento.id());
        if (previa.isPresent()) {
            return new Salida(Resultado.YA_APLICADA, previa, asientoId);
        }

        List<Pata> patas = billeteras.patas(dsl, hecho, asiento, lineas, moneda, correlacion);
        Pata sale = patas.stream()
                .filter(p -> "DEBITO".equals(p.sentido()))
                .findFirst()
                .orElseThrow();
        var deDonde = cuentas.ver(dsl, sale.cuentaId()).orElseThrow();
        if (sale.monto().esMayorQue(deDonde.disponible()) && !deDonde.permiteNegativo()) {
            // Puede faltar una cuota o una cobertura, que viajan por otro tema: se reintenta y, si no llega, queda en
            // la
            // cola muerta.
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 1),
                    "La billetera de donde sale no tiene esa plata todavia: se reintenta.",
                    Map.of("hecho", hecho.name(), "origenId", asiento.origenId().toString()));
        }

        UUID transaccionId = libro.registrarVinculada(
                dsl,
                UUID.randomUUID(),
                hecho.tipoDeTransaccion(),
                hecho.origenDeTransaccion(),
                asiento.origenId(),
                "API",
                sale.monto(),
                clave,
                sinTitular,
                patas,
                new Vinculos(Optional.of(asiento.grupoId()), asientoId),
                OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC));
        return new Salida(Resultado.APLICADA, Optional.of(transaccionId), asientoId);
    }

    private static ContextoSesion contexto(UUID correlacion) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
    }
}
