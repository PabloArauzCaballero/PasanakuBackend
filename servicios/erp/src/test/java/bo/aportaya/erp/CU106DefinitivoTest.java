package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.aplicacion.CU106DescargarEstadoFinanciero;
import bo.aportaya.erp.aplicacion.CU106GenerarEstadoFinanciero;
import bo.aportaya.erp.dominio.DocumentoDeEstadoFinanciero;
import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos;
import bo.aportaya.erp.infraestructura.EstadosFinancierosRepositorio;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.erp.infraestructura.PresupuestoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-106, 2a · el provisorio de un mes abierto no ocupa el lugar del definitivo, y cada documento dice cual es. */
class CU106DefinitivoTest extends BaseDeErp {

    private static final AtomicInteger ANIO = new AtomicInteger(1760);

    private ContextoSesion ctx;
    private UUID enero;
    private UUID activo;
    private UUID pasivo;

    @BeforeEach
    void mesAbiertoConMovimientos() {
        int anio = ANIO.incrementAndGet();
        ctx = contextoDe(fixtura.usuario());
        UUID ejercicio =
                transaccion.execute(t -> periodoCU.abrirEjercicio(anio, ctx)).ejercicioId();
        enero = dslFixtura
                .fetchOne("SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = 1", ejercicio)
                .get(0, UUID.class);
        activo = fixtura.cuenta("1301-V" + anio, "ACTIVO", "DEUDORA");
        pasivo = fixtura.cuenta("2301-V" + anio, "PASIVO", "ACREEDORA");
        fixtura.asiento(enero, activo, pasivo, "6000.00", ctx.usuarioId());
    }

    private void cerrar() {
        // Con la hora de verdad y no la de la fixtura, que es futura: lo generado despues tiene que quedar despues.
        var cierre = new CU100AbrirCerrarPeriodo(
                new Datos(dsl),
                new PeriodoRepositorio(),
                libro,
                new Outbox("erp"),
                Reloj.delSistema(),
                transaccion.getTransactionManager());
        transaccion.execute(t -> cierre.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx));
    }

    private String documento(UUID id) {
        var descarga = new CU106DescargarEstadoFinanciero(
                new Datos(dsl), new EstadosFinancierosRepositorio(), new BitacoraDeAccesos(), Reloj.delSistema());
        return new String(transaccion.execute(t -> descarga.descargar(id, ctx)).contenido(), StandardCharsets.UTF_8);
    }

    private int guardados() {
        return contar("SELECT count(*)::int FROM erp.estado_financiero_generado WHERE periodo_contable_id = ?", enero);
    }

    @Test
    @DisplayName("Dado un balance provisorio de un mes abierto · Cuando el mes cierra y se lo vuelve a pedir ·"
            + " Entonces se crea el definitivo, el provisorio queda intacto y cada documento dice cuál es")
    void despuesDelCierre() {
        var provisorio = estadoCU.generar(enero, "BALANCE_GENERAL", ctx);
        String antes = documento(provisorio.estadoId());
        fixtura.asiento(enero, activo, pasivo, "500.00", ctx.usuarioId());
        cerrar();

        var definitivo = estadoCU.generar(enero, "BALANCE_GENERAL", ctx);

        assertThat(documento(definitivo.estadoId()))
                .contains("\"situacion\":\"DEFINITIVO\"")
                .contains("6500");
        assertThat(documento(provisorio.estadoId())).isEqualTo(antes).contains("\"situacion\":\"PROVISORIO\"");
        for (var caso : java.util.Map.of(provisorio, "PROVISORIO", definitivo, "DEFINITIVO")
                .entrySet()) {
            assertThat(contar(
                            """
                            SELECT count(*)::int FROM erp.evento_dominio
                             WHERE tipo = 'erp.estado_financiero_generado' AND agregado_id = ? AND payload->>'situacion' = ?
                            """,
                            caso.getKey().estadoId(),
                            caso.getValue()))
                    .isEqualTo(1);
        }
        assertThat(definitivo.hashContenido()).isNotEqualTo(provisorio.hashContenido());
        assertThat(guardados()).isEqualTo(2);
        assertThatThrownBy(() -> estadoCU.generar(enero, "BALANCE_GENERAL", ctx))
                .hasMessageContaining("Ya existe un BALANCE_GENERAL");
        assertThat(guardados()).isEqualTo(2);
    }

    /** Un guardado de antes de sellar la situacion, generado antes o despues del cierre. */
    private UUID antiguo(boolean despuesDelCierre) {
        String texto = "{\"tipo\":\"BALANCE_GENERAL\",\"renglones\":[{\"concepto\":\"Activo\",\"monto\":\"6000.00\"}]}";
        UUID id = UUID.randomUUID();
        dslFixtura.execute("ALTER TABLE erp.estado_financiero_generado DISABLE TRIGGER tg_estado_financiero_situacion");
        dslFixtura.execute(
                """
                INSERT INTO erp.estado_financiero_generado
                    (id, periodo_contable_id, tipo, generado_en, generado_por, hash_contenido, datos)
                SELECT ?, ?, 'BALANCE_GENERAL',
                       (SELECT max(cerrado_en) FROM erp.cierre_periodo_contable WHERE periodo_contable_id = ?)
                         + make_interval(secs => ?), ?, ?, ?::jsonb
                """,
                id,
                enero,
                enero,
                despuesDelCierre ? 1 : -1,
                ctx.usuarioId(),
                DocumentoDeEstadoFinanciero.sha256(texto),
                texto);
        dslFixtura.execute("ALTER TABLE erp.estado_financiero_generado ENABLE TRIGGER tg_estado_financiero_situacion");
        return id;
    }

    @Test
    @DisplayName("compensa: un provisorio guardado antes de esta regla no impide el definitivo, y se sigue descargando")
    void provisorioAntiguo() {
        cerrar();
        UUID viejo = antiguo(false);

        var definitivo = estadoCU.generar(enero, "BALANCE_GENERAL", ctx);

        assertThat(definitivo.provisorio()).isFalse();
        assertThat(documento(viejo)).doesNotContain("situacion").contains("6000.00");
    }

    @Test
    @DisplayName("rechaza un segundo definitivo aunque el primero sea de antes de esta regla, tambien en la base")
    void definitivoAntiguo() {
        cerrar();
        antiguo(true);

        assertThatThrownBy(() -> estadoCU.generar(enero, "BALANCE_GENERAL", ctx))
                .hasMessageContaining("Ya existe un BALANCE_GENERAL definitivo");
        assertThat(insertar("DEFINITIVO")).contains("R-CTB-08").contains("ya tiene su");
    }

    @Test
    @DisplayName("rechaza un definitivo con el mes abierto, un provisorio con el mes cerrado y uno que no dice cual es")
    void situacionFalsa() {
        assertThat(insertar("DEFINITIVO")).contains("R-CTB-08").contains("PROVISORIO");
        cerrar();
        assertThat(insertar("PROVISORIO")).contains("R-CTB-08").contains("DEFINITIVO");
        assertThat(insertar(null)).contains("R-CTB-08").contains("DEFINITIVO");
    }

    private String insertar(String situacion) {
        return rechazaLaBase(
                """
                INSERT INTO erp.estado_financiero_generado
                    (periodo_contable_id, tipo, generado_en, generado_por, hash_contenido, datos)
                VALUES (?, 'BALANCE_GENERAL', now(), ?, 'x', jsonb_build_object('situacion', ?::text))
                """,
                enero,
                ctx.usuarioId(),
                situacion);
    }

    @Test
    @DisplayName("concurrencia: si el mes cierra mientras se lee el libro, se vuelve a leer y sale el definitivo")
    void cierraMientrasSeLee() {
        var lecturas = new AtomicInteger();
        LibroContable queCierra = new LibroContableDeEnsayo(dslFixtura) {
            @Override
            public Optional<SaldosDelPeriodo> saldosDelPeriodo(UUID periodo) {
                var leido = super.saldosDelPeriodo(periodo);
                if (lecturas.incrementAndGet() == 1) {
                    fixtura.asiento(enero, activo, pasivo, "500.00", ctx.usuarioId());
                    cerrar();
                }
                return leido;
            }
        };
        var estado = new CU106GenerarEstadoFinanciero(
                        new Datos(dsl),
                        new PresupuestoRepositorio(),
                        new PeriodoRepositorio(),
                        queCierra,
                        new Outbox("erp"),
                        Reloj.delSistema(),
                        transaccion.getTransactionManager())
                .generar(enero, "BALANCE_GENERAL", ctx);

        assertThat(lecturas).hasValue(2);
        assertThat(estado.provisorio()).isFalse();
        assertThat(documento(estado.estadoId())).contains("DEFINITIVO").contains("6500");
        assertThat(guardados()).isEqualTo(1);
    }
}
