package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros;
import bo.aportaya.erp.aplicacion.CU106ListarEstadosFinancieros.EstadoGenerado;
import bo.aportaya.erp.infraestructura.BitacoraDeAccesos;
import bo.aportaya.erp.infraestructura.EstadosFinancierosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-106 · los estados ya generados, por paginas y con rastro de quien los vio. Con el rol del servicio y PostgreSQL real. */
class CU106ListadoTest extends BaseDeErp {

    /** Despues de todo lo que generan las demas pruebas: la primera pagina es la de este caso. */
    private static final AtomicInteger ANIO = new AtomicInteger(3500);

    private final CU106ListarEstadosFinancieros listado = new CU106ListarEstadosFinancieros(
            new Datos(dsl), new EstadosFinancierosRepositorio(), new BitacoraDeAccesos(), Reloj.delSistema());
    private int anio;
    private UUID ejercicioId;
    private ContextoSesion auditor;

    @BeforeEach
    void escenario() {
        anio = ANIO.incrementAndGet();
        auditor = contextoDe(fixtura.usuario());
        ejercicioId = UUID.randomUUID();
        dslFixtura.execute(
                "INSERT INTO erp.ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado) VALUES (?, ?, make_date(?, 1, 1), make_date(?, 12, 31), 'ABIERTO')",
                ejercicioId,
                anio,
                anio,
                anio);
    }

    private UUID generado(int mes, boolean cerradoAntes) {
        UUID periodo = UUID.randomUUID();
        UUID estado = UUID.randomUUID();
        OffsetDateTime momento = OffsetDateTime.parse("%d-%02d-15T10:00:00Z".formatted(anio, mes));
        dslFixtura.execute(
                """
                INSERT INTO erp.periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado)
                VALUES (?, ?, ?, make_date(?, ?, 1), make_date(?, ?, 28), 'CERRADO')
                """,
                periodo,
                ejercicioId,
                (short) mes,
                anio,
                mes,
                anio,
                mes);
        dslFixtura.execute("ALTER TABLE erp.cierre_periodo_contable DISABLE TRIGGER USER");
        dslFixtura.execute(
                """
                INSERT INTO erp.cierre_periodo_contable (periodo_contable_id, cerrado_por, cerrado_en, total_debe, total_haber)
                VALUES (?, ?, ?::timestamptz, 0, 0)
                """,
                periodo,
                auditor.usuarioId(),
                cerradoAntes ? momento.minusDays(1) : momento.plusDays(1));
        dslFixtura.execute("ALTER TABLE erp.cierre_periodo_contable ENABLE TRIGGER USER");
        // Como los guardados antes de sellar la situacion: no la traen y la dice la fecha del cierre.
        dslFixtura.execute("ALTER TABLE erp.estado_financiero_generado DISABLE TRIGGER tg_estado_financiero_situacion");
        dslFixtura.execute(
                """
                INSERT INTO erp.estado_financiero_generado
                    (id, periodo_contable_id, tipo, generado_en, generado_por, hash_contenido, datos)
                VALUES (?, ?, 'BALANCE_GENERAL', ?::timestamptz, ?, repeat('a', 64), '{}'::jsonb)
                """,
                estado,
                periodo,
                momento,
                auditor.usuarioId());
        dslFixtura.execute("ALTER TABLE erp.estado_financiero_generado ENABLE TRIGGER tg_estado_financiero_situacion");
        return estado;
    }

    private int rastros(UUID estado) {
        return contar(
                "SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad_id = ? AND accion = 'ACCESO_DATOS' AND actor_usuario_id = ?",
                estado,
                auditor.usuarioId());
    }

    private CU106ListarEstadosFinancieros.Pagina pagina(Optional<OffsetDateTime> antes, Optional<UUID> id) {
        return transaccion.execute(t -> listado.listar(antes, id, 2, auditor));
    }

    @Test
    @DisplayName(
            "Dados tres estados generados · Cuando Auditoría los lista de a dos · Entonces los ve una vez cada uno, del más"
                    + " nuevo al más viejo, y cada uno visto deja su rastro")
    void porPaginas() {
        UUID enero = generado(1, true);
        UUID febrero = generado(2, false);
        UUID marzo = generado(3, true);

        var primera = pagina(Optional.empty(), Optional.empty());
        assertThat(primera.items()).extracting(EstadoGenerado::id).containsExactly(marzo, febrero);
        assertThat(primera.items()).extracting(EstadoGenerado::provisorio).containsExactly(false, true);
        assertThat(primera.items().get(0).anio()).isEqualTo(anio);
        assertThat(primera.items().get(0).mes()).isEqualTo(3);
        assertThat(rastros(enero)).as("todavia no se lo mostro").isZero();

        var segunda = pagina(primera.proximoAntesDe(), primera.proximoAntesDeId());
        assertThat(segunda.items().get(0).id()).isEqualTo(enero);
        assertThat(List.of(rastros(enero), rastros(febrero), rastros(marzo))).containsExactly(1, 1, 1);
    }

    @Test
    @DisplayName("rechaza medio cursor, y no deja rastro de lo que no mostró")
    void medioCursor() {
        UUID estado = generado(4, true);
        assertThatThrownBy(() -> pagina(Optional.of(OffsetDateTime.now()), Optional.empty()))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU106-07"));
        assertThat(rastros(estado)).isZero();
    }
}
