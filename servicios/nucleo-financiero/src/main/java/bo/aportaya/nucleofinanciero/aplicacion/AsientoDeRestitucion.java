package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento.EntradaAsiento;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.dominio.Partida;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-245 · el asiento de lo recuperado y el de la perdida. Con que cuentas lo dice Contabilidad ({@link CuentasLogicas}, sin valor
 * por omision): mientras no lo diga, ese acto no se puede pedir. Se debita lo que entro o lo que se perdio, y se acredita lo que se le
 * sigue debiendo a quien esperaba el reverso. No toca ninguna billetera.
 *
 * <p>Que la empresa asuma una perdida tiene, ademas, su propia llave, apagada en todos los entornos: con las cuentas cargadas no alcanza.
 */
@Component
class AsientoDeRestitucion {

    static final String COBRADA = "RESTITUCION_COBRADA";
    static final String PERDIDA = "RESTITUCION_PERDIDA";
    static final String POR_DEVOLVER = "RESTITUCION_POR_DEVOLVER";

    private final CuentasLogicas cuentas;
    private final CU24RegistrarAsiento cu24;
    private final boolean perdidaHabilitada;

    AsientoDeRestitucion(
            CuentasLogicas cuentas,
            CU24RegistrarAsiento cu24,
            @Value("${aportaya.restituciones.asumir-perdida.habilitado}") boolean perdidaHabilitada) {
        this.cuentas = cuentas;
        this.cu24 = cu24;
        this.perdidaHabilitada = perdidaHabilitada;
    }

    /** Un acuerdo pide las cuentas de sus pagos: sin ellas quedaria firmado y sin poder registrar ninguno. */
    boolean definido(Tipo tipo, Moneda moneda) {
        return (tipo != Tipo.ASUMIDA || perdidaHabilitada) && tieneCuentas(tipo, moneda);
    }

    private boolean tieneCuentas(Tipo tipo, Moneda moneda) {
        return tipo == Tipo.CORRECCION
                || cuentas.codigoDe(tipo == Tipo.ASUMIDA ? PERDIDA : COBRADA, moneda)
                                .isPresent()
                        && cuentas.codigoDe(POR_DEVOLVER, moneda).isPresent();
    }

    void exigirDefinido(Tipo tipo, Moneda moneda) {
        if (tipo == Tipo.ASUMIDA && !perdidaHabilitada) {
            throw new ErrorDeNegocio(
                    CodigoError.de(245, 8), "Asumir la perdida no esta habilitado. No se guardo nada.");
        }
        if (!tieneCuentas(tipo, moneda)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(245, 5),
                    "Contabilidad todavia no definio con que cuentas se registra. No se guardo nada.");
        }
    }

    UUID escribir(DSLContext dsl, ActoDeRestitucion acto, ContextoSesion ctx) {
        var moneda = acto.monto().moneda();
        exigirDefinido(acto.tipo(), moneda);
        BigDecimal monto = acto.monto().monto();
        String debe = cuentas.codigoDe(acto.tipo() == Tipo.ASUMIDA ? PERDIDA : COBRADA, moneda)
                .orElseThrow();
        String haber = cuentas.codigoDe(POR_DEVOLVER, moneda).orElseThrow();
        return cu24.ejecutar(
                        dsl,
                        new EntradaAsiento(
                                OrigenAsiento.AJUSTE,
                                acto.id(),
                                List.of(
                                        new Partida(debe, monto, BigDecimal.ZERO, moneda),
                                        new Partida(haber, BigDecimal.ZERO, monto, moneda)),
                                (acto.tipo() == Tipo.ASUMIDA ? "Perdida asumida" : "Restitucion cobrada") + ", reverso "
                                        + acto.reversoId()),
                        ctx)
                .asientoId();
    }

    UUID corregir(DSLContext dsl, UUID asientoId, String motivo, ContextoSesion ctx) {
        return cu24.reversar(dsl, asientoId, "CU-245 " + motivo, ctx).asientoId();
    }
}
