package bo.aportaya.nucleofinanciero.socios.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.FrenoDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.CuentaDelNegocio;
import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.MovimientoDeSocio.Cursor;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.SaldoDeSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.BilleteraDeSocioRepositorio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.CuentaDelNegocioRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-148 · La billetera del socio y sus movimientos. ADMIN y VENTAS; ATENCION → 403 AP-CU148-01; quien no representa
 * al socio → 404; publicidad sin respuesta → 503 AP-CU148-02 sin ningun numero.
 *
 * <p>La autorizacion va PRIMERO y fuera de la transaccion (invariante 6): ningun numero se lee antes de saber quien
 * pregunta. Los numeros salen del libro ({@link SaldoDeSocio}); sin cuenta todavia, ceros. Sin {@code @Transactional}: la
 * lectura abre su transaccion con {@link TransactionTemplate} despues de la llamada a publicidad (hallazgo H1 de R0 #636).
 */
@Service
public class CU148ConsultarBilleteraDeSocio {

    static final Set<RolDelSocio> VEN_LA_BILLETERA = Set.of(RolDelSocio.ADMIN, RolDelSocio.VENTAS);
    static final Moneda MONEDA = Moneda.BOB;

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final AccesoDeSocio acceso;
    private final CuentaBilleteraRepositorio cuentas;
    private final BilleteraDeSocioRepositorio libro;
    private final CuentaDelNegocioRepositorio cuentaBancaria;
    private final BanderaDeRetirosDeSocio bandera;
    private final FrenoDeSocioRepositorio frenos;
    private final Reloj reloj;

    public CU148ConsultarBilleteraDeSocio(
            Datos datos,
            PlatformTransactionManager transacciones,
            AccesoDeSocio acceso,
            CuentaBilleteraRepositorio cuentas,
            BilleteraDeSocioRepositorio libro,
            CuentaDelNegocioRepositorio cuentaBancaria,
            BanderaDeRetirosDeSocio bandera,
            FrenoDeSocioRepositorio frenos,
            Reloj reloj) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.acceso = acceso;
        this.cuentas = cuentas;
        this.libro = libro;
        this.cuentaBancaria = cuentaBancaria;
        this.bandera = bandera;
        this.frenos = frenos;
        this.reloj = reloj;
    }

    public Billetera consultar(UUID socioId, ContextoSesion ctx) {
        RolDelSocio rol = acceso.exigir(socioId, ctx, VEN_LA_BILLETERA, CodigoError.de(148, 1));
        return lectura.execute(t -> {
            var b = leer(socioId, ctx);
            // La cuenta bancaria la ve quien puede retirar, como en CU-149: a VENTAS no se le manda.
            return rol == RolDelSocio.ADMIN
                    ? b.con(datos.conContexto(ctx, dsl -> cuentaBancaria.vigente(dsl, socioId)))
                    : b;
        });
    }

    /** La lectura sin autorizar: la usan el retiro (ya autorizado como ADMIN) y las pruebas del libro. */
    Billetera leer(UUID socioId, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(ctx, dsl -> {
            var porLiberar = libro.porLiberar(dsl, socioId, MONEDA);
            Optional<UUID> cuenta = cuentas.deSocio(dsl, socioId, MONEDA);
            SaldoDeSocio saldo = cuenta.map(id -> SaldoDeSocio.de(
                            libro.movimientos(dsl, id, MONEDA),
                            libro.retenido(dsl, id, MONEDA),
                            libro.enRetiro(dsl, id, MONEDA),
                            porLiberar))
                    .orElseGet(() -> SaldoDeSocio.sinCuenta(MONEDA, porLiberar));
            // Lo cobrado sigue en el libro; en revision no se puede usar y se muestra aparte.
            boolean enRevision = cuenta.flatMap(id -> frenos.deLaCuenta(dsl, id))
                    .filter(Freno::frenado)
                    .isPresent();
            return new Billetera(
                    socioId,
                    cuenta,
                    MONEDA,
                    enRevision ? saldo.sinDisponible() : saldo,
                    bandera.habilitados(),
                    ahora,
                    Optional.empty(),
                    enRevision ? Optional.of(saldo.disponible()) : Optional.empty());
        });
    }

    public Pagina movimientos(
            UUID socioId,
            Optional<OffsetDateTime> desde,
            Optional<OffsetDateTime> hasta,
            int limite,
            Optional<String> cursor,
            ContextoSesion ctx) {
        Optional<Cursor> despuesDe = cursor.map(CursorDeSocio::leer);
        acceso.exigir(socioId, ctx, VEN_LA_BILLETERA, CodigoError.de(148, 1));
        return lectura.execute(t -> datos.conContexto(ctx, dsl -> {
            Optional<UUID> cuenta = cuentas.deSocio(dsl, socioId, MONEDA);
            if (cuenta.isEmpty()) {
                return new Pagina(List.of(), Optional.empty());
            }
            List<MovimientoDeSocio> filas = libro.movimientosDe(dsl, cuenta.get(), desde, hasta, despuesDe, limite);
            if (filas.size() <= limite) {
                return new Pagina(filas, Optional.empty());
            }
            var pagina = filas.subList(0, limite);
            var ultimo = pagina.get(limite - 1);
            return new Pagina(
                    List.copyOf(pagina),
                    Optional.of(CursorDeSocio.escribir(new Cursor(ultimo.registradoEn(), ultimo.id()))));
        }));
    }

    public record Billetera(
            UUID socioId,
            Optional<UUID> cuentaBilleteraId,
            Moneda moneda,
            SaldoDeSocio saldo,
            boolean retirosHabilitados,
            OffsetDateTime calculadoEn,
            Optional<CuentaDelNegocio> cuentaBancaria,
            Optional<Dinero> enRevision) {

        Billetera con(Optional<CuentaDelNegocio> cuenta) {
            return new Billetera(
                    socioId, cuentaBilleteraId, moneda, saldo, retirosHabilitados, calculadoEn, cuenta, enRevision);
        }
    }

    public record Pagina(List<MovimientoDeSocio> items, Optional<String> proximoCursor) {}
}
