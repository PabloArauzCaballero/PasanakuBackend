package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import bo.aportaya.cumplimiento.aplicacion.ConsultarEfectoDelReclamo;
import bo.aportaya.cumplimiento.infraestructura.ReclamoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Si un reclamo frena restringir a la persona (CU-27), preguntado por la cuenta de garantia contra la base real. */
class CU52FrenoDeReclamoTest extends BaseDeCumplimiento {

    private static final String IP = "10.0.0.7";

    private UUID persona;
    private String punto;
    private ContextoSesion garantia;
    private ConsultarEfectoDelReclamo efectos;

    @BeforeEach
    void escenario() {
        persona = fixtura.usuario();
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        garantia = sesion(fixtura.usuario(), "BACKOFFICE");
        efectos = new ConsultarEfectoDelReclamo(new Datos(dsl), new ReclamoRepositorio(), Reloj.delSistema(), 30);
    }

    private static ContextoSesion sesion(UUID usuario, String rol) {
        return ContextoSesion.de(usuario, rol, new Traza(UUID.randomUUID().toString()));
    }

    private UUID reclama() {
        return transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(
                                persona, punto, "COMISION", "APORTE", null, "Ya habia pagado esa cuota.", "APP"),
                        sesion(persona, "PARTICIPANTE")))
                .reclamoId();
    }

    private boolean frena(ContextoSesion quien) {
        return Boolean.TRUE.equals(transaccion.execute(t -> efectos.frenaLaDeuda(persona, quien, IP)));
    }

    private int rastros() {
        return contar(
                "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_afectado_id = ? AND usuario_consultor_id = ? AND justificacion LIKE 'CU-27:%'",
                persona, garantia.usuarioId());
    }

    @Test
    @DisplayName(
            "rechaza · Dada una persona sin reclamos · Cuando ingresa uno y despues desiste · Entonces frena solo mientras esta abierto, y cada consulta deja su rastro")
    void frenaMientrasEstaAbierto() {
        assertThat(frena(garantia)).isFalse();
        UUID reclamo = reclama();
        assertThat(frena(garantia)).isTrue();
        transaccion.execute(t -> respuestaCU.responder(
                new EntradaRespuesta(reclamo, "DESISTIDO", "La persona desistio", null),
                sesion(fixtura.usuario(), "BACKOFFICE")));
        assertThat(frena(garantia)).isFalse();
        assertThat(rastros()).isEqualTo(3);
    }

    @Test
    @DisplayName(
            "rechaza · Dado un reclamo abierto · Cuando pregunta una cuenta a la que la base no le muestra reclamos ajenos · Entonces igual frena: que no se vea no es que no haya")
    void loQueNoSeVeTambienFrena() {
        reclama();
        assertThat(frena(sesion(fixtura.usuario(), "PARTICIPANTE"))).isTrue();
    }

    @Test
    @DisplayName("rechaza · Dada una consulta sin origen · Cuando no se puede dejar rastro · Entonces no se contesta")
    void sinRastroNoHayRespuesta() {
        assertThatThrownBy(() -> transaccion.execute(t -> efectos.frenaLaDeuda(persona, garantia, null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(rastros()).isZero();
    }
}
