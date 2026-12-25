package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.AsientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.MovimientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.EntregasSinBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code entregas.desembolso_acreditado}: el pozo salio hacia el beneficiario. Escribe el asiento y, en la MISMA
 * transaccion, saca esa plata de la billetera del grupo.
 *
 * <p>Antes solo se escribia el asiento: el mayor bajaba y la billetera del grupo seguia diciendo que la plata estaba. Con ese
 * saldo de mas, un reembolso posterior se pagaba con dinero que ya habia salido.
 *
 * <p>Las patas se leen de las lineas del asiento, no del evento: es lo que permite completar una entrega vieja, que tiene su
 * asiento y no su movimiento, sin inventar ni editar nada.
 */
@Service
public class ConsumoDeEntregas {

    public static final String TIPO_DE_EVENTO = "entregas.desembolso_acreditado";

    static final String TIPO_TRANSACCION = "ENTREGA_DE_FONDO";
    static final String ORIGEN_TRANSACCION = "ENTREGA_FONDO";
    private static final String ORIGEN_ASIENTO = "ENTREGA";

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e7");

    public enum Resultado {
        APLICADA,
        /** Esa entrega ya salio de la billetera, aunque el evento sea otro. */
        YA_APLICADA,
        /** Evento anterior al campo {@code grupoId}: se asienta igual, pero no se sabe de que billetera sale. */
        SIN_GRUPO
    }

    public record Salida(Resultado resultado, Optional<UUID> transaccionId, Optional<UUID> asientoId) {}

    private final Datos datos;
    private final ConsumoDeAsientos asentar;
    private final AsientoRepositorio asientos;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;
    private final CuentaBilleteraRepositorio cuentas;
    private final DestinoRepositorio destinos;
    private final EntregasSinBilleteraRepositorio pendientes;
    private final LibroDeBilletera libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final UUID cuentaPuenteDeCustodia;

    public ConsumoDeEntregas(
            Datos datos,
            ConsumoDeAsientos asentar,
            AsientoRepositorio asientos,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas,
            CuentaBilleteraRepositorio cuentas,
            DestinoRepositorio destinos,
            EntregasSinBilleteraRepositorio pendientes,
            LibroDeBilletera libro,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.custodia.cuenta-puente}") UUID cuentaPuenteDeCustodia) {
        this.datos = datos;
        this.asentar = asentar;
        this.asientos = asientos;
        this.plan = plan;
        this.logicas = logicas;
        this.cuentas = cuentas;
        this.destinos = destinos;
        this.pendientes = pendientes;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cuentaPuenteDeCustodia = cuentaPuenteDeCustodia;
    }

    @Transactional
    public Salida procesar(EventoRecibido evento) {
        UUID entregaId = entregaDe(evento);
        return datos.conContexto(contexto(evento.correlationId()), dsl -> {
            // El mismo desembolso con otro eventoId tampoco deja un segundo asiento: manda la entrega, no el mensaje.
            asientos.bloquearOrigen(dsl, ORIGEN_ASIENTO, entregaId);
            grupoDe(evento).ifPresent(grupo -> bloquearBilleteras(dsl, grupo, monedaDe(evento)));
            var previo = asientos.originalSinReversar(dsl, ORIGEN_ASIENTO, entregaId);
            UUID asientoId = previo.or(() -> asentar.procesar(evento).asientoId())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(24, 7),
                            "El desembolso acreditado no trae un asiento que registrar.",
                            Map.of("entregaId", entregaId.toString())));
            return mover(dsl, asientoId, evento.correlationId());
        });
    }

    /** Las entregas que tienen asiento y no movimiento de billetera: las anteriores a este consumo. */
    @Transactional(readOnly = true)
    public List<UUID> sinBilletera(int limite) {
        return datos.conContexto(contexto(UUID.randomUUID()), dsl -> pendientes.asientos(dsl, limite));
    }

    /** Completa una de ellas a partir de su asiento. Repetirla no vuelve a mover la plata. */
    @Transactional
    public Salida completar(UUID asientoId) {
        UUID correlacion = UUID.randomUUID();
        return datos.conContexto(contexto(correlacion), dsl -> mover(dsl, asientoId, correlacion));
    }

    private Salida mover(DSLContext dsl, UUID asientoId, UUID correlacion) {
        AsientoExistente asiento = asientos.porId(dsl, asientoId).orElseThrow();
        String clave = "entrega-acreditada:" + asiento.origenId();
        Optional<UUID> sinTitular = Optional.empty();
        libro.bloquearIdempotencia(dsl, sinTitular, ORIGEN_TRANSACCION, clave);
        var previa = libro.porClaveIdempotencia(dsl, sinTitular, ORIGEN_TRANSACCION, clave);
        if (previa.isPresent()) {
            return new Salida(Resultado.YA_APLICADA, previa, Optional.of(asientoId));
        }
        if (asiento.grupoId() == null) {
            return new Salida(Resultado.SIN_GRUPO, Optional.empty(), Optional.of(asientoId));
        }

        List<MovimientoExistente> lineas = asientos.movimientosDe(dsl, asientoId);
        Moneda moneda = Moneda.valueOf(lineas.get(0).moneda());
        bloquearBilleteras(dsl, asiento.grupoId(), moneda);
        String glosa = "Entrega del pozo " + asiento.origenId();
        List<Pata> patas = new ArrayList<>();
        for (MovimientoExistente linea : lineas) {
            boolean sale = linea.debe().signum() > 0;
            Dinero monto = Dinero.de(sale ? linea.debe() : linea.haber(), moneda);
            UUID billetera = billeteraDe(dsl, linea.cuentaId(), sale, asiento, moneda, correlacion);
            patas.add(sale ? Pata.debito(billetera, monto, glosa) : Pata.credito(billetera, monto, glosa));
        }

        Pata delGrupo = patas.stream()
                .filter(p -> "DEBITO".equals(p.sentido()))
                .findFirst()
                .orElseThrow();
        var grupo = cuentas.ver(dsl, delGrupo.cuentaId()).orElseThrow();
        if (delGrupo.monto().esMayorQue(grupo.disponible()) && !grupo.permiteNegativo()) {
            // Puede faltar aplicar una cuota que viaja por otro tema: se reintenta y, si no llega, queda en la cola
            // muerta.
            throw new ErrorDeNegocio(
                    CodigoError.de(12, 1),
                    "La billetera del grupo no tiene el pozo que ya se entrego: se reintenta.",
                    Map.of("entregaId", asiento.origenId().toString()));
        }

        UUID transaccionId = libro.registrarVinculada(
                dsl,
                UUID.randomUUID(),
                TIPO_TRANSACCION,
                ORIGEN_TRANSACCION,
                asiento.origenId(),
                "API",
                delGrupo.monto(),
                clave,
                sinTitular,
                patas,
                new Vinculos(Optional.of(asiento.grupoId()), Optional.of(asientoId)),
                OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC));
        return new Salida(Resultado.APLICADA, Optional.of(transaccionId), Optional.of(asientoId));
    }

    /**
     * Las billeteras ANTES que el asiento, y en orden de identificador, como el aporte y el reembolso: el asiento bloquea las
     * cuentas del plan, y tomarlas al reves traba esta entrega con un reembolso simultaneo del mismo grupo.
     */
    private void bloquearBilleteras(DSLContext dsl, UUID grupoId, Moneda moneda) {
        Stream.of(
                        destinos.cuentaDeGrupoEn(dsl, grupoId, moneda.name()),
                        destinos.cuentaDelFondoDelGrupoEn(dsl, grupoId, moneda.name()),
                        Optional.of(cuentaPuenteDeCustodia))
                .flatMap(Optional::stream)
                .distinct()
                .sorted()
                .forEach(id -> cuentas.bloquear(dsl, id));
    }

    /** La billetera que corresponde a una linea: el pozo es la del grupo, el neto sale de la custodia y la reposicion va al fondo. */
    private UUID billeteraDe(
            DSLContext dsl, UUID cuentaId, boolean sale, AsientoExistente asiento, Moneda moneda, UUID correlacion) {
        if (sale && es(dsl, "POZO_GRUPO", moneda, cuentaId)) {
            return destinos.cuentaDeGrupoEn(dsl, asiento.grupoId(), moneda.name())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(12, 2),
                            "El grupo no tiene billetera en " + moneda + ".",
                            Map.of("entregaId", asiento.origenId().toString())));
        }
        if (!sale && es(dsl, "DESEMBOLSO_CONFIRMADO", moneda, cuentaId)) {
            return cuentaPuenteDeCustodia;
        }
        if (!sale && es(dsl, "FONDO_DE_GARANTIA", moneda, cuentaId)) {
            AperturaDelFondoDelGrupo.siFalta(
                    dsl, destinos, cuentas, outbox, reloj, asiento.grupoId(), moneda, correlacion);
            return destinos.cuentaDelFondoDelGrupoEn(dsl, asiento.grupoId(), moneda.name())
                    .orElseThrow();
        }
        throw new ErrorDeNegocio(
                CodigoError.de(24, 2),
                "Una linea de la entrega no corresponde a ninguna billetera: no se mueve plata a ciegas.",
                Map.of("entregaId", asiento.origenId().toString()));
    }

    private boolean es(DSLContext dsl, String logica, Moneda moneda, UUID cuentaId) {
        return logicas.codigoDe(logica, moneda)
                .flatMap(codigo -> plan.porCodigo(dsl, codigo))
                .filter(c -> c.id().equals(cuentaId))
                .isPresent();
    }

    private static UUID entregaDe(EventoRecibido evento) {
        try {
            return UUID.fromString(
                    evento.carga().path("asiento").path("origenId").asText());
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El desembolso acreditado no dice de que entrega es.");
        }
    }

    /** Vacio en los eventos anteriores al campo. */
    private static Optional<UUID> grupoDe(EventoRecibido evento) {
        var grupo = evento.carga().path("grupoId");
        try {
            return grupo.isTextual() ? Optional.of(UUID.fromString(grupo.asText())) : Optional.empty();
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El desembolso acreditado no trae un grupo valido.");
        }
    }

    private static Moneda monedaDe(EventoRecibido evento) {
        try {
            return Moneda.valueOf(evento.carga()
                    .path("asiento")
                    .path("partidas")
                    .path(0)
                    .path("moneda")
                    .asText());
        } catch (IllegalArgumentException ilegible) {
            throw new ErrorDeNegocio(CodigoError.de(24, 7), "El desembolso acreditado no trae una moneda valida.");
        }
    }

    private static ContextoSesion contexto(UUID correlacion) {
        return ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
    }
}
