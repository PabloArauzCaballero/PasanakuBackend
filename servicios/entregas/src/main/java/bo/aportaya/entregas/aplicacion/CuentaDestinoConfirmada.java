package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.EntradaRegistro;
import bo.aportaya.entregas.aplicacion.CU18RegistrarCuentaDestino.SalidaRegistro;
import bo.aportaya.entregas.dominio.CuentaEnmascarada;
import bo.aportaya.entregas.dominio.LigaduraDeCuenta;
import bo.aportaya.entregas.dominio.puertos.SegundoFactorDeCuenta;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio.Cuenta;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-18 · {@link CU18RegistrarCuentaDestino} con el segundo factor de la persona. Quien tiene solo la sesion no puede desviar el
 * cobro: registrar una cuenta y elegir en cual se cobra se confirman viendo cual es.
 *
 * <p>El interruptor solo perdona que FALTE, y solo en perfiles de prueba, mientras la app no la manda. Es transitorio.
 */
@Service
public class CuentaDestinoConfirmada {

    private static final Logger BITACORA = LoggerFactory.getLogger(CuentaDestinoConfirmada.class);

    /** Lo que hay que confirmar, y si hace falta: repetir lo que ya esta no cambia nada. */
    public record PorConfirmar(
            String numeroEnmascarado, String entidad, boolean hayQueConfirmar, LigaduraDeCuenta ligadura) {}

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final CuentaDestinoRepositorio cuentas;
    private final CU18RegistrarCuentaDestino cu18;
    private final SegundoFactorDeCuenta segundoFactor;
    private final String pimienta;
    private final int versionLlave;
    private final boolean exigir;

    public CuentaDestinoConfirmada(
            Datos datos,
            PlatformTransactionManager transacciones,
            CuentaDestinoRepositorio cuentas,
            CU18RegistrarCuentaDestino cu18,
            SegundoFactorDeCuenta segundoFactor,
            @Value("${aportaya.seguridad.pimienta}") String pimienta,
            @Value("${aportaya.seguridad.version-llave}") int versionLlave,
            @Value("${aportaya.cuentas.exigir-segundo-factor:true}") boolean exigir,
            MeterRegistry medidor) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.cuentas = cuentas;
        this.cu18 = cu18;
        this.segundoFactor = segundoFactor;
        this.pimienta = pimienta;
        this.versionLlave = versionLlave;
        this.exigir = exigir;
        Gauge.builder("segundo_factor_exigido", () -> exigir ? 1 : 0)
                .description("1 si el acto exige segundo factor; 0 si el interruptor de convivencia esta apagado")
                .tag("acto", LigaduraDeCuenta.PROPOSITO)
                .register(medidor);
        if (!exigir) {
            BITACORA.warn("SEGUNDO FACTOR APAGADO para registrar o cambiar la cuenta destino: se admite sin confirmar."
                    + " Solo por convivencia de versiones en un ambiente de prueba.");
        }
    }

    public PorConfirmar prepararRegistro(EntradaRegistro entrada, ContextoSesion ctx) {
        var numero = CuentaEnmascarada.de(entrada.numeroEnClaro(), pimienta, versionLlave);
        Optional<Cuenta> registrada = transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            var previa = cuentas.porHash(dsl, ctx.usuarioId(), numero.hash());
            previa.ifPresent(c -> CuentaYaRegistrada.exigirMismosDatosOCorregible(c, entrada));
            if (previa.isEmpty()) {
                // Se dice ahora: despues de escribir el codigo seria tarde.
                cu18.exigirLugar(dsl, ctx.usuarioId());
            }
            return previa;
        }));
        // Una rechazada se puede volver a pedir, igual o corregida: cambia, asi que tambien se confirma.
        boolean yaEsta =
                registrada.filter(c -> !CuentaYaRegistrada.rechazada(c)).isPresent();
        var ligadura = LigaduraDeCuenta.deRegistro(
                ctx.usuarioId(),
                numero.hash(),
                entrada.entidadFinanciera(),
                entrada.tipoCuenta(),
                entrada.moneda());
        return new PorConfirmar(
                numero.enmascarado(),
                registrada
                        .map(c -> CuentaYaRegistrada.conQueDatos(c, entrada).entidad())
                        .orElse(entrada.entidadFinanciera()),
                !yaEsta,
                registrada
                        .filter(CuentaYaRegistrada::rechazada)
                        .map(c -> ligadura.revisarTras(c.verificacionRef()))
                        .orElse(ligadura));
    }

    /** El titular ya se comprobo contra {@code identidad} antes de llegar aca. */
    public SalidaRegistro registrar(EntradaRegistro entrada, Optional<String> evidencia, ContextoSesion ctx) {
        var acto = prepararRegistro(entrada, ctx);
        exigir(acto, evidencia);
        return transaccion.execute(
                t -> cu18.registrar(entrada, acto.ligadura().clave(), ctx));
    }

    public PorConfirmar prepararPrincipal(UUID cuentaId, ContextoSesion ctx) {
        return transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            Cuenta cuenta = cuentas.ver(dsl, cuentaId)
                    .filter(c -> c.usuarioId().equals(ctx.usuarioId()))
                    // BOLA: la cuenta ajena responde igual que la inexistente.
                    .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(18, 4), "Esa cuenta no existe."));
            return new PorConfirmar(
                    cuenta.enmascarado(),
                    cuenta.entidad(),
                    !cuenta.esPrincipal(),
                    LigaduraDeCuenta.dePrincipal(
                            ctx.usuarioId(), cuentaId, cuentas.principalDe(dsl, ctx.usuarioId()), cuenta.moneda()));
        }));
    }

    public boolean designarPrincipal(UUID cuentaId, Optional<String> evidencia, ContextoSesion ctx) {
        exigir(prepararPrincipal(cuentaId, ctx), evidencia);
        return Boolean.TRUE.equals(transaccion.execute(t -> cu18.designarPrincipal(cuentaId, ctx)));
    }

    /** Una evidencia presente se comprueba siempre que haga falta, tambien con el interruptor apagado. */
    private void exigir(PorConfirmar acto, Optional<String> evidencia) {
        if (!acto.hayQueConfirmar()) {
            return;
        }
        if (evidencia.isEmpty()) {
            if (exigir) {
                throw new ErrorDeNegocio(
                        CodigoError.de(18, 17),
                        "Confirma con tu segundo factor la cuenta donde cobras. Si tu aplicacion no te lo pide,"
                                + " actualizala. No se cambio nada.");
            }
            return;
        }
        if (!segundoFactor.confirma(evidencia.get(), acto.ligadura())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(18, 18),
                    "Esa confirmacion no vale para esta cuenta: vencio o era para otra cosa. Pedi una nueva. No se"
                            + " cambio nada.");
        }
    }
}
