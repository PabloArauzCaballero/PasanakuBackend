package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato.EntradaAceptacion;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal;
import bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio;
import bo.aportaya.cumplimiento.infraestructura.DiligenciaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · los caminos de cumplimiento que dispara la PERSONA (permiso PARTICIPANTE en el contrato HTTP), con
 * el ROL REAL del servicio ({@code svc_cumplimiento}, RLS forzada). El resto de las pruebas del servicio corre como el
 * dueno de la base, que ignora politicas de fila y GRANT. Datos sinteticos.
 */
class CUCumplimientoRolRealTest extends BaseDeCumplimiento {

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return casoDeUso.get();
        });
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute("DELETE FROM cumplimiento.aceptacion_contrato");
        dslFixtura.execute("DELETE FROM cumplimiento.contrato_adhesion");
        fixtura.borrarTarifarios();
    }

    @Test
    @DisplayName("EJEC-6 · con svc_cumplimiento, la persona acepta el contrato de adhesion vigente (CU-05)")
    void aceptarContratoConElRolReal() {
        fixtura.tarifarioPublicado();
        UUID contrato = fixtura.contrato("BILLETERA", 3, "VIGENTE");
        ContextoSesion ctx = contexto();

        var salida =
                comoServicio(() -> contratoCU.ejecutar(EntradaAceptacion.simple(ctx.usuarioId(), contrato, 3), ctx));
        var estado = comoServicio(() -> contratoCU.estadoDe(ctx.usuarioId(), "BILLETERA", ctx));

        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.aceptacion_contrato WHERE id = ? AND usuario_id = ?",
                        salida.aceptacionId(),
                        ctx.usuarioId()))
                .isEqualTo(1);
        assertThat(estado.alDia()).isTrue();
    }

    @Test
    @DisplayName(
            "F1.L4.M08 · con svc_cumplimiento y app.rol=PARTICIPANTE, el titular lee su aceptacion de contrato y no la escribe")
    void elTitularLeeSuAceptacionYNoLaEscribe() {
        fixtura.tarifarioPublicado();
        UUID contrato = fixtura.contrato("BILLETERA", 3, "VIGENTE");
        ContextoSesion ctx = contexto();
        comoServicio(() -> contratoCU.ejecutar(EntradaAceptacion.simple(ctx.usuarioId(), contrato, 3), ctx));

        int[] leidasYTocadas = transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            dsl.fetch(
                    "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                    ctx.usuarioId().toString());
            int leidas = dsl.fetchValue(
                                    "SELECT count(*)::int FROM cumplimiento.aceptacion_contrato WHERE usuario_id = ?",
                                    ctx.usuarioId())
                            instanceof Number n
                    ? n.intValue()
                    : -1;
            int tocadas = dsl.execute(
                    "UPDATE cumplimiento.aceptacion_contrato SET version_aceptada = 9 WHERE usuario_id = ?",
                    ctx.usuarioId());
            return new int[] {leidas, tocadas};
        });

        assertThat(leidasYTocadas[0]).as("lee su aceptacion").isEqualTo(1);
        assertThat(leidasYTocadas[1]).as("filas que su UPDATE toca").isZero();
        assertThatThrownBy(() -> transaccion.execute(e -> {
                    dsl.execute("SET LOCAL ROLE svc_cumplimiento");
                    dsl.fetch(
                            "SELECT set_config('app.usuario_id', ?, true), set_config('app.rol', 'PARTICIPANTE', true)",
                            ctx.usuarioId().toString());
                    return dsl.execute(
                            "INSERT INTO cumplimiento.aceptacion_contrato (contrato_adhesion_id, usuario_id,"
                                    + " version_aceptada, hash_evidencia, aceptado_en)"
                                    + " VALUES (?, ?, 3, repeat('a', 64), now())",
                            contrato,
                            ctx.usuarioId());
                }))
                .hasMessageContaining("row-level security");
    }

    @Test
    @DisplayName("EJEC-6 · con svc_cumplimiento, la persona declara que no es PEP (CU-03) y queda su calificacion")
    void declararNoPepConElRolReal() {
        ContextoSesion ctx = contexto();

        var salida = comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));

        assertThat(salida.exigeDiligenciaReforzada()).isFalse();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND NOT es_pep",
                        ctx.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "EJEC-6 · con svc_cumplimiento, la persona declara ser PEP nacional (CU-03) y su diligencia sube a REFORZADA")
    void declararPepConElRolReal() {
        ContextoSesion ctx = contexto();
        var entrada = new EntradaDeclaracion(
                ctx.usuarioId(),
                true,
                Optional.of("NACIONAL"),
                Optional.of("Director de area"),
                Optional.of("Ministerio de Economia"),
                List.of(new BeneficiarioFinal("Beneficiaria Sintetica", "0000001", false, Optional.empty())));

        var salida = comoServicio(() -> pepCU.ejecutar(entrada, ctx));

        assertThat(salida.exigeDiligenciaReforzada()).isTrue();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.beneficiario_final WHERE usuario_id = ?",
                        ctx.usuarioId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.debida_diligencia WHERE usuario_id = ? AND tipo = 'REFORZADA'",
                        ctx.usuarioId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("EJEC-6 · con svc_cumplimiento, A declara lo suyo pero NO puede declarar POR otra persona")
    void declararPorOtraPersonaSeRechazaConElRolReal() {
        ContextoSesion atacante = contexto();
        UUID victima = fixtura.usuario();

        // Primero lo que la elevacion SI permite (sin el arreglo, esto ya falla: es lo que hace roja esta prueba en
        // dev)...
        comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(atacante.usuarioId()), atacante));
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                        atacante.usuarioId()))
                .isEqualTo(1);
        // ...y despues lo que NO: con la misma sesion, declarar por otra persona es un recurso ajeno. D4 (Pablo,
        // 2026-12-08): el caso de uso lo rechaza ANTES de tocar la base con RecursoAjeno (404 por HTTP). Antes salia un
        // 500 por 42501 de la politica de fila (R6-04); la politica sigue ahi como segunda barrera.
        assertThatThrownBy(() -> comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(victima), atacante)))
                .isInstanceOf(bo.aportaya.cumplimiento.aplicacion.RecursoAjeno.class);
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?", victima))
                .isZero();
    }

    /** Lo que deja CU-02 cuando un analista califica: escrito como dueno de la base (fixtura). */
    private UUID calificacionDeAnalista(UUID persona, String nivel, String diligencia) {
        UUID analista = fixtura.usuario();
        new CalificacionRiesgoRepositorio()
                .calificar(
                        dslFixtura,
                        persona,
                        nivel,
                        diligencia,
                        6,
                        BigDecimal.ZERO,
                        Optional.of(analista),
                        "Elevacion por analista (sintetico)",
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(1));
        return analista;
    }

    private String vigente(UUID persona) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT nivel || '/' || nivel_dd_requerido || '/' || coalesce(calificado_por::text, '-')
                          FROM cumplimiento.calificacion_riesgo_cliente
                         WHERE usuario_id = ? AND vigente_hasta IS NULL
                        """,
                        persona)
                .get(0, String.class);
    }

    @Test
    @DisplayName("REV-6 ATQ-8 · con svc_cumplimiento, declararse 'no PEP' NO baja la calificacion ALTO de un analista")
    void autodeclaracionNoBajaLaCalificacionDelAnalista() {
        ContextoSesion persona = contexto();
        UUID analista = calificacionDeAnalista(persona.usuarioId(), "ALTO", "REFORZADA");

        var salida = comoServicio(() -> pepCU.ejecutar(EntradaDeclaracion.noPep(persona.usuarioId()), persona));

        // La declaracion queda registrada (lo que la persona dice)...
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(1);
        // ...pero la calificacion vigente sigue siendo la del analista, intacta.
        assertThat(vigente(persona.usuarioId())).isEqualTo("ALTO/REFORZADA/" + analista);
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(1);
        assertThat(salida.nivelRiesgo()).isEqualTo("ALTO");
    }

    @Test
    @DisplayName("REV-6 R6-01 · con svc_cumplimiento, declararse PEP SI sube una calificacion BAJO a ALTO / REFORZADA")
    void autodeclaracionPuedeSubirLaCalificacion() {
        ContextoSesion persona = contexto();
        calificacionDeAnalista(persona.usuarioId(), "BAJO", "SIMPLIFICADA");
        var entrada = new EntradaDeclaracion(
                persona.usuarioId(),
                true,
                Optional.of("NACIONAL"),
                Optional.of("Director de area"),
                Optional.of("Ministerio de Economia"),
                List.of());

        comoServicio(() -> pepCU.ejecutar(entrada, persona));

        assertThat(vigente(persona.usuarioId())).isEqualTo("ALTO/REFORZADA/-");
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NOT NULL",
                        persona.usuarioId()))
                .isEqualTo(1);
    }

    private static EntradaDeclaracion pepNacional(UUID usuario) {
        return new EntradaDeclaracion(
                usuario,
                true,
                Optional.of("NACIONAL"),
                Optional.of("Director de area"),
                Optional.of("Ministerio de Economia"),
                List.of());
    }

    @Test
    @DisplayName(
            "REV-6 ATQ-11 · con svc_cumplimiento, subir la calificacion NO aleja la proxima revision que agendo el analista")
    void subirNoAlejaLaProximaRevision() {
        ContextoSesion persona = contexto();
        // Analista: MEDIO/AMPLIADA cada 6 meses, calificada hace 175 dias -> la revision vence en pocos dias.
        new CalificacionRiesgoRepositorio()
                .calificar(
                        dslFixtura,
                        persona.usuarioId(),
                        "MEDIO",
                        "AMPLIADA",
                        6,
                        BigDecimal.ZERO,
                        Optional.of(fixtura.usuario()),
                        "Analista (sintetico)",
                        OffsetDateTime.now(ZoneOffset.UTC).minusDays(175));
        var agendada = dslFixtura
                .fetchOne(
                        "SELECT proxima_revision FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        persona.usuarioId())
                .get(0, java.time.LocalDate.class);

        comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona));

        var despues = dslFixtura.fetchOne(
                """
                SELECT nivel || '/' || nivel_dd_requerido AS nivel, proxima_revision
                  FROM cumplimiento.calificacion_riesgo_cliente
                 WHERE usuario_id = ? AND vigente_hasta IS NULL
                """,
                persona.usuarioId());
        assertThat(despues.get("nivel", String.class)).isEqualTo("ALTO/REFORZADA");
        assertThat(despues.get("proxima_revision", java.time.LocalDate.class)).isEqualTo(agendada);
    }

    @Test
    @DisplayName(
            "REV-6 ATQ-12 · con svc_cumplimiento, quien tiene una diligencia COMPLETA de un revisor SI puede declararse PEP")
    void pepConDiligenciaCompletaDeUnRevisor() {
        ContextoSesion persona = contexto();
        var repositorio = new DiligenciaRepositorio();
        UUID previa = repositorio.abrir(
                dslFixtura,
                persona.usuarioId(),
                "AMPLIADA",
                "EN_PROCESO",
                "[]",
                "[]",
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(30));
        repositorio.completar(
                dslFixtura,
                previa,
                fixtura.usuario(),
                OffsetDateTime.now(ZoneOffset.UTC).minusDays(29));

        // Antes: 500 por R-UIF-10 (se cambiaba la etiqueta de la COMPLETA) y la declaracion PEP se perdia.
        var salida = comoServicio(() -> pepCU.ejecutar(pepNacional(persona.usuarioId()), persona));

        assertThat(salida.exigeDiligenciaReforzada()).isTrue();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.declaracion_pep WHERE usuario_id = ? AND es_pep",
                        persona.usuarioId()))
                .isEqualTo(1);
        // La terminada queda como estaba; la reforzada es NUEVA y esta pendiente de su propia revision (91.4).
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT string_agg(tipo || ':' || estado, ',' ORDER BY iniciada_en) FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                                persona.usuarioId())
                        .get(0, String.class))
                .isEqualTo("AMPLIADA:COMPLETA,REFORZADA:EN_PROCESO");
    }
}
