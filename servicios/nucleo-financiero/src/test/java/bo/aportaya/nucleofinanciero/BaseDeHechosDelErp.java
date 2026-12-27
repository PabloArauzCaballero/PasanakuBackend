package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarHechosDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.Anulacion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** R-CTB-23 y R-CTB-24 · del aviso del ERP al libro, todo con {@code svc_nucleo_financiero}. */
abstract class BaseDeHechosDelErp extends BaseDeCU24 {

    /** Un año propio y ya pasado por prueba: ninguna otra clase usa los cuarenta. Antes de 1932 Bolivia no estaba en -04:00. */
    private static final AtomicInteger ANIO = new AtomicInteger(1939);

    protected static TransactionTemplate enSuTransaccion;
    protected static Datos datos;

    protected final Map<String, String> logicas = new HashMap<>();
    protected AsentarHechosDelErp hechos;
    private int anio;
    private UUID ejercicio;
    protected UUID gasto;
    protected UUID proveedores;
    protected UUID banco;
    protected UUID porCobrar;
    protected UUID ingreso;

    @BeforeAll
    static void conSuRol() {
        var fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        DSLContext comoElServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        enSuTransaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        datos = new Datos(comoElServicio);
    }

    @BeforeEach
    void cuentasYAnio() {
        hechos = new AsentarHechosDelErp(
                datos,
                new HechosDelErpRepositorio(),
                registrar,
                new AsientoRepositorio(),
                new CuentaContableRepositorio(),
                (logica, moneda) -> moneda == Moneda.BOB ? Optional.ofNullable(logicas.get(logica)) : Optional.empty(),
                Reloj.delSistema());
        gasto = cuenta("GASTO_DE_COMPRAS", "EGRESO", "DEUDORA");
        proveedores = cuenta("PROVEEDORES_POR_PAGAR", "PASIVO", "ACREEDORA");
        banco = cuenta("BANCO_PROPIO", "ACTIVO", "DEUDORA");
        porCobrar = cuenta("POR_COBRAR_FACTURA_PUBLICIDAD", "ACTIVO", "DEUDORA");
        ingreso = cuenta("INGRESO_FACTURA_PUBLICIDAD", "INGRESO", "ACREEDORA");
        anio = ANIO.incrementAndGet();
        ejercicio = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO erp.ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado) VALUES (?, ?, ?, ?, 'ABIERTO')",
                ejercicio,
                anio,
                LocalDate.of(anio, 1, 1),
                LocalDate.of(anio, 12, 31));
    }

    protected UUID cuenta(String logica, String tipo, String naturaleza) {
        String codigo = codigoCorto();
        logicas.put(logica, codigo);
        return fixtura.cuentaDeMovimiento(codigo, tipo, naturaleza);
    }

    protected UUID mes(int mes, String estado) {
        UUID id = UUID.randomUUID();
        LocalDate inicio = LocalDate.of(anio, mes, 1);
        dsl.execute(
                "INSERT INTO erp.periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado) VALUES (?, ?, ?, ?, ?, ?)",
                id,
                ejercicio,
                mes,
                inicio,
                inicio.plusMonths(1).minusDays(1),
                estado);
        return id;
    }

    /**
     * «Sin ninguno abierto» es de toda la base, y las demas clases dejan meses abiertos: sin esto el resultado dependia de cual
     * corriera antes. Los cierra mientras dura la prueba, sin disparadores, y los deja como estaban.
     */
    protected static void sinOtroMesAbierto(Runnable prueba) {
        UUID[] abiertos = dsl.fetch("SELECT id FROM erp.periodo_contable WHERE estado = 'ABIERTO'")
                .getValues(0, UUID.class)
                .toArray(UUID[]::new);
        marcar(abiertos, "CERRADO");
        try {
            prueba.run();
        } finally {
            marcar(abiertos, "ABIERTO");
        }
    }

    private static void marcar(UUID[] meses, String estado) {
        dsl.transaction(x -> {
            x.dsl().execute("SET LOCAL session_replication_role = replica");
            x.dsl().execute("UPDATE erp.periodo_contable SET estado = ? WHERE id = ANY (?::uuid[])", estado, meses);
        });
    }

    protected static String estadoDelMes(UUID mes) {
        return dsl.fetchOne("SELECT estado FROM erp.periodo_contable WHERE id = ?", mes)
                .get(0, String.class);
    }

    protected LocalDate enero(int dia) {
        return LocalDate.of(anio, 1, dia);
    }

    protected static HechoDelErp hecho(Tipo tipo, UUID origen, LocalDate fecha, String total, UUID cuentaGasto) {
        return new HechoDelErp(
                tipo,
                origen,
                fecha,
                Map.of(HechoDelErp.TOTAL, Dinero.de(total, Moneda.BOB)),
                tipo.name().startsWith("C") || tipo == Tipo.NOTA_DE_CREDITO_EMITIDA
                        ? Optional.of("FACTURA_PUBLICIDAD")
                        : Optional.empty(),
                Optional.empty(),
                Optional.ofNullable(cuentaGasto),
                Optional.empty());
    }

    protected boolean recibir(HechoDelErp h) {
        return enSuTransaccion.execute(e -> hechos.recibir(h, UUID.randomUUID(), UUID.randomUUID()));
    }

    protected boolean anular(Tipo tipo, UUID origen, LocalDate fecha) {
        var a = new Anulacion(
                tipo, origen, UUID.nameUUIDFromBytes(origen.toString().getBytes()), fecha);
        return enSuTransaccion.execute(e -> hechos.recibir(a, UUID.randomUUID(), UUID.randomUUID()));
    }

    protected void asentar(Tipo tipo, UUID origen) {
        enSuTransaccion.executeWithoutResult(e -> hechos.asentar(tipo.origen(), origen));
    }

    protected void quedaEnEspera(Tipo tipo, UUID origen, String motivo) {
        assertThatThrownBy(() -> asentar(tipo, origen)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            assertThat(e.codigo().valor()).isEqualTo("AP-CU24-10");
            assertThat(e.getMessage()).contains(motivo);
        });
    }

    protected static List<String> asientosDe(UUID origen) {
        return dsl.fetch(
                        "SELECT estado || ' ' || (fecha AT TIME ZONE 'America/La_Paz')::date FROM nucleo_financiero.asiento_contable WHERE origen_id = ? ORDER BY numero",
                        origen)
                .getValues(0, String.class);
    }

    protected static List<UUID> mesesDe(UUID origen) {
        return dsl.fetch(
                        "SELECT periodo_contable_id FROM nucleo_financiero.asiento_contable WHERE origen_id = ? ORDER BY numero",
                        origen)
                .getValues(0, UUID.class);
    }

    protected void saldos(String enGasto, String enProveedores, String enBanco) {
        assertThat(fixtura.saldoDe(gasto)).as("gasto").isEqualByComparingTo(enGasto);
        assertThat(fixtura.saldoDe(proveedores)).as("proveedores").isEqualByComparingTo(enProveedores);
        assertThat(fixtura.saldoDe(banco)).as("banco propio").isEqualByComparingTo(enBanco);
    }

    protected static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }
}
