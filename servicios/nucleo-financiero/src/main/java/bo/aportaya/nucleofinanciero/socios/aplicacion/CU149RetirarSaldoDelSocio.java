package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.aplicacion.CU11RetirarSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites;
import bo.aportaya.nucleofinanciero.aplicacion.FrenoDelNegocio;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor.Evidencia;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.RetiroDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.BilleteraDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-149 · El ADMIN del socio retira saldo liberado a la cuenta verificada del negocio, con segundo factor y sin
 * comision (D15). Reusa {@link SolicitudDeRetiro} de CU-11: retencion primero, orden despues, misma idempotencia por
 * (cuenta, clave) y mismas condiciones duras. El proveedor NO se instruye aca (H8-01 / F3.S5.M2): la orden queda
 * AUTORIZADA igual que el retiro de la persona (sin doble aprobacion: F2.L4.M01).
 *
 * <p>Orden de los controles: bandera (409 AP-CU149-01, sin tocar nada) → rol por publicidad (solo ADMIN, 403
 * AP-CU149-02) → segundo factor → la transaccion. Rol y segundo factor son llamadas remotas (publicidad, el consumo
 * del {@code jti}) y van FUERA de la transaccion (invariante 6, ADR-022): los metodos no llevan {@code @Transactional},
 * la abren con {@link TransactionTemplate} recien cuando ya no queda nada que preguntar afuera (hallazgo H1 de R0 #636).
 */
@Service
public class CU149RetirarSaldoDelSocio {

    static final Set<RolDelSocio> VEN_LOS_RETIROS = Set.of(RolDelSocio.ADMIN, RolDelSocio.VENTAS);

    private final Datos datos;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final AccesoDeSocio acceso;
    private final BanderaDeRetirosDeSocio bandera;
    private final ConfirmacionDeRetiroDeSocio confirmacion;
    private final FrenoDelNegocio frenos;
    private final CuentaBilleteraRepositorio cuentas;
    private final CuentaDelNegocioRepositorio cuentasDelNegocio;
    private final BilleteraDeSocioRepositorio libro;
    private final SolicitudDeRetiro solicitud;
    private final RetiroDeSocioYaPedido yaPedido;
    private final Dinero comision;

    @SuppressWarnings("checkstyle:ParameterNumber")
    public CU149RetirarSaldoDelSocio(
            Datos datos,
            PlatformTransactionManager transacciones,
            AccesoDeSocio acceso,
            BanderaDeRetirosDeSocio bandera,
            ConfirmacionDeRetiroDeSocio confirmacion,
            FrenoDelNegocio frenos,
            CuentaBilleteraRepositorio cuentas,
            CuentaDelNegocioRepositorio cuentasDelNegocio,
            BilleteraDeSocioRepositorio libro,
            OrdenRetiroRepositorio ordenes,
            CU13RetenerSaldo retenciones,
            CU40EvaluarLimites limites,
            Outbox outbox,
            Reloj reloj,
            MeterRegistry metricas,
            @Value("${aportaya.socios.retiros.comision:0.00}") BigDecimal comision) {
        this.datos = datos;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.acceso = acceso;
        this.bandera = bandera;
        this.confirmacion = confirmacion;
        this.frenos = frenos;
        this.cuentas = cuentas;
        this.cuentasDelNegocio = cuentasDelNegocio;
        this.libro = libro;
        this.yaPedido = new RetiroDeSocioYaPedido(datos, cuentas, cuentasDelNegocio, libro, ordenes);
        // Las mismas metricas de negocio que el retiro de la persona (mismo nombre: el registro devuelve el mismo
        // contador), para que el tablero de retiros cuente tambien los del socio.
        this.solicitud = new SolicitudDeRetiro(
                datos,
                cuentas,
                ordenes,
                retenciones,
                limites,
                new bo.aportaya.nucleofinanciero.infraestructura.MonitoreoDeRetirosPorMonto(),
                outbox,
                reloj,
                Counter.builder("withdrawal_requested_total").register(metricas),
                Counter.builder("withdrawal_approved_total").register(metricas),
                Counter.builder("withdrawal_failed_total").register(metricas));
        this.comision = Dinero.de(comision, Moneda.BOB);
    }

    /** @param esOtro ya vio que hay uno igual y reciente (AP-CU11-25), y confirma que este es otro. */
    public Solicitado solicitar(
            UUID socioId, Dinero monto, String evidenciaMfa, String clave, boolean esOtro, ContextoSesion ctx) {
        exigirPositivo(monto);
        var hecho = escritura.execute(t -> yaPedido.buscar(socioId, monto, clave, ctx));
        if (hecho.isPresent()) {
            acceso.exigir(socioId, ctx, VEN_LOS_RETIROS, CodigoError.de(149, 2));
            hecho.get().exigirMismoImporte(monto);
            return lectura.execute(t -> comoSePidio(hecho.get(), ctx));
        }
        bandera.exigir();
        acceso.exigir(socioId, ctx, CU149CuentaDelNegocioDeSocio.SOLO_ADMIN, CodigoError.de(149, 2));
        boolean conEvidencia = evidenciaMfa != null && !evidenciaMfa.isBlank();
        // Lo que se confirma lo arma el servidor con lo que va a ejecutar, no el portal.
        var leido = lectura.execute(t -> preparar(socioId, monto, ctx));
        var retiro = new LigaduraDeRetiro(leido.cuenta(), leido.destino().id(), monto, clave);
        Optional<Evidencia> valida = confirmacion.validar(retiro, evidenciaMfa, ctx);
        var freno = frenos.preguntar(socioId);
        return escritura.execute(
                t -> solicitarEnTransaccion(socioId, retiro, valida, freno, conEvidencia, esOtro, ctx));
    }

    private Solicitado comoSePidio(RetiroDeSocioYaPedido.Hecho hecho, ContextoSesion ctx) {
        return new Solicitado(
                hecho.salida(),
                hecho.monto(),
                hecho.destino(),
                instanteDe(hecho.cuenta(), hecho.salida().ordenRetiroId(), ctx));
    }

    private Preparado preparar(UUID socioId, Dinero monto, ContextoSesion ctx) {
        return datos.conContexto(ctx, dsl -> {
            UUID cuenta = cuentas.deSocio(dsl, socioId, monto.moneda())
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(11, 1), "El socio todavia no tiene saldo liberado para retirar."));
            CuentaDelNegocio destino =
                    cuentasDelNegocio.vigente(dsl, socioId).orElseThrow(CU149RetirarSaldoDelSocio::sinVerificar);
            return new Preparado(cuenta, destino);
        });
    }

    /**
     * La cuenta y el destino se vuelven a leer en la transaccion que escribe la orden: si la cuenta del negocio cambio desde que
     * se confirmo, el codigo era para otro destino y no vale.
     */
    private Solicitado solicitarEnTransaccion(
            UUID socioId,
            LigaduraDeRetiro retiro,
            Optional<Evidencia> valida,
            Optional<Freno> freno,
            boolean conEvidencia,
            boolean esOtro,
            ContextoSesion ctx) {
        Dinero monto = retiro.monto();
        String clave = retiro.clave();
        var preparado = preparar(socioId, monto, ctx);
        boolean mfa = valida.isPresent()
                && preparado.destino().id().equals(retiro.destinoId())
                && datos.conContexto(ctx, dsl -> confirmacion.gastar(dsl, retiro, valida.get(), ctx));
        CU11RetirarSaldo.SalidaRetiro salida;
        try {
            salida = solicitud.solicitarDeSocio(
                    new CU11RetirarSaldo.EntradaRetiro(
                            clave,
                            preparado.cuenta(),
                            monto,
                            comision,
                            preparado.destino().id(),
                            mfa,
                            conEvidencia,
                            Optional.empty(),
                            esOtro),
                    socioId,
                    new SolicitudDeRetiro.DestinoDelSocio(
                            preparado.destino().socioId(),
                            preparado.destino().verificada(),
                            preparado.destino().titularCoincide(),
                            preparado.destino().bloqueadoHasta()),
                    dsl -> frenos.exigirLibre(dsl, preparado.cuenta(), socioId, freno),
                    ctx);
        } catch (ErrorDeNegocio e) {
            if (e.codigo().equals(CodigoError.de(149, 3))) {
                throw sinVerificar();
            }
            throw e;
        }
        return new Solicitado(
                salida,
                monto,
                preparado.destino().enmascarado(),
                instanteDe(preparado.cuenta(), salida.ordenRetiroId(), ctx));
    }

    /**
     * El instante real de la orden (columna solicitada_en), no la hora de la respuesta: el reintento idempotente devuelve el mismo
     * valor que la primera vez (B4 de R0 #636). La politica de fila solo le muestra a la persona las ordenes de SU billetera, y
     * esta es del negocio: se lee como sistema, acotada a la cuenta sobre la que {@code acceso} ya la autorizo.
     */
    private OffsetDateTime instanteDe(UUID cuenta, UUID orden, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> Datos.comoSistema(dsl, () -> dsl.select(DSL.field("solicitada_en", OffsetDateTime.class))
                        .from(DSL.table(DSL.name("nucleo_financiero", "orden_retiro")))
                        .where(DSL.field("id", UUID.class).eq(orden))
                        .and(DSL.field("cuenta_billetera_id", UUID.class).eq(cuenta))
                        .fetchSingle(0, OffsetDateTime.class)));
    }

    public Pagina listar(UUID socioId, int limite, Optional<String> cursor, ContextoSesion ctx) {
        var despuesDe = cursor.map(CursorDeSocio::leer);
        acceso.exigir(socioId, ctx, VEN_LOS_RETIROS, CodigoError.de(148, 1));
        return lectura.execute(t -> datos.conContexto(ctx, dsl -> {
            var cuenta = cuentas.deSocio(dsl, socioId, Moneda.BOB);
            if (cuenta.isEmpty()) {
                return new Pagina(List.of(), Optional.empty());
            }
            var filas = libro.retirosDe(dsl, cuenta.get(), despuesDe, limite);
            if (filas.size() <= limite) {
                return new Pagina(filas, Optional.empty());
            }
            var pagina = filas.subList(0, limite);
            var ultimo = pagina.get(limite - 1);
            return new Pagina(
                    List.copyOf(pagina),
                    Optional.of(CursorDeSocio.escribir(
                            new bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio.Cursor(
                                    ultimo.solicitadoEn(), ultimo.ordenRetiroId()))));
        }));
    }

    /**
     * Un retiro de 0.00 cumple el patron del contrato pero no es una operacion: 400 AP-VAL-01 en el campo {@code monto},
     * igual que un importe negativo ({@code MapeoDeBilletera}), y no un 500 desde {@code CostoDeOperacion} (H4 de R0
     * #636). El controlador lo rechaza antes con 400 AP-VAL-01 en el campo; aca es la defensa en capas (AP-VAL-02).
     */
    private static void exigirPositivo(Dinero monto) {
        if (monto.monto().signum() <= 0) {
            throw new jakarta.validation.ConstraintViolationException(
                    "monto: un retiro tiene que ser mayor que 0.00", Set.of());
        }
    }

    private static ErrorDeSocio sinVerificar() {
        return new ErrorDeSocio(
                HttpStatus.CONFLICT,
                CodigoError.de(149, 3),
                "La cuenta del negocio todavia no esta verificada por un operador: no se puede retirar.");
    }

    private record Preparado(UUID cuenta, CuentaDelNegocio destino) {}

    public record Solicitado(
            CU11RetirarSaldo.SalidaRetiro salida,
            Dinero monto,
            String destinoEnmascarado,
            OffsetDateTime solicitadoEn) {}

    public record Pagina(List<RetiroDelSocio> items, Optional<String> proximoCursor) {}
}
