package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual.Pedido;
import bo.aportaya.tarifas.dominio.CotizacionManual;
import bo.aportaya.tarifas.infraestructura.CotizacionManualRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** La carga manual con el rol real del servicio y dos personas de Tesoreria. Valores sinteticos. */
abstract class BaseDeCotizacionManual extends BaseDeTipoDeCambio {

    protected static final String FUENTE = "https://ejemplo.invalid/cotizacion";
    protected final CargarCotizacionManual cotizaciones =
            new CargarCotizacionManual(new Datos(dsl), new CotizacionManualRepositorio(), REPO, Reloj.delSistema(), 5);
    protected ContextoSesion una;
    protected ContextoSesion otra;

    @BeforeEach
    void dosPersonas() {
        una = tesoreria();
        otra = tesoreria();
    }

    /** La tabla no se borra (R-TAR-28): se vacia por fuera de sus disparadores, solo en la base de prueba. */
    @BeforeEach
    @AfterEach
    void vaciarCargas() {
        dslFixtura.execute("TRUNCATE tarifas.cotizacion_manual");
    }

    protected static ContextoSesion tesoreria() {
        return ContextoSesion.de(
                fixtura.usuario(), "TESORERIA", new Traza(UUID.randomUUID().toString()));
    }

    protected static <T> T comoServicio(Supplier<T> accion) {
        return transaccion.execute(t -> accion.get());
    }

    protected CotizacionManual pedir(LocalDate fecha, String valor, UUID clave, ContextoSesion quien) {
        return comoServicio(() -> cotizaciones.solicitar(
                new Pedido(fecha, new BigDecimal(valor), "Banco Central, boletin impreso", FUENTE), clave, quien));
    }

    protected CotizacionManual autorizar(UUID id, ContextoSesion quien) {
        return comoServicio(() -> cotizaciones.autorizar(id, quien));
    }

    protected CotizacionManual rechazar(UUID id, String motivo, ContextoSesion quien) {
        return comoServicio(() -> cotizaciones.rechazar(id, motivo, quien));
    }

    protected static String codigoDe(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        return e == null ? "sin rechazo" : e.codigo().valor();
    }

    protected int enElCatalogo(String fuente) {
        return contar(
                "SELECT count(*)::int FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD' AND moneda_destino = 'BOB' AND fecha = ? AND fuente = ?",
                hoy,
                fuente);
    }
}
