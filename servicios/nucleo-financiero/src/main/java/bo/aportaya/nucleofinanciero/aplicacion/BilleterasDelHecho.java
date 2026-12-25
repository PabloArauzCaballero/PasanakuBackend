package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.AsientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio.MovimientoExistente;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Que billeteras mueve cada hecho, segun las lineas de su asiento, y en que orden se bloquean. */
@Component
public class BilleterasDelHecho {

    private final CuentaBilleteraRepositorio cuentas;
    private final DestinoRepositorio destinos;
    private final CuentaContableRepositorio plan;
    private final CuentasLogicas logicas;
    private final Outbox outbox;
    private final Reloj reloj;
    private final UUID cuentaPuenteDeCustodia;

    public BilleterasDelHecho(
            CuentaBilleteraRepositorio cuentas,
            DestinoRepositorio destinos,
            CuentaContableRepositorio plan,
            CuentasLogicas logicas,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.custodia.cuenta-puente}") UUID cuentaPuenteDeCustodia) {
        this.cuentas = cuentas;
        this.destinos = destinos;
        this.plan = plan;
        this.logicas = logicas;
        this.outbox = outbox;
        this.reloj = reloj;
        this.cuentaPuenteDeCustodia = cuentaPuenteDeCustodia;
    }

    /**
     * Las billeteras ANTES que el asiento, y en orden de identificador, como el aporte y el reembolso: el asiento bloquea las
     * cuentas del plan, y tomarlas al reves traba este hecho con un reembolso simultaneo del mismo grupo.
     */
    void bloquear(DSLContext dsl, UUID grupoId, Moneda moneda) {
        Stream.of(
                        destinos.cuentaDeGrupoEn(dsl, grupoId, moneda.name()),
                        destinos.cuentaDelFondoDelGrupoEn(dsl, grupoId, moneda.name()),
                        Optional.of(cuentaPuenteDeCustodia))
                .flatMap(Optional::stream)
                .distinct()
                .sorted()
                .forEach(id -> cuentas.bloquear(dsl, id));
    }

    /**
     * Las patas de billetera del hecho. La entrega: cada linea es una billetera. La cobertura: el asiento suma ademas la deuda
     * del moroso con el fondo, que no es plata que se mueva; lo que se mueve es lo que entra al pozo, y sale del fondo.
     */
    List<Pata> patas(
            DSLContext dsl,
            HechoConBilletera hecho,
            AsientoExistente asiento,
            List<MovimientoExistente> lineas,
            Moneda moneda,
            UUID correlacion) {
        String glosa = (hecho == HechoConBilletera.ENTREGA ? "Entrega del pozo " : "Cobertura del fondo ")
                + asiento.origenId();
        List<Pata> patas = new ArrayList<>();
        for (MovimientoExistente linea : lineas) {
            boolean sale = linea.debe().signum() > 0;
            Dinero monto = Dinero.de(sale ? linea.debe() : linea.haber(), moneda);
            if (hecho == HechoConBilletera.ENTREGA) {
                UUID billetera = deLaEntrega(dsl, linea.cuentaId(), sale, asiento, moneda, correlacion);
                patas.add(sale ? Pata.debito(billetera, monto, glosa) : Pata.credito(billetera, monto, glosa));
            } else if (!sale && es(dsl, "POZO_DEL_GRUPO", moneda, linea.cuentaId())) {
                patas.add(Pata.debito(delFondo(dsl, asiento, moneda, correlacion), monto, glosa));
                patas.add(Pata.credito(delGrupo(dsl, asiento, moneda), monto, glosa));
            }
        }
        if (patas.isEmpty()) {
            throw sinBilletera(asiento);
        }
        return patas;
    }

    /** El pozo es la billetera del grupo, el neto sale de la custodia y la reposicion va al fondo. */
    private UUID deLaEntrega(
            DSLContext dsl, UUID cuentaId, boolean sale, AsientoExistente asiento, Moneda moneda, UUID correlacion) {
        if (sale && es(dsl, "POZO_GRUPO", moneda, cuentaId)) {
            return delGrupo(dsl, asiento, moneda);
        }
        if (!sale && es(dsl, "DESEMBOLSO_CONFIRMADO", moneda, cuentaId)) {
            return cuentaPuenteDeCustodia;
        }
        if (!sale && es(dsl, "FONDO_DE_GARANTIA", moneda, cuentaId)) {
            return delFondo(dsl, asiento, moneda, correlacion);
        }
        throw sinBilletera(asiento);
    }

    private UUID delGrupo(DSLContext dsl, AsientoExistente asiento, Moneda moneda) {
        return destinos.cuentaDeGrupoEn(dsl, asiento.grupoId(), moneda.name())
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(12, 2),
                        "El grupo no tiene billetera en " + moneda + ".",
                        Map.of("origenId", asiento.origenId().toString())));
    }

    private UUID delFondo(DSLContext dsl, AsientoExistente asiento, Moneda moneda, UUID correlacion) {
        AperturaDelFondoDelGrupo.siFalta(dsl, destinos, cuentas, outbox, reloj, asiento.grupoId(), moneda, correlacion);
        return destinos.cuentaDelFondoDelGrupoEn(dsl, asiento.grupoId(), moneda.name())
                .orElseThrow();
    }

    private static ErrorDeNegocio sinBilletera(AsientoExistente asiento) {
        return new ErrorDeNegocio(
                CodigoError.de(24, 2),
                "Una linea del asiento no corresponde a ninguna billetera: no se mueve plata a ciegas.",
                Map.of("origenId", asiento.origenId().toString()));
    }

    private boolean es(DSLContext dsl, String logica, Moneda moneda, UUID cuentaId) {
        return logicas.codigoDe(logica, moneda)
                .flatMap(codigo -> plan.porCodigo(dsl, codigo))
                .filter(c -> c.id().equals(cuentaId))
                .isPresent();
    }
}
