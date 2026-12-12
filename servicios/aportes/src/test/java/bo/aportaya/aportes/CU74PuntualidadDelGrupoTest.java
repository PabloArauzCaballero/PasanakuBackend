package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConsultarPuntualidadDelGrupo;
import bo.aportaya.aportes.aplicacion.ConsultarPuntualidadDelGrupo.Puntualidad;
import bo.aportaya.aportes.infraestructura.PuntualidadRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S7.M3 · la puntualidad de las cuotas de un grupo, contra PostgreSQL real y con la identidad
 * {@code SERVICIO_TRANSPARENCIA}. Datos sinteticos. Correcto (pagada a tiempo = puntual y todo resuelto); limite (pagada el
 * dia del vencimiento es puntual, un dia despues no; pendiente deja el grupo sin resolver; una cuota anulada no existe; un
 * grupo sin cuotas es 200 vacio); invalido (cualquier otra identidad se rechaza sin leer).
 */
class CU74PuntualidadDelGrupoTest extends BaseDeAportes {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static ConsultarPuntualidadDelGrupo consulta() {
        return new ConsultarPuntualidadDelGrupo(new Datos(dsl), new PuntualidadRepositorio());
    }

    private static ContextoSesion como(String rol) {
        return ContextoSesion.de(
                UUID.randomUUID(), rol, new Traza(UUID.randomUUID().toString()));
    }

    private Puntualidad de(UUID grupo) {
        return transaccion.execute(t -> consulta().de(grupo, como("SERVICIO_TRANSPARENCIA")));
    }

    /** Deja la cuota en el estado dado; el pago efectivo es {@code vencimiento + diasDespues} a mediodia de Bolivia. */
    private void estado(UUID obligacion, String estado, Integer diasDespuesDelVencimiento) {
        dslFixtura.execute(
                """
                UPDATE aportes.obligacion_aporte
                   SET estado = ?,
                       fecha_pago_efectivo = CASE WHEN ?::int IS NULL THEN NULL
                           ELSE ((fecha_vencimiento + ?::int)::timestamp + interval '12 hours')
                                AT TIME ZONE 'America/La_Paz' END
                 WHERE id = ?
                """,
                estado,
                diasDespuesDelVencimiento,
                diasDespuesDelVencimiento,
                obligacion);
    }

    @Test
    @DisplayName("correcto: una cuota PAGADA antes de vencer es puntual y, resuelta, el grupo queda resuelto")
    void pagadaATiempo() {
        var o = fixtura.obligacion(fixtura.usuario(), "500.00", 5);
        estado(o.id(), "PAGADO", -2);

        var salida = de(o.grupoId());

        assertThat(salida.resueltas()).isTrue();
        assertThat(salida.participantes()).hasSize(1);
        assertThat(salida.participantes().get(0).participanteId()).isEqualTo(o.participanteId());
        assertThat(salida.participantes().get(0).cuotas()).singleElement().satisfies(c -> {
            assertThat(c.obligacionId()).isEqualTo(o.id());
            assertThat(c.puntual()).isTrue();
        });
    }

    @Test
    @DisplayName("limite: pagada el DIA del vencimiento es puntual; un dia despues NO; ambas quedan resueltas")
    void bordeDelVencimiento() {
        var enFecha = fixtura.obligacion(fixtura.usuario(), "500.00", 5);
        estado(enFecha.id(), "PAGADO", 0);
        var tarde = fixtura.obligacion(fixtura.usuario(), "500.00", 5);
        estado(tarde.id(), "PAGADO", 1);

        assertThat(de(enFecha.grupoId()).participantes().get(0).cuotas().get(0).puntual())
                .isTrue();
        var salidaTarde = de(tarde.grupoId());
        assertThat(salidaTarde.participantes().get(0).cuotas().get(0).puntual()).isFalse();
        assertThat(salidaTarde.resueltas()).isTrue();
    }

    @Test
    @DisplayName(
            "limite: pendiente, en mora o pagada a medias dejan el grupo SIN resolver y no son puntuales; "
                    + "condonada, exonerada y cubierta por el fondo estan resueltas pero NO son puntuales; la anulada no existe")
    void estadosQueNoSonPuntuales() {
        for (String estado : new String[] {"PENDIENTE", "EN_MORA", "PAGADO_PARCIAL", "VENCIDO"}) {
            var o = fixtura.obligacion(fixtura.usuario(), "500.00", 5);
            estado(o.id(), estado, null);
            var s = de(o.grupoId());
            assertThat(s.resueltas()).as(estado).isFalse();
            assertThat(s.participantes().get(0).cuotas().get(0).puntual())
                    .as(estado)
                    .isFalse();
        }
        for (String estado : new String[] {"CONDONADO", "EXONERADO", "CUBIERTO_POR_GARANTIA"}) {
            var o = fixtura.obligacion(fixtura.usuario(), "500.00", 5);
            estado(o.id(), estado, null);
            var s = de(o.grupoId());
            assertThat(s.resueltas()).as(estado).isTrue();
            assertThat(s.participantes().get(0).cuotas().get(0).puntual())
                    .as(estado)
                    .isFalse();
        }
        var anulada = fixtura.obligacion(fixtura.usuario(), "500.00", 5);
        estado(anulada.id(), "ANULADO", null);
        assertThat(de(anulada.grupoId()).participantes()).isEmpty();
    }

    @Test
    @DisplayName("limite: un grupo sin cuotas (o inexistente) es una respuesta valida: lista vacia, no error")
    void grupoSinCuotas() {
        var s = de(UUID.randomUUID());

        assertThat(s.participantes()).isEmpty();
        assertThat(s.resueltas()).isTrue();
    }

    @Test
    @DisplayName("invalido: cualquier identidad que no sea SERVICIO_TRANSPARENCIA se rechaza sin leer")
    void otraIdentidad() {
        var o = fixtura.obligacion(fixtura.usuario(), "100.00", 5);
        for (String rol : new String[] {"SERVICIO_GARANTIA", "SERVICIO_ENTREGAS", "PARTICIPANTE", "CONTABILIDAD"}) {
            assertThatThrownBy(() -> transaccion.execute(t -> consulta().de(o.grupoId(), como(rol))))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("SERVICIO_TRANSPARENCIA");
        }
    }
}
