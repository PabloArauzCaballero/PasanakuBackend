package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro.Cuenta;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro.NoVerificable;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro.SinCuenta;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRetiros;
import bo.aportaya.nucleofinanciero.infraestructura.DestinoDeCobroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-11 · lo que se resuelve ANTES de retener: que haya quien pague y que el destino sea la cuenta de cobro propia,
 * verificada y pasado su enfriamiento.
 *
 * <p>Va antes del segundo factor: la evidencia es de un solo uso, y gastarla en un retiro que no podia salir obliga a la
 * persona a autenticarse de nuevo. La pregunta a {@code entregas} va fuera de toda transaccion (invariante 6); despues se
 * espeja lo contestado y CU-11 vuelve a exigir las mismas condiciones con la billetera bloqueada, y la base otra vez.
 *
 * <p>Supuesto registrado (A1 del plan de E1, sin confirmar): la cuenta de retiro es la misma que la de cobro.
 */
@Service
public class PreparacionDeRetiro {

    private static final Logger BITACORA = LoggerFactory.getLogger(PreparacionDeRetiro.class);

    private final Datos datos;
    private final TransactionTemplate escritura;
    private final CuentaDeCobro cuentaDeCobro;
    private final ProveedorDeRetiros proveedor;
    private final DestinoDeCobroRepositorio destinos;
    private final Reloj reloj;

    public PreparacionDeRetiro(
            Datos datos,
            PlatformTransactionManager transacciones,
            CuentaDeCobro cuentaDeCobro,
            ProveedorDeRetiros proveedor,
            DestinoDeCobroRepositorio destinos,
            Reloj reloj) {
        this.datos = datos;
        this.escritura = new TransactionTemplate(transacciones);
        this.cuentaDeCobro = cuentaDeCobro;
        this.proveedor = proveedor;
        this.destinos = destinos;
        this.reloj = reloj;
    }

    /** Deja el destino listo para CU-11 o rechaza sin haber retenido nada. */
    public void exigir(UUID destinoId, Moneda moneda, ContextoSesion ctx) {
        if (!proveedor.habilitado()) {
            // Retener sin nadie que pague deja el saldo inmovilizado sin fecha: se dice que no antes.
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 15), "Los retiros todavia no estan disponibles. Tu saldo no se toco.");
        }
        Cuenta cuenta =
                switch (cuentaDeCobro.deQuienPide()) {
                    case NoVerificable nv -> {
                        BITACORA.warn("CU-11 cuenta de cobro no verificable: causa={}", nv.causa());
                        throw new ErrorDeNegocio(
                                CodigoError.de(11, 18),
                                "No pudimos confirmar tu cuenta de cobro en este momento. Tu saldo no se toco:"
                                        + " volve a intentar en unos minutos.");
                    }
                    case SinCuenta sc ->
                        throw new ErrorDeNegocio(
                                CodigoError.de(11, 4), "Registra tu cuenta de cobro en el perfil para poder retirar.");
                    case Cuenta c -> c;
                };
        if (!cuenta.id().equals(destinoId)) {
            throw new ErrorDeNegocio(CodigoError.de(11, 4), "Solo se retira hacia tu propia cuenta de cobro.");
        }
        if (!cuenta.moneda().equals(moneda.name())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 4), "Tu cuenta de cobro es en " + cuenta.moneda() + ", no en " + moneda + ".");
        }
        var ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        if (!cuenta.verificada()) {
            throw new ErrorDeNegocio(CodigoError.de(11, 3), "Tu cuenta de cobro todavia no esta verificada.");
        }
        if (cuenta.enEspera(ahora)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(11, 3),
                    "Tu cuenta de cobro es reciente: todavia no paso su espera de seguridad.",
                    // Para que la app diga desde cuando se puede, en hora de La Paz.
                    Map.of(
                            "disponibleDesde",
                            cuenta.disponibleDesde().orElseThrow().toInstant().toString()));
        }
        boolean propio = Boolean.TRUE.equals(escritura.execute(
                t -> datos.conContexto(ctx, dsl -> destinos.espejar(dsl, ctx.usuarioId(), cuenta, ahora))));
        if (!propio) {
            throw new ErrorDeNegocio(CodigoError.de(11, 4), "Solo se retira hacia tu propia cuenta de cobro.");
        }
    }
}
