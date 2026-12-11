package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * B-39 · la lectura de las obligaciones de quien paga, con el ROL REAL de la base ({@code svc_aportes}): cada conexion
 * de este caso de uso hace {@code SET ROLE svc_aportes}, como en produccion (el resto de la suite conecta como dueno).
 *
 * <p>La pertenencia participante -> usuario es de {@code grupos}: aca la contesta un DOBLE declarado de
 * {@link HechosDeGrupos} (regla 65), ejercitado en sus tres niveles: es del usuario, no es del usuario, y
 * {@code grupos} no contesta (falla cerrado con AP-CU21-07). Pendiente de verificar contra {@code grupos} real.
 */
class CU21ObligacionesDelParticipanteTest extends BaseDeObligacionesDelParticipante {

    @Test
    @DisplayName("rls: con svc_aportes la persona ve SU obligacion con el saldo pendiente exacto (esperado + recargo -"
            + " pagado), su moneda, vencimiento, estado y periodo (B-39)")
    void veSuObligacion() {
        Caso c = caso();
        dslFixtura.execute(
                """
                UPDATE aportes.obligacion_aporte
                   SET monto_recargo = 25.00, monto_pagado = 100.00, estado = 'PAGADO_PARCIAL'
                 WHERE id = ?
                """,
                c.primera().id());

        Optional<ObligacionAPagar> vista = consulta.una(c.primera().id(), como(c.usuario()));

        assertThat(vista).isPresent();
        var o = vista.get();
        assertThat(o.pendiente()).isEqualTo(Dinero.de("425.00", Moneda.BOB));
        assertThat(o.estado()).isEqualTo("PAGADO_PARCIAL");
        // El vencimiento es del dia de Bolivia (la fixtura usa el mismo dia que Reloj.hoy()).
        assertThat(o.vence())
                .isEqualTo(LocalDate.now(java.time.ZoneId.of("America/La_Paz")).plusDays(10));
        assertThat(o.periodoId()).isEqualTo(c.periodo());
        assertThat(o.grupoId()).isEqualTo(c.primera().grupoId());
        assertThat(o.tipo()).isEqualTo("APORTE_PERIODICO");
    }

    @Test
    @DisplayName(
            "rechaza mostrar la obligacion de otra persona: vacio, la web contesta 404 sin confirmar que existe (B-39)")
    void noMuestraLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(consulta.una(c.primera().id(), como(otraPersona))).isEmpty();
    }

    @Test
    @DisplayName("rechaza una obligacion que no existe con la misma respuesta que una ajena: vacio (B-39)")
    void inexistente() {
        Caso c = caso();

        assertThat(consulta.una(UUID.randomUUID(), como(c.usuario()))).isEmpty();
    }

    @Test
    @DisplayName("rechaza afirmar la pertenencia si grupos no contesta (AP-CU21-07): falla cerrado, no muestra nada"
            + " (B-39)")
    void gruposCaido() {
        Caso c = caso();
        grupos.caido = true;

        assertThatThrownBy(() -> consulta.una(c.primera().id(), como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThatThrownBy(() -> consulta.abiertas(
                        c.primera().participanteId(), 20, Optional.empty(), Optional.empty(), como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rls: el rol de las conexiones de esta prueba es svc_aportes, no el dueno de la base (B-39)")
    void elRolEsElDelServicio() {
        // Control de la prueba: si el SET ROLE no se aplicara, todo lo anterior estaria corriendo como superusuario.
        String url = System.getenv("APORTAYA_TEST_DB_URL");
        var c = url != null && !url.isBlank() ? null : BaseDePrueba.contenedor();
        DataSource fuente = c == null
                ? new ConRolDeServicio(
                        url,
                        System.getenv().getOrDefault("APORTAYA_TEST_DB_USER", "pasanaku"),
                        System.getenv().getOrDefault("APORTAYA_TEST_DB_PASSWORD", ""))
                : new ConRolDeServicio(c.getJdbcUrl(), c.getUsername(), c.getPassword());
        String rol = DSL.using(fuente, SQLDialect.POSTGRES)
                .fetchOne("SELECT current_user")
                .get(0, String.class);
        assertThat(rol).isEqualTo("svc_aportes");
    }
}
