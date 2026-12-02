package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion.EntradaEvento;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje.EntradaPuntaje;
import bo.aportaya.transparencia.dominio.IndicadoresDeReputacion;
import bo.aportaya.transparencia.dominio.PuntajeDeReputacion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-08 · CU-71 recalcular el puntaje, con el rol de produccion ({@code svc_transparencia}).
 *
 * <p>Recalcular reemplaza el puntaje vigente: borra el anterior y sus componentes (un solo puntaje por usuario,
 * R-REP-02) y escribe el nuevo. Las demas pruebas de CU-71 corren como el dueño de la base; con el rol real, sin
 * DELETE, el segundo calculo de cualquier usuario moria con 42501 y el puntaje quedaba congelado en el primero.
 * Los eventos de los que sale el puntaje son append-only y no se tocan.
 */
class CU71RecalcularRolRealTest extends BaseDeTransparencia {

    private static final IndicadoresDeReputacion INDICADORES = new IndicadoresDeReputacion(
            new BigDecimal("0.90"), new BigDecimal("0.05"), new BigDecimal("6000.00"), 2, 0, 0, 14);

    /** Quien recalcula en produccion: un operador con permiso SOPORTE, en sesion de backoffice. */
    private ContextoSesion operador() {
        return ContextoSesion.de(fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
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
                    contextoDe(usuario)));
        }
        return usuario;
    }

    private static List<PuntajeDeReputacion.Medicion> mediciones(String puntualidad) {
        return List.of(
                new PuntajeDeReputacion.Medicion(
                        "PUNTUALIDAD_DE_APORTE", new BigDecimal(puntualidad), new BigDecimal("0.9000")),
                new PuntajeDeReputacion.Medicion("MORA_ACUMULADA", new BigDecimal("3"), new BigDecimal("0.1000")));
    }

    private void recalcularComoServicio(UUID usuario, String puntualidad, ContextoSesion ctx) {
        transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            return puntajeCU.recalcular(
                    new EntradaPuntaje(usuario, mediciones(puntualidad), List.of(), INDICADORES), ctx);
        });
    }

    @Test
    @DisplayName(
            "Dado un usuario con puntaje vigente · Cuando soporte lo recalcula con el rol real del servicio ·"
                    + " Entonces queda un solo puntaje, con los componentes del último cálculo, y los eventos intactos")
    void recalcularReemplazaElPuntajeConElRolReal() {
        UUID usuario = usuarioConHistorial();

        recalcularComoServicio(usuario, "18", operador());
        UUID primero = (UUID) dsl.fetchValue(
                "SELECT id FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", usuario);
        recalcularComoServicio(usuario, "12", operador());

        assertThat(contar("SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", usuario))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE id = ?", primero))
                .isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM transparencia.componente_score c
                          JOIN transparencia.puntaje_reputacion p ON p.id = c.puntaje_id
                         WHERE p.usuario_id = ? AND c.valor_crudo = 12
                        """,
                        usuario))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM transparencia.componente_score WHERE puntaje_id = ?", primero))
                .isZero();
        assertThat(contar("SELECT count(*)::int FROM transparencia.evento_reputacion WHERE usuario_id = ?", usuario))
                .isEqualTo(3);
    }

    @Test
    @DisplayName(
            "Con el permiso de borrado, la política de fila sigue mandando: una sesión de participante con el rol"
                    + " real no borra el puntaje de nadie")
    void laPoliticaDeFilaSigueMandando() {
        UUID usuario = usuarioConHistorial();
        recalcularComoServicio(usuario, "18", operador());

        Integer borradas = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_transparencia");
            dsl.execute("SELECT set_config('app.rol', 'PARTICIPANTE', true)");
            dsl.execute("SELECT set_config('app.usuario_id', ?, true)", usuario.toString());
            int n = dsl.execute("DELETE FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", usuario);
            t.setRollbackOnly();
            return n;
        });

        assertThat(borradas).isZero();
        assertThat(contar("SELECT count(*)::int FROM transparencia.puntaje_reputacion WHERE usuario_id = ?", usuario))
                .isEqualTo(1);
    }
}
