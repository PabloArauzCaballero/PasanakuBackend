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
import bo.aportaya.tarifas.dominio.CotizacionManual.Correccion;
import bo.aportaya.tarifas.infraestructura.CotizacionManualRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** La carga manual con el rol real del servicio y dos personas de Tesoreria. Valores sinteticos. */
abstract class BaseDeCotizacionManual extends BaseDeTipoDeCambio {

    protected static final String FUENTE = "https://ejemplo.invalid/cotizacion";
    /** Lo que diria cumplimiento: doble declarado (regla 65). Vacio = no contesta. */
    protected Optional<Set<LocalDate>> esperando = Optional.of(Set.of());

    protected final CargarCotizacionManual cotizaciones = new CargarCotizacionManual(
            new Datos(dsl),
            new CotizacionManualRepositorio(),
            REPO,
            Reloj.delSistema(),
            () -> esperando,
            5,
            new BigDecimal("10"));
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
        return solicitar(
                new Pedido(fecha, new BigDecimal(valor), "Banco Central, boletin impreso", FUENTE, Optional.empty()),
                clave,
                quien);
    }

    protected CotizacionManual corregir(CotizacionManual cual, String valor, ContextoSesion quien) {
        return solicitar(
                new Pedido(
                        cual.fecha(),
                        new BigDecimal(valor),
                        "Banco Central, boletin impreso",
                        FUENTE,
                        Optional.of(new Correccion(cual.id(), "Se habia corrido la coma"))),
                UUID.randomUUID(),
                quien);
    }

    /** Como la capa web: primero se pregunta, despues se abre la transaccion. */
    private CotizacionManual solicitar(Pedido pedido, UUID clave, ContextoSesion quien) {
        var dias = cotizaciones.diasEsperando(pedido);
        return comoServicio(() -> cotizaciones.solicitar(pedido, dias, clave, quien));
    }

    protected CotizacionManual autorizar(UUID id, ContextoSesion quien) {
        return autorizar(id, "Lo confirme contra el boletin impreso", quien);
    }

    protected CotizacionManual autorizar(UUID id, String motivo, ContextoSesion quien) {
        return comoServicio(() -> cotizaciones.autorizar(id, Optional.ofNullable(motivo), quien));
    }

    protected CotizacionManual rechazar(UUID id, String motivo, ContextoSesion quien) {
        return comoServicio(() -> cotizaciones.rechazar(id, motivo, quien));
    }

    protected static String codigoDe(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        ErrorDeNegocio e = catchThrowableOfType(ErrorDeNegocio.class, accion);
        return e == null ? "sin rechazo" : e.codigo().valor();
    }

    /** Lo que rige hoy cargado a mano. */
    protected java.util.List<String> vigentes() {
        return dslFixtura
                .fetch(
                        "SELECT tipo_cambio::text FROM catalogo.tipo_cambio WHERE fecha = ? AND fuente = 'MANUAL' AND reemplazado_en IS NULL",
                        hoy)
                .getValues(0, String.class);
    }

    protected static void cotizacionOficial(LocalDate fecha, String valor) {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en)
                VALUES ('USD', 'BOB', ?, ?::numeric, 'BCB', 'https://www.bcb.gob.bo/', now())
                """,
                fecha,
                valor);
    }

    protected int enElCatalogo(String fuente) {
        return contar(
                "SELECT count(*)::int FROM catalogo.tipo_cambio WHERE moneda_origen = 'USD' AND moneda_destino = 'BOB' AND fecha = ? AND fuente = ?",
                hoy,
                fuente);
    }
}
