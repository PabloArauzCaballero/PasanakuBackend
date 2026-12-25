package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion.EntradaEvento;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje.EntradaPuntaje;
import bo.aportaya.transparencia.dominio.IndicadoresDeReputacion;
import bo.aportaya.transparencia.dominio.PuntajeDeReputacion;
import bo.aportaya.transparencia.infraestructura.ReputacionRepositorio;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-08 / R9-01 · CU-71 recalcular el puntaje, con el rol de produccion ({@code svc_transparencia}).
 *
 * <p>Recalcular CIERRA la vigencia del puntaje anterior y escribe el nuevo (R-REP-02, CU-71 «se cierra la vigencia
 * del puntaje anterior»): el anterior se conserva con su {@code modelo_id} y sus componentes, que son la unica copia
 * de las mediciones con que se calculo. El rol del servicio no tiene DELETE sobre ninguna de las dos tablas.
 */
class CU71RecalcularRolRealTest extends BaseDeTransparencia {

    private static final IndicadoresDeReputacion INDICADORES = new IndicadoresDeReputacion(
            new BigDecimal("0.90"), new BigDecimal("0.05"), new BigDecimal("6000.00"), 2, 0, 0, 14);

    /** Quien recalcula en produccion: un operador con permiso SOPORTE, en sesion de backoffice. */
    private ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private UUID usuarioConHistorial() {
        UUID usuario = fixtura.usuario();
        UUID grupo = fixtura.grupo();
        UUID participante = fixtura.participante(grupo, usuario);
        String[] tipos = {"APORTE_ANTICIPADO", "APORTE_PUNTUAL", "DEUDA_CASTIGADA"};
        String[] referencias = {"OBLIGACION_APORTE", "OBLIGACION_APORTE", "REGISTRO_INCUMPLIMIENTO"};
        for (int i = 0; i < 3; i++) {
            int indice = i;
            transaccion.execute(t -> eventoCU.registrar(
                    new EntradaEvento(
                            usuario,
                            grupo,
                            participante,
                            tipos[indice],
                            referencias[indice],
                            UUID.randomUUID(),
                            "Hecho " + indice,
                            true,
                            OffsetDateTime.now(ZoneOffset.UTC)),
                    ComoElServicio.operador(contextoDe(usuario))));
        }
        return usuario;
    }

    private static List<PuntajeDeReputacion.Medicion> mediciones(String puntualidad) {
        return List.of(
                new PuntajeDeReputacion.Medicion(
                        "PUNTUALIDAD_DE_APORTE", new BigDecimal(puntualidad), new BigDecimal("0.9000")),
                new PuntajeDeReputacion.Medicion("MORA_ACUMULADA", new BigDecimal("3"), new BigDecimal("0.1000")));
    }

    private UUID recalcularComoServicio(UUID usuario, String puntualidad, ContextoSesion ctx) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            return puntajeCU
                    .recalcular(new EntradaPuntaje(usuario, mediciones(puntualidad), List.of(), INDICADORES), ctx)
                    .puntajeId();
        });
    }

    private int contarDe(String sql, Object... parametros) {
        return contar(sql, parametros);
    }

    @Test
    @DisplayName("rls: Dado un usuario con puntaje vigente · Cuando soporte lo recalcula con el rol real del servicio ·"
            + " Entonces queda un solo puntaje vigente, y el anterior se conserva con su vigencia cerrada,"
            + " su modelo y sus componentes, sin borrar nada")
    void recalcularHistorizaElPuntajeConElRolReal() {
        UUID usuario = usuarioConHistorial();

        recalcularComoServicio(usuario, "18", operador());
        UUID primero = (UUID) dslFixtura.fetchValue(
                "SELECT id FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta IS NULL",
                usuario);
        recalcularComoServicio(usuario, "12", operador());

        // Un solo vigente, y es el nuevo.
        assertThat(contarDe(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        usuario))
                .isEqualTo(1);
        assertThat(contarDe(
                        """
                        SELECT count(*)::int FROM transparencia.componente_score c
                          JOIN transparencia.puntaje_reputacion p ON p.id = c.puntaje_id
                         WHERE p.usuario_id = ? AND p.vigente_hasta IS NULL AND c.valor_crudo = 12
                        """,
                        usuario))
                .isEqualTo(1);
        // El anterior sigue: vigencia cerrada justo donde empieza el nuevo, con su modelo y sus dos componentes.
        assertThat(contarDe(
                        """
                        SELECT count(*)::int FROM transparencia.puntaje_reputacion viejo
                          JOIN transparencia.puntaje_reputacion nuevo
                            ON nuevo.usuario_id = viejo.usuario_id AND nuevo.vigente_hasta IS NULL
                         WHERE viejo.id = ? AND viejo.vigente_hasta = nuevo.vigente_desde
                           AND viejo.modelo_id IS NOT NULL
                        """,
                        primero))
                .isEqualTo(1);
        // Uno por factor del modelo, igual que el nuevo: el desglose del anterior queda entero.
        int delNuevo = contarDe(
                """
                SELECT count(*)::int FROM transparencia.componente_score c
                  JOIN transparencia.puntaje_reputacion p ON p.id = c.puntaje_id
                 WHERE p.usuario_id = ? AND p.vigente_hasta IS NULL
                """,
                usuario);
        assertThat(delNuevo).isPositive();
        assertThat(contarDe("SELECT count(*)::int FROM transparencia.componente_score WHERE puntaje_id = ?", primero))
                .isEqualTo(delNuevo);
        assertThat(contarDe(
                        "SELECT count(*)::int FROM transparencia.componente_score WHERE puntaje_id = ? AND valor_crudo = 18",
                        primero))
                .isEqualTo(1);
        assertThat(contarDe("SELECT count(*)::int FROM transparencia.evento_reputacion WHERE usuario_id = ?", usuario))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("rls: El rol real no puede borrar puntajes ni componentes: la historia del puntaje no se destruye")
    void elRolRealNoBorraLaHistoria() {
        for (String tabla : new String[] {"transparencia.puntaje_reputacion", "transparencia.componente_score"}) {
            assertThat(dslFixtura.fetchValue("SELECT has_table_privilege('svc_transparencia', ?, 'DELETE')", tabla))
                    .as(tabla)
                    .isEqualTo(false);
        }
    }

    @Test
    @DisplayName(
            "rls: La política de fila sigue mandando: una sesión de participante con el rol real no cierra la vigencia"
                    + " de ningún puntaje")
    void laPoliticaDeFilaSigueMandando() {
        UUID usuario = usuarioConHistorial();
        recalcularComoServicio(usuario, "18", operador());

        Integer cerradas = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
            dsl.execute("SELECT set_config('app.usuario_id', ?, true)", usuario.toString());
            int n = dsl.execute(
                    "UPDATE transparencia.puntaje_reputacion SET vigente_hasta = now() WHERE usuario_id = ?", usuario);
            t.setRollbackOnly();
            return n;
        });

        assertThat(cerradas).isZero();
        assertThat(contarDe(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta IS NULL",
                        usuario))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: Dado un usuario recalculado dos veces · Cuando se lee su puntaje con ReputacionRepositorio.puntajeDe"
                    + " (lo que usan ConsultarPuntaje y el orden por calificación) con el rol real · Entonces devuelve"
                    + " solo el vigente, el del último cálculo")
    void puntajeDeDevuelveSoloElVigente() {
        UUID usuario = usuarioConHistorial();
        UUID primero = recalcularComoServicio(usuario, "18", operador());
        UUID segundo = recalcularComoServicio(usuario, "12", operador());

        var leido = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            dsl.execute("SELECT set_config('app.rol', 'sistema', true)");
            return new ReputacionRepositorio().puntajeDe(dsl, usuario);
        });

        assertThat(primero).isNotEqualTo(segundo);
        assertThat(leido).isPresent();
        assertThat(leido.get().id()).isEqualTo(segundo);
        assertThat(contarDe("SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", usuario))
                .isEqualTo(2);
    }

    /** El mensaje con que la base rechaza {@code sql} corrido con el rol del servicio y ese app.rol, o "" si lo acepta. */
    private String comoServicioCon(String rol, String sql, UUID id) {
        try {
            transaccion.execute(t -> {
                dsl.execute("SET LOCAL ROLE svc_transparencia");
                dsl.execute("SELECT set_config('app.rol', ?, true)", rol);
                dsl.execute(sql, id);
                dsl.execute("SET CONSTRAINTS ALL IMMEDIATE");
                t.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    @Test
    @DisplayName("rls: R9-08 · Dado un puntaje recalculado · Cuando el sistema o soporte intentan reescribir el puntaje"
            + " cerrado, el vigente o el valor crudo de un componente con el rol real · Entonces la base lo"
            + " rechaza y la historia queda como se calculó")
    void laHistoriaDelPuntajeNoSeReescribe() {
        UUID usuario = usuarioConHistorial();
        UUID cerrado = recalcularComoServicio(usuario, "18", operador());
        UUID vigente = recalcularComoServicio(usuario, "12", operador());

        for (String rol : new String[] {"sistema", "BACKOFFICE"}) {
            assertThat(comoServicioCon(
                            rol,
                            "UPDATE transparencia.puntaje_reputacion SET nivel_confianza = 'EN_OBSERVACION', modelo_version = 'v9' WHERE id = ?",
                            cerrado))
                    .as(rol + " · puntaje cerrado")
                    .contains("R-REP-02")
                    .contains("ya cerró su vigencia");
            assertThat(comoServicioCon(
                            rol,
                            "UPDATE transparencia.puntaje_reputacion SET modelo_version = 'v9' WHERE id = ?",
                            vigente))
                    .as(rol + " · puntaje vigente")
                    .contains("solo se puede cerrar la vigencia");
            assertThat(comoServicioCon(
                            rol,
                            "UPDATE transparencia.componente_score SET valor_crudo = 99 WHERE puntaje_id = ?",
                            cerrado))
                    .as(rol + " · componente")
                    .contains("permission denied for table componente_score");
        }
        assertThat(contarDe(
                        "SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE id = ? AND modelo_version <> 'v9'",
                        cerrado))
                .isEqualTo(1);
        assertThat(contarDe(
                        "SELECT count(*)::int FROM transparencia.componente_score WHERE puntaje_id = ? AND valor_crudo = 99",
                        cerrado))
                .isZero();
    }
}
