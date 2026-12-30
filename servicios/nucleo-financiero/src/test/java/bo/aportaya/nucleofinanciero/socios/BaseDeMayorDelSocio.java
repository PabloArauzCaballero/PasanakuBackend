package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.CargoDelReverso;
import bo.aportaya.nucleofinanciero.aplicacion.ContraAsientoDelReverso;
import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRetiroRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ReversoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SolicitudReversoRepositorio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio.EventoRecibido;
import bo.aportaya.nucleofinanciero.socios.aplicacion.AsentarEnElMayorLoDelSocio.Salida;
import bo.aportaya.nucleofinanciero.socios.infraestructura.LibroDelSocioParaElMayorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * El armado de las pruebas del mayor del socio (MKT Ola 2 · L2, decision B de Pablo) contra PostgreSQL real.
 *
 * <p>La obligacion con aliados usa la cuenta REAL 2.3.02 del plan MINIMO (decision de Pablo, 2026-12-06). El resto del
 * mapeo (usuarios, ingresos, puente) sigue sin decision de contabilidad: esta base inserta cuentas SINTETICAS de prueba
 * (codigos «T148-…») y se las declara a las billeteras; al terminar devuelve cada billetera a lo que tenia. Los eventos que el consumidor recibe NO se inventan: se leen de la
 * bandeja {@code evento_dominio}, donde la linea de billetera los escribio por outbox en la misma transaccion del libro.
 */
abstract class BaseDeMayorDelSocio extends BaseDeRetiroDeSocio {

    static final ObjectMapper JSON = new ObjectMapper();

    /** 2.3.02 «Cuentas por pagar — socios comerciales»: la que hereda SOCIO_COMERCIAL (Pablo, 2026-12-06). */
    static final String CUENTA_OBLIGACION_CON_ALIADOS = "2.3.02";

    String codObligacion;
    BigDecimal baseObligacion;
    String codUsuarios;
    UUID ctbObligacion;
    UUID ctbIngresos;
    UUID ctbPuente;
    UUID cuentaIngresos;
    private final List<Runnable> restaurar = new ArrayList<>();

    @BeforeEach
    void planDePrueba() {
        String s = SufijoUnico.nuevo();
        codObligacion = CUENTA_OBLIGACION_CON_ALIADOS;
        codUsuarios = "T148-USR-" + s;
        // La cuenta REAL del plan MINIMO (decision de Pablo, 2026-12-06), compartida entre pruebas: se mide por
        // diferencia.
        // La base de integracion no trae las semillas (ver BaseDePrueba): si falta se inserta con los MISMOS atributos
        // que
        // la semilla, y CU24SemillasTest comprueba que la semilla generada los declara (PASIVO, ACREEDORA, hija de
        // 2.3).
        ctbObligacion = dslFixtura
                .fetchOptional("SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", codObligacion)
                .map(r -> r.get(0, UUID.class))
                .orElseGet(this::sembrarLaCuentaDeLaObligacion);
        baseObligacion = saldoDelMayor(ctbObligacion);
        cuentaContable(codUsuarios, "PASIVO", "ACREEDORA");
        ctbIngresos = cuentaContable("T148-ING-" + s, "INGRESO", "ACREEDORA");
        ctbPuente = cuentaContable("T148-PTE-" + s, "ACTIVO", "DEUDORA");
        cuentaIngresos = cuentaDeSistema("PLATAFORMA_INGRESOS");
        declarar(cuentaDelSocio, ctbObligacion);
        declarar(cuentaIngresos, ctbIngresos);
        declarar(puente, ctbPuente);
    }

    @AfterEach
    void devolverLasBilleteras() {
        restaurar.forEach(Runnable::run);
        restaurar.clear();
    }

    private UUID sembrarLaCuentaDeLaObligacion() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_contable
                    (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                VALUES (?, '2.3.02', 'Cuentas por pagar — socios comerciales', 'PASIVO', 'ACREEDORA', 'BOB', 3, true, 0.00)
                ON CONFLICT (codigo) DO NOTHING
                """,
                id);
        return dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = '2.3.02'")
                .get(0, UUID.class);
    }

    private UUID cuentaContable(String codigo, String tipo, String naturaleza) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_contable
                    (id, codigo, nombre, tipo, naturaleza, moneda, nivel, es_cuenta_de_movimiento, saldo)
                VALUES (?, ?, ?, ?, ?, 'BOB', 1, true, 0.00)
                """,
                id,
                codigo,
                "Cuenta sintetica de prueba " + codigo,
                tipo,
                naturaleza);
        return id;
    }

    /** FIXTURA: la billetera declara su cuenta del plan; al terminar se le devuelve la que tenia. */
    void declarar(UUID billetera, UUID contable) {
        UUID antes = dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", billetera)
                .get(0, UUID.class);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                contable,
                billetera);
        restaurar.add(() -> dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?", antes, billetera));
    }

    AsentarEnElMayorLoDelSocio asentador(CuentasLogicas logicas) {
        return new AsentarEnElMayorLoDelSocio(
                new Datos(dsl),
                new CU24RegistrarAsiento(
                        new CuentaContableRepositorio(),
                        new AsientoRepositorio(),
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema()),
                new LibroDelSocioParaElMayorRepositorio(),
                logicas);
    }

    CuentasLogicas conUsuarios() {
        return (logica, moneda) ->
                "SALDO_USUARIOS".equals(logica) && moneda == Moneda.BOB ? Optional.of(codUsuarios) : Optional.empty();
    }

    Salida consumir(UUID eventoId, String tipo, JsonNode carga) {
        return transaccion.execute(
                t -> asentador(conUsuarios()).procesar(new EventoRecibido(eventoId, tipo, UUID.randomUUID(), carga)));
    }

    /** La carga REAL que la linea de billetera dejo en la bandeja de salida (outbox) para ese hecho. */
    JsonNode eventoDeBandeja(String tipo, String campo, UUID valor) {
        try {
            return JSON.readTree(dslFixtura
                    .fetchOne(
                            """
                            SELECT payload::text FROM nucleo_financiero.evento_dominio
                             WHERE tipo = ? AND payload->>? = ? ORDER BY ocurrido_en DESC LIMIT 1
                            """,
                            tipo,
                            campo,
                            valor.toString())
                    .get(0, String.class));
        } catch (Exception e) {
            throw new IllegalStateException("no hay evento " + tipo + " en la bandeja para " + campo, e);
        }
    }

    BigDecimal saldoDelMayor(UUID cuentaContable) {
        return decimal(
                "SELECT COALESCE(SUM(haber - debe), 0) FROM nucleo_financiero.movimiento_contable WHERE cuenta_id = ?",
                cuentaContable);
    }

    /** Lo que ESTA prueba movio en la cuenta real de la obligacion: saldo del mayor menos el de antes de empezar. */
    BigDecimal movidoEnLaObligacion() {
        return saldoDelMayor(ctbObligacion).subtract(baseObligacion);
    }

    int asientosDe(UUID transaccion) {
        return contar(
                """
                SELECT count(*) FROM nucleo_financiero.asiento_contable
                 WHERE origen_tipo = 'BILLETERA' AND origen_id = ? AND asiento_reversa_id IS NULL
                """,
                transaccion);
    }

    /** Las lineas del asiento con la cuenta del plan, debe/haber y su suma (regla 91.6.1). */
    String lineas(UUID asiento) {
        var filas = dslFixtura.fetch(
                """
                SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                 WHERE m.asiento_id = ? ORDER BY m.debe DESC, c.codigo
                """,
                asiento);
        var texto = new StringBuilder();
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var f : filas) {
            debe = debe.add(f.get(1, BigDecimal.class));
            haber = haber.add(f.get(2, BigDecimal.class));
            texto.append(" | ")
                    .append(f.get(0, String.class)
                            .replaceAll("-[0-9a-f]{8}$", "")
                            .replaceFirst("^T148-", ""));
            texto.append(f.get(1, BigDecimal.class).signum() > 0 ? " DEBE " : " HABER ")
                    .append(
                            f.get(1, BigDecimal.class).signum() > 0
                                    ? f.get(1, BigDecimal.class)
                                    : f.get(2, BigDecimal.class));
        }
        return texto + " | SUMA debe=" + debe.toPlainString() + " haber=" + haber.toPlainString();
    }

    CU14ReversarTransaccion reversoCU() {
        return new CU14ReversarTransaccion(
                new Datos(dsl),
                new ReversoRepositorio(),
                new SolicitudReversoRepositorio(),
                new CuentaBilleteraRepositorio(),
                new LibroDeBilletera(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new CargoDelReverso(
                        new ReversoRepositorio(),
                        new OrdenRetiroRepositorio(),
                        new CuentaBilleteraRepositorio(),
                        Reloj.delSistema(),
                        new Outbox("nucleo_financiero")),
                new ContraAsientoDelReverso(
                        new ReversoRepositorio(),
                        new CU24RegistrarAsiento(
                                new CuentaContableRepositorio(),
                                new AsientoRepositorio(),
                                new Outbox("nucleo_financiero"),
                                Reloj.delSistema()),
                        new bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio()),
                bo.aportaya.nucleofinanciero.ReversosDePrueba.cuotaPorQr(),
                new bo.aportaya.nucleofinanciero.aplicacion.FrenoDelReverso(
                        new bo.aportaya.nucleofinanciero.infraestructura.LiberacionDeDevolucionRepositorio(), false));
    }
}
