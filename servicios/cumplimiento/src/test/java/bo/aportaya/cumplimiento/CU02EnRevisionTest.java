package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.SalidaDiligencia;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-02 · subir de nivel a quien Cumplimiento esta revisando: espera, y a quien opera no se le dice que hay detras. */
class CU02EnRevisionTest extends BaseDeCumplimiento {

    private static final List<String> PAPELES = List.of("CEDULA", "DOMICILIO", "INGRESOS", "ORIGEN_FONDOS");
    private static final OffsetDateTime AYER =
            OffsetDateTime.now(ZoneOffset.UTC).minusDays(1);

    private ContextoSesion analista() {
        return ComoElServicio.operador(ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString())));
    }

    private UUID persona() {
        UUID id = fixtura.usuario();
        new CalificacionRiesgoRepositorio()
                .calificar(
                        dslFixtura,
                        id,
                        "BAJO",
                        "SIMPLIFICADA",
                        6,
                        BigDecimal.ZERO,
                        Optional.of(fixtura.usuario()),
                        "Sintetico",
                        AYER);
        return id;
    }

    private UUID pep() {
        UUID id = persona();
        new DeclaracionPepRepositorio()
                .declarar(
                        dslFixtura,
                        id,
                        true,
                        Optional.of("NACIONAL"),
                        Optional.of("Director"),
                        Optional.of("Ministerio"),
                        AYER);
        return id;
    }

    private UUID conCaso() {
        UUID id = persona();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.caso_investigacion_lft
                    (codigo, usuario_id, analista_id, origen, estado, prioridad, resumen, abierto_en, plazo_limite)
                VALUES (?, ?, ?, 'ALERTA', 'ABIERTO', 'ALTA', 'sintetico', now(), now() + interval '30 days')
                """,
                "LFT-" + id.toString().substring(0, 8),
                id,
                fixtura.usuario());
        return id;
    }

    private UUID conSalidasDetenidas() {
        UUID id = persona();
        dslFixtura.execute(
                "INSERT INTO cumplimiento.freno_de_salidas (usuario_id, causa, origen_id, puesto_en) VALUES (?, 'COINCIDENCIA', ?, now())",
                id,
                UUID.randomUUID());
        return id;
    }

    private SalidaDiligencia elevar(UUID sujeto, ContextoSesion quien) {
        return transaccion.execute(t -> diligenciaCU.ejecutar(
                new EntradaDiligencia(
                        ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()), sujeto, "REFORZADA", PAPELES),
                quien));
    }

    /** Lo que queda guardado de la diligencia, sin quien ni cuando. */
    private String fila(UUID sujeto) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT string_agg((to_jsonb(d) - 'id' - 'usuario_id' - 'aprobada_por' - 'iniciada_en' - 'vence_en')::text, '|')
                          FROM cumplimiento.debida_diligencia d WHERE usuario_id = ?
                        """,
                        sujeto)
                .get(0, String.class);
    }

    private int avisos(UUID sujeto) {
        return contar(
                "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE payload ->> 'usuarioId' = ?::text",
                sujeto.toString());
    }

    @Test
    @DisplayName(
            "Dado una persona con un caso abierto o con las salidas detenidas · Cuando un analista pide subirla de nivel · Entonces la respuesta y lo guardado son los de cualquier diligencia que espera")
    void noSeDistingue() {
        UUID deReferencia = pep();
        SalidaDiligencia referencia = elevar(deReferencia, analista());
        assertThat(referencia.estado()).isEqualTo("PENDIENTE_2DA");
        for (UUID enRevision : List.of(conCaso(), conSalidasDetenidas())) {
            SalidaDiligencia suya = elevar(enRevision, analista());
            assertThat(suya)
                    .usingRecursiveComparison()
                    .ignoringFields("diligenciaId")
                    .isEqualTo(referencia);
            assertThat(fila(enRevision)).isEqualTo(fila(deReferencia));
            assertThat(avisos(enRevision)).isEqualTo(avisos(deReferencia)).isZero();
            // Pedirlo otra vez tampoco dice nada distinto, ni abre otra.
            assertThat(elevar(enRevision, analista()).diligenciaId()).isEqualTo(suya.diligenciaId());
        }
    }

    @Test
    @DisplayName(
            "rechaza completar la segunda revision mientras Cumplimiento la revisa, con un texto que no dice por que")
    void noSeCompleta() {
        for (UUID enRevision : List.of(conCaso(), conSalidasDetenidas())) {
            SalidaDiligencia pendiente = elevar(enRevision, analista());
            ErrorDeNegocio e = catchThrowableOfType(
                    ErrorDeNegocio.class,
                    () -> transaccion.execute(t -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), analista())));
            assertThat(e.codigo().valor()).isEqualTo("AP-CU02-07");
            assertThat(e.getMessage())
                    .isEqualTo("No se puede subir de nivel por ahora: lo esta revisando el equipo correspondiente.");
            assertThat(e.getMessage().toLowerCase(java.util.Locale.ROOT))
                    .doesNotContain("cumplimiento", "caso", "uif", "lista");
            assertThat(e.detalle()).isNullOrEmpty();
            assertThat(contar(
                            "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND nivel_dd_requerido <> 'SIMPLIFICADA'",
                            enRevision))
                    .isZero();
        }
    }

    @Test
    @DisplayName(
            "Dado una diligencia que esperaba por una revisión de Cumplimiento · Cuando la revisión terminó y otra persona da la segunda · Entonces se completa con el riesgo que le toca")
    void alTerminar() {
        UUID sujeto = conCaso();
        SalidaDiligencia pendiente = elevar(sujeto, analista());
        dslFixtura.execute(
                """
                UPDATE cumplimiento.caso_investigacion_lft SET estado = 'CERRADO', decision = 'DESCARTAR', hallazgos = 'sintetico',
                       revisado_por = ?, cerrado_en = now() WHERE usuario_id = ?
                """,
                fixtura.usuario(),
                sujeto);
        SalidaDiligencia salida =
                transaccion.execute(t -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), analista()));
        assertThat(salida.estado()).isEqualTo("COMPLETA");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL AND nivel = 'MEDIO'",
                        sujeto))
                .isEqualTo(1);
    }
}
