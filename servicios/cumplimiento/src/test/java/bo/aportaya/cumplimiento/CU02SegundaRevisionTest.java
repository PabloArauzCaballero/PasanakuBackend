package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.SalidaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-02 · Cuatro ojos reales de la diligencia de un PEP (R-UIF-10, dec6). */
class CU02SegundaRevisionTest extends BaseDeCumplimiento {

    private static final List<String> PAPELES_ESTANDAR = List.of("CEDULA", "DOMICILIO");

    private SalidaDiligencia elevar(ContextoSesion actor, UUID sujeto, String destino, List<String> documentos) {
        return transaccion.execute(e -> diligenciaCU.ejecutar(
                new EntradaDiligencia(
                        ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()), sujeto, destino, documentos),
                ComoElServicio.operador(actor)));
    }

    private static final List<String> PAPELES_REFORZADA = List.of("CEDULA", "DOMICILIO", "INGRESOS", "ORIGEN_FONDOS");

    private ContextoSesion analistaNuevo() {
        return ContextoSesion.de(
                fixtura.usuario(),
                "BACKOFFICE",
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()));
    }

    /** PEP vigente con calificacion BAJO/SIMPLIFICADA: la declaracion va por el repositorio, sin recalificar. */
    private ContextoSesion personaPep() {
        ContextoSesion ctx = contexto();
        new bo.aportaya.cumplimiento.infraestructura.CalificacionRiesgoRepositorio()
                .calificar(
                        dslFixtura,
                        ctx.usuarioId(),
                        "BAJO",
                        "SIMPLIFICADA",
                        6,
                        java.math.BigDecimal.ZERO,
                        Optional.of(fixtura.usuario()),
                        "Sintetico",
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusDays(1));
        new bo.aportaya.cumplimiento.infraestructura.DeclaracionPepRepositorio()
                .declarar(
                        dslFixtura,
                        ctx.usuarioId(),
                        true,
                        Optional.of("NACIONAL"),
                        Optional.of("Director"),
                        Optional.of("Ministerio"),
                        java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC).minusDays(1));
        return ctx;
    }

    private String celda(String sql, UUID persona) {
        return dslFixtura.fetchOne(sql, persona).get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dado un usuario marcado como PEP · Cuando UN analista da la primera firma · Entonces la diligencia queda PENDIENTE_2DA con su firma del token, sin calificacion nueva ni topes nuevos (R-UIF-10)")
    void criterio2() {
        ContextoSesion persona = personaPep();
        ContextoSesion primero = analistaNuevo();

        SalidaDiligencia salida = elevar(primero, persona.usuarioId(), "REFORZADA", PAPELES_REFORZADA);

        assertThat(salida.estado()).isEqualTo("PENDIENTE_2DA");
        assertThat(salida.limitesNuevos()).isEmpty();
        assertThat(celda(
                        "SELECT estado || ':' || (aprobada_por IS NOT NULL) || ':' || (segunda_revision_por IS NULL) FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo("PENDIENTE_2DA:true:true");
        assertThat(celda(
                        "SELECT aprobada_por::text FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo(primero.usuarioId().toString());
    }

    @Test
    @DisplayName(
            "Dado una diligencia PEP PENDIENTE_2DA · Cuando quien aprobo primero intenta la segunda revision · Entonces AP-CU02-05 y la diligencia sigue pendiente (cuatro ojos reales)")
    void mismaPersonaNoDaLaSegunda() {
        ContextoSesion persona = personaPep();
        ContextoSesion primero = analistaNuevo();
        SalidaDiligencia pendiente = elevar(primero, persona.usuarioId(), "REFORZADA", PAPELES_REFORZADA);

        assertThatThrownBy(
                        () -> transaccion.execute(e -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), primero)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("otra persona");

        assertThat(celda("SELECT estado FROM cumplimiento.debida_diligencia WHERE usuario_id = ?", persona.usuarioId()))
                .isEqualTo("PENDIENTE_2DA");
    }

    @Test
    @DisplayName(
            "Dado una diligencia PEP PENDIENTE_2DA · Cuando OTRA persona da la segunda revision · Entonces queda COMPLETA con las dos firmas distintas, calificacion ALTO y topes publicados · Y repetirla no duplica nada")
    void otraPersonaCompleta() {
        ContextoSesion persona = personaPep();
        ContextoSesion primero = analistaNuevo();
        ContextoSesion segundo = analistaNuevo();
        SalidaDiligencia pendiente = elevar(primero, persona.usuarioId(), "REFORZADA", PAPELES_REFORZADA);

        SalidaDiligencia completa =
                transaccion.execute(e -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), segundo));
        SalidaDiligencia repetida =
                transaccion.execute(e -> segundaRevisionCU.ejecutar(pendiente.diligenciaId(), segundo));

        assertThat(completa.estado()).isEqualTo("COMPLETA");
        assertThat(completa.diligenciaId()).isEqualTo(pendiente.diligenciaId());
        assertThat(repetida.estado()).isEqualTo("COMPLETA");
        assertThat(celda(
                        "SELECT (aprobada_por <> segunda_revision_por) || ':' || segunda_revision_por::text FROM cumplimiento.debida_diligencia WHERE usuario_id = ?",
                        persona.usuarioId()))
                .isEqualTo("true:" + segundo.usuarioId());
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.calificacion_riesgo_cliente WHERE usuario_id = ? AND vigente_hasta IS NULL AND nivel = 'ALTO'",
                        persona.usuarioId()))
                .isEqualTo(1);
        // El reintento no completo otra diligencia, y el nivel de riesgo de la persona no sale por la mensajeria.
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.debida_diligencia WHERE usuario_id = ? AND estado = 'COMPLETA'",
                        persona.usuarioId()))
                .isEqualTo(1);
        assertThat(
                        contar(
                                "SELECT count(*)::int FROM cumplimiento.evento_dominio WHERE jsonb_exists(payload, 'nivelRiesgo')"))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado una diligencia que no espera segunda revision (ya COMPLETA por otra persona, o inexistente) · Cuando alguien la confirma · Entonces AP-CU02-06 o 404, y nada cambia")
    void sinSegundaRevisionPendiente() {
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));
        SalidaDiligencia completa = elevar(analistaNuevo(), ctx.usuarioId(), "ESTANDAR", PAPELES_ESTANDAR);
        assertThat(completa.estado()).isEqualTo("COMPLETA");

        assertThatThrownBy(() ->
                        transaccion.execute(e -> segundaRevisionCU.ejecutar(completa.diligenciaId(), analistaNuevo())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no espera");
        assertThatThrownBy(
                        () -> transaccion.execute(e -> segundaRevisionCU.ejecutar(UUID.randomUUID(), analistaNuevo())))
                .isInstanceOf(bo.aportaya.cumplimiento.aplicacion.RecursoAjeno.class);
    }

    @Test
    @DisplayName(
            "Dado dos firmas iguales o una espera sin primera firma · Cuando se escribe directo en la base · Entonces La base no se fia de la aplicacion: dos firmas iguales se rechazan con ck_ddd_cuatro_ojos y una espera sin primera firma con ck_ddd_pendiente_2da")
    void laBaseRechazaLosCuatroOjosFalsos() {
        UUID persona = fixtura.usuario();
        UUID analista = fixtura.usuario();
        String base =
                "INSERT INTO cumplimiento.debida_diligencia (id, usuario_id, tipo, estado, documentos_requeridos, documentos_recibidos, iniciada_en, aprobada_por, segunda_revision_por, completada_en) VALUES (gen_random_uuid(), '%s', 'ESTANDAR', '%s', '[]', '[]', now(), %s, %s, %s)";
        assertThat(rechazaLaBase(
                        base.formatted(persona, "COMPLETA", "'" + analista + "'", "'" + analista + "'", "now()")))
                .contains("ck_ddd_cuatro_ojos");
        assertThat(rechazaLaBase(base.formatted(persona, "PENDIENTE_2DA", "NULL", "NULL", "NULL")))
                .contains("ck_ddd_pendiente_2da");
    }
}
