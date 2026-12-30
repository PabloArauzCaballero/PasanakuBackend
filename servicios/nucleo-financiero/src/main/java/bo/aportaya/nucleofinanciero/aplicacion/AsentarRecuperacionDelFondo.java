package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Modelo A · lo que el moroso le paga al fondo ({@code garantia.deuda_abonada}): el asiento que propone el evento y, en la
 * MISMA transaccion, la plata sale de la custodia a la billetera del fondo de ese grupo. Una vez por pago y deuda.
 *
 * <p>Aparte de {@link AsentarConBilletera}: su trabajo de completar hechos viejos busca asientos por tipo de origen, y el
 * de este ({@code COBRO_CXC}) lo comparten cobros que no son del fondo.
 */
@Service
public class AsentarRecuperacionDelFondo {

    public static final String EVENTO = "garantia.deuda_abonada";

    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e9");

    private final Datos datos;
    private final ConsumoDeAsientos asentar;
    private final CuentaBilleteraRepositorio cuentas;
    private final DestinoRepositorio destinos;
    private final LibroDeBilletera libro;
    private final Outbox outbox;
    private final Reloj reloj;
    private final UUID cuentaPuenteDeCustodia;

    public AsentarRecuperacionDelFondo(
            Datos datos,
            ConsumoDeAsientos asentar,
            CuentaBilleteraRepositorio cuentas,
            DestinoRepositorio destinos,
            LibroDeBilletera libro,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.custodia.cuenta-puente}") UUID cuentaPuenteDeCustodia) {
        this.datos = datos;
        this.asentar = asentar;
        this.cuentas = cuentas;
        this.destinos = destinos;
        this.libro = libro;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cuentaPuenteDeCustodia = cuentaPuenteDeCustodia;
    }

    @Transactional
    public ConsumoDeAsientos.Resultado procesar(EventoRecibido evento) {
        UUID grupo = LecturaDelHecho.grupo(evento).orElseThrow(() -> ilegible("no dice de que grupo es"));
        Moneda moneda = LecturaDelHecho.moneda(evento);
        String clave = "deuda-abonada:" + texto(evento, "pagoId") + ":" + texto(evento, "deudaId");
        Dinero monto = Dinero.de(texto(evento, "monto"), moneda);
        var ctx = ContextoSesion.deSistema(
                PROCESO, new Traza(evento.correlationId().toString()));
        return datos.conContexto(ctx, dsl -> {
            AperturaDelFondoDelGrupo.siFalta(
                    dsl, destinos, cuentas, outbox, reloj, grupo, moneda, evento.correlationId());
            UUID fondo =
                    destinos.cuentaDelFondoDelGrupoEn(dsl, grupo, moneda.name()).orElseThrow();
            // Las billeteras antes que el asiento y en orden, como los demas hechos.
            java.util.stream.Stream.of(cuentaPuenteDeCustodia, fondo).sorted().forEach(id -> cuentas.bloquear(dsl, id));
            Optional<UUID> sinTitular = Optional.empty();
            libro.bloquearIdempotencia(dsl, sinTitular, "AJUSTE", clave);
            if (dsl.fetchOne(
                            "SELECT 1 FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?", clave)
                    != null) {
                // Otro mensaje del mismo pago: ni segundo asiento ni segundo movimiento.
                asentar.anotarAtendido(dsl, evento);
                return ConsumoDeAsientos.Resultado.DUPLICADO;
            }
            var salida = asentar.procesar(evento);
            if (salida.resultado() != ConsumoDeAsientos.Resultado.REGISTRADO) {
                return salida.resultado();
            }
            libro.registrarVinculada(
                    dsl,
                    UUID.randomUUID(),
                    "REPOSICION_GARANTIA",
                    "AJUSTE",
                    UUID.fromString(texto(evento, "deudaId")),
                    "API",
                    monto,
                    clave,
                    sinTitular,
                    List.of(
                            Pata.debito(cuentaPuenteDeCustodia, monto, "Pago de la deuda con el fondo"),
                            Pata.credito(fondo, monto, "Pago de la deuda con el fondo")),
                    new Vinculos(Optional.of(grupo), salida.asientoId()),
                    OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC));
            return ConsumoDeAsientos.Resultado.REGISTRADO;
        });
    }

    private static String texto(EventoRecibido evento, String campo) {
        var nodo = evento.carga().path(campo);
        if (!nodo.isTextual() || nodo.asText().isBlank()) {
            throw ilegible("no trae " + campo);
        }
        return nodo.asText();
    }

    private static ErrorDeNegocio ilegible(String detalle) {
        return new ErrorDeNegocio(CodigoError.de(24, 7), "El pago de la deuda " + detalle + ".");
    }
}
