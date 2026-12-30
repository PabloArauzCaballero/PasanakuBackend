package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.RepartoDeLoRecuperado;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio.Original;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-245 · quien esperaba el reverso cobra A MEDIDA QUE SE RECUPERA: cada pago recuperado entra a su saldo, con su asiento
 * (D por devolver / H saldo de las personas) y en la misma transaccion que lo autoriza. La empresa no adelanta nada.
 *
 * <p>Lo que no se puede entregar (apagado, sin destinatario o billetera inactiva) no impide registrar lo cobrado: queda en
 * la cuenta por devolver, se avisa en el log y lo retoma {@link EntregarLoPendiente}.
 *
 * <p>APAGADO por omision. Encendido sin las cuentas de Contabilidad o sin el aviso previo, el servicio no arranca.
 */
@Component
public class EntregaDeLoRecuperado {

    private static final Logger LOG = LoggerFactory.getLogger(EntregaDeLoRecuperado.class);
    private static final String CLAVE = "restitucion-entrega:";

    private final boolean habilitado;
    private final UUID puente;
    private final CuentasLogicas cuentas;
    private final ReversoRepositorio reversos;
    private final CuentaBilleteraRepositorio billeteras;
    private final AporteAplicadoRepositorio aportes;
    private final CU24RegistrarAsiento mayor;
    private final LibroDeBilletera libro;

    public EntregaDeLoRecuperado(
            @Value("${aportaya.restituciones.devolver.habilitado}") boolean habilitado,
            @Value("${aportaya.restituciones.aviso-previo.habilitado}") boolean avisoPrevio,
            @Value("${aportaya.custodia.cuenta-puente}") UUID puente,
            CuentasLogicas cuentas,
            ReversoRepositorio reversos,
            CuentaBilleteraRepositorio billeteras,
            AporteAplicadoRepositorio aportes,
            CU24RegistrarAsiento mayor,
            LibroDeBilletera libro) {
        this.habilitado = habilitado;
        this.puente = puente;
        this.cuentas = cuentas;
        this.reversos = reversos;
        this.billeteras = billeteras;
        this.aportes = aportes;
        this.mayor = mayor;
        this.libro = libro;
        if (habilitado && !avisoPrevio) {
            throw new IllegalStateException(
                    "No arranca: entregar lo recuperado esta encendido y el aviso previo al deudor esta apagado.");
        }
        if (habilitado) {
            for (var logica : List.of(
                    AsientoDeRestitucion.COBRADA, AsientoDeRestitucion.POR_DEVOLVER, ConsumoDeAportes.SALDO_USUARIOS)) {
                if (cuentas.codigoDe(logica, Moneda.BOB).isEmpty()) {
                    throw new IllegalStateException(
                            "No arranca: entregar lo recuperado esta encendido y falta la cuenta " + "contable de "
                                    + logica + " en BOB.");
                }
            }
        }
    }

    /** Si ya se le entrego a alguien, corregir el acto dejaria la plata dos veces: eso se resuelve aparte. */
    boolean habilitado() {
        return habilitado;
    }

    void exigirNoEntregado(DSLContext dsl, UUID actoId) {
        if (Datos.comoSistema(dsl, () -> libro.porClaveIdempotencia(dsl, Optional.empty(), "AJUSTE", CLAVE + actoId)
                .isPresent())) {
            throw noSePuede("Ese pago ya se le entrego a quien lo esperaba: no se corrige desde aca.");
        }
    }

    /** Que paso con un acto: entregado, o por que sigue pendiente. */
    public enum Resultado {
        ENTREGADO,
        APAGADO,
        SIN_DESTINATARIO,
        BILLETERA_INACTIVA
    }

    Resultado entregar(
            DSLContext dsl, ActoDeRestitucion acto, UUID originalId, ContextoSesion ctx, OffsetDateTime ahora) {
        // Las billeteras y sus movimientos solo los ve el sistema (politicas de fila); quien autoriza ya fue validado.
        var resultado = !habilitado
                ? Resultado.APAGADO
                : Datos.comoSistema(dsl, () -> acreditar(dsl, acto, originalId, ctx, ahora));
        if (resultado != Resultado.ENTREGADO) {
            LOG.warn("CU-245 · acto {}: lo recuperado queda por entregar ({})", acto.id(), resultado);
        }
        return resultado;
    }

    /** Las billeteras de las que salio la plata (la de custodia no es de nadie), con cuanto puso cada una. */
    private Map<UUID, Dinero> quienEsperaba(DSLContext dsl, Original original) {
        Map<UUID, Dinero> puso = original.patas().stream()
                .filter(p -> "DEBITO".equals(p.sentido()) && !p.cuentaId().equals(puente))
                .collect(Collectors.toMap(p -> p.cuentaId(), p -> p.monto(), Dinero::mas));
        if (puso.isEmpty() && "OBLIGACION_APORTE".equals(original.origenTipo())) {
            // Una cuota por QR salio de la custodia: la esperaba quien la pago.
            return aportes.billeteraDelTitular(dsl, original.id())
                    .map(c -> Map.of(c, original.montoTotal()))
                    .orElse(Map.of());
        }
        return puso;
    }

    private Resultado acreditar(
            DSLContext dsl, ActoDeRestitucion acto, UUID originalId, ContextoSesion ctx, OffsetDateTime ahora) {
        var monto = acto.monto();
        var original = reversos.original(dsl, originalId).orElseThrow();
        if (original.patas().isEmpty()) {
            throw noSePuede("No se ve el movimiento original: no se puede saber quien esperaba esa plata.");
        }
        var puso = quienEsperaba(dsl, original);
        if (puso.isEmpty()) {
            return Resultado.SIN_DESTINATARIO;
        }
        var partes = RepartoDeLoRecuperado.repartir(monto, puso);
        if (partes.keySet().stream()
                .anyMatch(c -> !billeteras.ver(dsl, c).orElseThrow().operativa())) {
            return Resultado.BILLETERA_INACTIVA;
        }

        String porDevolver = cuentas.codigoDe(AsientoDeRestitucion.POR_DEVOLVER, monto.moneda())
                .orElseThrow(() -> noSePuede("Falta la cuenta contable en esa moneda."));
        String personas = cuentas.codigoDe(ConsumoDeAportes.SALDO_USUARIOS, monto.moneda())
                .orElseThrow(() -> noSePuede("Falta la cuenta contable en esa moneda."));
        UUID transaccionId = UUID.randomUUID();
        String glosa = "Entrega de lo recuperado, acto " + acto.id();
        var asiento = mayor.ejecutar(
                dsl,
                new EntradaAsiento(
                        OrigenAsiento.PAGO,
                        transaccionId,
                        List.of(
                                new Partida(porDevolver, monto.monto(), BigDecimal.ZERO, monto.moneda()),
                                new Partida(personas, BigDecimal.ZERO, monto.monto(), monto.moneda())),
                        glosa,
                        Optional.empty()),
                ctx);
        List<Pata> patas = new ArrayList<>();
        patas.add(Pata.debito(puente, monto, glosa));
        partes.forEach((cuenta, parte) -> patas.add(Pata.credito(cuenta, parte, glosa)));
        libro.registrarVinculada(
                dsl,
                transaccionId,
                // No es DEVOLUCION: no devuelve otra vez el movimiento original (R-BIL-51 lo contaria dos veces).
                "AJUSTE_OPERATIVO",
                "AJUSTE",
                acto.id(),
                "API",
                monto,
                CLAVE + acto.id(),
                Optional.empty(),
                patas,
                new Vinculos(Optional.empty(), Optional.of(asiento.asientoId())),
                ahora);
        return Resultado.ENTREGADO;
    }

    private static ErrorDeNegocio noSePuede(String porQue) {
        return new ErrorDeNegocio(CodigoError.de(245, 9), porQue);
    }
}
