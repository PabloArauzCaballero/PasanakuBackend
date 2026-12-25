package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarHechosDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import bo.aportaya.nucleofinanciero.dominio.OrigenAsiento;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.Anulacion;
import bo.aportaya.nucleofinanciero.trabajos.ReintentarHechosDelErp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** R-CTB-23 y R-CTB-24 · del aviso del ERP al libro, todo con {@code svc_nucleo_financiero}. */
class CU24HechosDelErpTest extends BaseDeCU24 {

    /** Un año propio y ya pasado por prueba: ninguna otra clase usa el siglo diecinueve. */
    private static final AtomicInteger ANIO = new AtomicInteger(1800);

    private static TransactionTemplate enSuTransaccion;
    private static Datos datos;

    private final Map<String, String> logicas = new HashMap<>();
    private AsentarHechosDelErp hechos;
    private int anio;
    private UUID ejercicio;
    private UUID gasto;
    private UUID proveedores;
    private UUID banco;
    private UUID porCobrar;
    private UUID ingreso;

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

    private UUID cuenta(String logica, String tipo, String naturaleza) {
        String codigo = codigoCorto();
        logicas.put(logica, codigo);
        return fixtura.cuentaDeMovimiento(codigo, tipo, naturaleza);
    }

    private UUID mes(int mes, String estado) {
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

    private LocalDate enero(int dia) {
        return LocalDate.of(anio, 1, dia);
    }

    private static HechoDelErp hecho(Tipo tipo, UUID origen, LocalDate fecha, String total, UUID cuentaGasto) {
        return new HechoDelErp(
                tipo,
                origen,
                fecha,
                Map.of(HechoDelErp.TOTAL, Dinero.de(total, Moneda.BOB)),
                tipo.name().startsWith("C") ? Optional.of("FACTURA_PUBLICIDAD") : Optional.empty(),
                Optional.empty(),
                Optional.ofNullable(cuentaGasto),
                Optional.empty());
    }

    private boolean recibir(HechoDelErp h) {
        return enSuTransaccion.execute(e -> hechos.recibir(h, UUID.randomUUID(), UUID.randomUUID()));
    }

    private boolean anular(Tipo tipo, UUID origen, LocalDate fecha) {
        var a = new Anulacion(tipo, origen, UUID.nameUUIDFromBytes(origen.toString().getBytes()), fecha);
        return enSuTransaccion.execute(e -> hechos.recibir(a, UUID.randomUUID(), UUID.randomUUID()));
    }

    private void asentar(Tipo tipo, UUID origen) {
        enSuTransaccion.executeWithoutResult(e -> hechos.asentar(tipo.origen(), origen));
    }

    private void quedaEnEspera(Tipo tipo, UUID origen, String motivo) {
        assertThatThrownBy(() -> asentar(tipo, origen))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU24-10");
                    assertThat(e.getMessage()).contains(motivo);
                });
    }

    private static List<String> asientosDe(UUID origen) {
        return dsl.fetch(
                        "SELECT estado || ' ' || (fecha AT TIME ZONE 'America/La_Paz')::date FROM nucleo_financiero.asiento_contable WHERE origen_id = ? ORDER BY numero",
                        origen)
                .getValues(0, String.class);
    }

    private static List<UUID> mesesDe(UUID origen) {
        return dsl.fetch(
                        "SELECT periodo_contable_id FROM nucleo_financiero.asiento_contable WHERE origen_id = ? ORDER BY numero",
                        origen)
                .getValues(0, UUID.class);
    }

    private void saldos(String enGasto, String enProveedores, String enBanco) {
        assertThat(fixtura.saldoDe(gasto)).as("gasto").isEqualByComparingTo(enGasto);
        assertThat(fixtura.saldoDe(proveedores)).as("proveedores").isEqualByComparingTo(enProveedores);
        assertThat(fixtura.saldoDe(banco)).as("banco propio").isEqualByComparingTo(enBanco);
    }

    @Test
    @DisplayName("cuadre: una factura y su pago dejan el gasto, cero por pagar y la salida del banco propio, en su mes")
    void facturaYPago() {
        UUID enero = mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        UUID pago = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(1), "1250.50", null));
        recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(31), "1250.50", null));

        asentar(Tipo.FACTURA_APROBADA, factura);
        saldos("1250.50", "1250.50", "0.00");
        asentar(Tipo.PAGO_REGISTRADO, pago);

        saldos("1250.50", "0.00", "-1250.50");
        assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(1));
        assertThat(asientosDe(pago)).containsExactly("CONFIRMADO " + enero(31));
        assertThat(mesesDe(factura)).containsExactly(enero);
        assertThat(mesesDe(pago)).containsExactly(enero);
    }

    @Test
    @DisplayName("cuadre: la publicidad facturada es ingreso al abrir la cuenta; el cobro, aunque llegue antes, solo la baja")
    void publicidad() {
        mes(1, "ABIERTO");
        UUID abierta = UUID.randomUUID();
        UUID cobro = UUID.randomUUID();
        recibir(hecho(Tipo.COBRO_REGISTRADO, cobro, enero(20), "300.00", null));
        asentar(Tipo.COBRO_REGISTRADO, cobro);
        recibir(hecho(Tipo.CUENTA_ABIERTA, abierta, enero(10), "700.00", null));
        asentar(Tipo.CUENTA_ABIERTA, abierta);

        assertThat(fixtura.saldoDe(porCobrar)).isEqualByComparingTo("400.00");
        assertThat(fixtura.saldoDe(ingreso)).isEqualByComparingTo("700.00");
        assertThat(fixtura.saldoDe(banco)).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName("rechaza R-CTB-23: el mismo hecho otra vez, con otro evento, no asienta de nuevo; con otro importe, se rechaza")
    void repetido() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        var original = hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "10.00", null);
        assertThat(recibir(original)).isTrue();
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(recibir(original)).isFalse();
        asentar(Tipo.FACTURA_APROBADA, factura);
        assertThatThrownBy(() -> recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "10.01", null)))
                .isInstanceOf(IllegalArgumentException.class);

        saldos("10.00", "10.00", "0.00");
        assertThat(asientosDe(factura)).hasSize(1);
        assertThat(rechazaLaBase(
                        "INSERT INTO nucleo_financiero.asiento_contable (fecha, glosa, origen_tipo, origen_id, estado) VALUES (now(), 'otro', 'FACTURA_PROVEEDOR', ?, 'CONFIRMADO')",
                        factura))
                .contains("uq_asiento_contable_documento_erp");
    }

    @Test
    @DisplayName("concurrencia: dos replicas con el mismo hecho dejan un asiento")
    void dosALaVez() throws Exception {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        var h = hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "8.00", null);
        Callable<Boolean> replica = () -> {
            boolean nuevo = recibir(h);
            asentar(Tipo.FACTURA_APROBADA, factura);
            return nuevo;
        };
        try (var hilos = Executors.newFixedThreadPool(6)) {
            int nuevos = 0;
            for (var r : hilos.invokeAll(java.util.Collections.nCopies(6, replica))) {
                nuevos += r.get() ? 1 : 0;
            }
            assertThat(nuevos).isEqualTo(1);
        }
        assertThat(asientosDe(factura)).hasSize(1);
        saldos("8.00", "8.00", "0.00");
    }

    @Test
    @DisplayName("cuadre, limite: la anulacion que llega antes que su factura espera; al llegar la factura quedan los dos asientos y cero")
    void anulacionAdelantada() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        assertThat(anular(Tipo.FACTURA_APROBADA, factura, enero(9))).isTrue();
        quedaEnEspera(Tipo.FACTURA_APROBADA, factura, "antes que su documento");

        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(5), "77.00", null));
        asentar(Tipo.FACTURA_APROBADA, factura);
        assertThat(anular(Tipo.FACTURA_APROBADA, factura, enero(9))).isFalse();
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(5), "REVERSADO " + enero(9));
        saldos("0.00", "0.00", "0.00");
    }

    @Test
    @DisplayName("cuadre, limite: una factura tardia conserva su fecha y cae en el primer mes abierto; sin ninguno abierto, espera")
    void mesCerrado() {
        mes(1, "CERRADO");
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(31), "5.00", null));
        quedaEnEspera(Tipo.FACTURA_APROBADA, factura, "mes abierto");
        assertThat(asientosDe(factura)).isEmpty();
        saldos("0.00", "0.00", "0.00");

        UUID febrero = mes(2, "ABIERTO");
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(asientosDe(factura)).containsExactly("CONFIRMADO " + enero(31));
        assertThat(mesesDe(factura)).containsExactly(febrero);
    }

    @Test
    @DisplayName("cuadre, limite: con el banco propio sin confirmar el pago espera; el reintento lo asienta cuando se confirma, una vez")
    void interruptorDelBancoPropio() {
        mes(1, "ABIERTO");
        String codigo = logicas.remove("BANCO_PROPIO");
        UUID pago = UUID.randomUUID();
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(3), "40.00", null));
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(2), "40.00", null));
        quedaEnEspera(Tipo.PAGO_REGISTRADO, pago, "BANCO_PROPIO");
        int antes = enEspera();
        var reintento = new ReintentarHechosDelErp(conTransaccion());

        reintento.correr();
        assertThat(asientosDe(factura)).as("lo que no se puede no tapa a lo que sigue").hasSize(1);
        assertThat(asientosDe(pago)).isEmpty();
        assertThat(enEspera()).isEqualTo(antes - 1);

        logicas.put("BANCO_PROPIO", codigo);
        reintento.correr();
        reintento.correr();

        assertThat(asientosDe(pago)).hasSize(1);
        saldos("40.00", "0.00", "-40.00");
    }

    /** Lo que ve la alarma: cuantos esperan en toda la base. */
    private static int enEspera() {
        return dsl.fetchOne("SELECT cuantos FROM aportes.fn_ops_hechos_contables_en_espera()")
                .get(0, Integer.class);
    }

    /** El trabajo real llama a los metodos de Spring, que abren transaccion; aca la abre la prueba. */
    private AsentarHechosDelErp conTransaccion() {
        var real = hechos;
        return new AsentarHechosDelErp(datos, null, null, null, null, null, null) {
            @Override
            public void asentar(OrigenAsiento origen, UUID origenId) {
                enSuTransaccion.executeWithoutResult(e -> real.asentar(origen, origenId));
            }

            @Override
            public List<HechosDelErpRepositorio.EnEspera> enEspera(OffsetDateTime desde, UUID id, int tope) {
                return enSuTransaccion.execute(e -> real.enEspera(desde, id, tope));
            }
        };
    }

    @Test
    @DisplayName("cuadre, invalido: sin regla, sin cuenta en esa moneda o con fecha futura no se inventa nada: espera")
    void sinRegla() {
        mes(1, "ABIERTO");
        UUID conImpuesto = UUID.randomUUID();
        recibir(new HechoDelErp(
                Tipo.FACTURA_APROBADA,
                conImpuesto,
                enero(2),
                Map.of("TOTAL", bob("113.00"), "NETO", bob("100.00"), "IMPUESTO", bob("13.00")),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty()));
        quedaEnEspera(Tipo.FACTURA_APROBADA, conImpuesto, "regla");

        UUID venta = UUID.randomUUID();
        recibir(new HechoDelErp(
                Tipo.CUENTA_ABIERTA,
                venta,
                enero(2),
                Map.of("TOTAL", bob("5.00")),
                Optional.of("VENTA_SERVICIO"),
                Optional.empty(),
                Optional.empty(),
                Optional.empty()));
        quedaEnEspera(Tipo.CUENTA_ABIERTA, venta, "POR_COBRAR_VENTA_SERVICIO");

        UUID futura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, futura, LocalDate.now(Reloj.ZONA).plusDays(1), "5.00", null));
        quedaEnEspera(Tipo.FACTURA_APROBADA, futura, "todavia no llego");
        saldos("0.00", "0.00", "0.00");
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    @Test
    @DisplayName("cuadre, invalido: la cuenta de gasto elegida se usa si es de egreso y de movimiento; si no, espera")
    void cuentaDeGastoElegida() {
        mes(1, "ABIERTO");
        UUID alquiler = fixtura.cuentaDeMovimiento(codigoCorto(), "EGRESO", "DEUDORA");
        UUID buena = UUID.randomUUID();
        UUID mala = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, buena, enero(2), "9.00", alquiler));
        recibir(hecho(Tipo.FACTURA_APROBADA, mala, enero(2), "9.00", ingreso));

        asentar(Tipo.FACTURA_APROBADA, buena);
        quedaEnEspera(Tipo.FACTURA_APROBADA, mala, "cuenta de gasto");

        assertThat(fixtura.saldoDe(alquiler)).isEqualByComparingTo("9.00");
        saldos("0.00", "9.00", "0.00");
    }

    @Test
    @DisplayName("rechaza R-CTB-24: ni un documento del ERP toca la custodia ni el banco propio se mezcla con plata de la gente")
    void masasSeparadas() {
        mes(1, "ABIERTO");
        UUID custodia = delPlan("1.1.01", "ACTIVO", "DEUDORA");
        UUID usuarios = delPlan("2.1.01", "PASIVO", "ACREEDORA");
        UUID propio = delPlan("1.1.04", "ACTIVO", "DEUDORA");

        logicas.put("BANCO_PROPIO", "1.1.01");
        UUID pago = UUID.randomUUID();
        recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(2), "9.00", null));
        assertThatThrownBy(() -> asentar(Tipo.PAGO_REGISTRADO, pago))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));

        assertThatThrownBy(() -> asientoCuadrado(propio, custodia, "1.00", "mezcla"))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));
        assertThatThrownBy(() -> asientoCuadrado(usuarios, propio, "1.00", "mezcla"))
                .satisfies(e -> assertThat(raizDe(e)).contains("R-CTB-24"));

        asientoCuadrado(custodia, usuarios, "1.00", "la gente carga su billetera");
        asientoCuadrado(propio, ingreso, "1.00", "la empresa cobra");
        assertThat(asientosDe(pago)).isEmpty();
    }

    /** El codigo real, que es lo que mira la regla: otra prueba pudo haberla creado. */
    private UUID delPlan(String codigo, String tipo, String naturaleza) {
        var existente = dsl.fetchOne("SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", codigo);
        return existente == null
                ? fixtura.cuentaDeMovimiento(codigo, tipo, naturaleza)
                : existente.get(0, UUID.class);
    }

    @Test
    @DisplayName("rechaza R-CTB-23: la base no admite un hecho a medias ni con otro origen, y nadie lo edita ni lo borra")
    void completoEInmutable() {
        UUID id = UUID.randomUUID();
        String alta =
                "INSERT INTO nucleo_financiero.hecho_contable_recibido (hecho, origen_tipo, origen_id, fecha, moneda, conceptos, evento_id, correlacion_id) VALUES ('PAGO_REGISTRADO', ?, ?, current_date, 'BOB', ?::jsonb, gen_random_uuid(), gen_random_uuid())";
        assertThat(rechazaLaBase(alta, "FACTURA_PROVEEDOR", id, "{\"TOTAL\":\"1.00\"}"))
                .contains("ck_hecho_contable_origen");
        assertThat(rechazaLaBase(alta, "PAGO_PROVEEDOR", id, "{}")).contains("ck_hecho_contable_completo");
        assertThat(rechazaLaBase(alta, "PAGO_PROVEEDOR", id, null)).contains("ck_hecho_contable_completo");

        recibir(hecho(Tipo.PAGO_REGISTRADO, id, enero(2), "1.00", null));
        for (String sql : List.of(
                "UPDATE nucleo_financiero.hecho_contable_recibido SET fecha = current_date",
                "DELETE FROM nucleo_financiero.hecho_contable_recibido")) {
            assertThatThrownBy(() -> enSuTransaccion.execute(e -> datos.conContexto(comoSistema(), d -> d.execute(sql))))
                    .satisfies(e -> assertThat(raizDe(e)).contains("permission denied"));
        }
    }

    @Test
    @DisplayName("cuadre: el asiento nace con la hora de Bolivia, no con la de Londres")
    void diaDeBolivia() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(1), "2.00", null));
        asentar(Tipo.FACTURA_APROBADA, factura);

        assertThat(dsl.fetchOne("SELECT fecha FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", factura)
                        .get(0, OffsetDateTime.class)
                        .toInstant())
                .isEqualTo(enero(1).atStartOfDay(Reloj.ZONA).toInstant())
                .isNotEqualTo(enero(1).atStartOfDay(ZoneOffset.UTC).toInstant());
    }
}
