package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios;
import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios.Alarma;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-08 · condicion 173: a quien se le manda el correo de las alarmas criticas. Base real y rol {@code svc_identidad}. */
class CU08AvisoASuperusuariosTest extends BaseDeGobiernoCU08 {

    private static final List<Alarma> DOS =
            List.of(new Alarma("ALR-16", "DISPARADA"), new Alarma("ALR-07", "RESUELTA"));

    private static int avisar(UUID evaluador, UUID clave, int tope) {
        var caso = new AvisarASuperusuarios(
                new Datos(dsl), new GobiernoDeAccesosRepositorio(), new Outbox("identidad"), Reloj.delSistema(), tope);
        dsl.execute("SET LOCAL ROLE svc_identidad");
        try {
            return caso.avisar(
                    clave,
                    DOS,
                    ContextoSesion.de(
                            evaluador,
                            "SERVICIO_ALARMAS",
                            new Traza(UUID.randomUUID().toString())));
        } finally {
            dsl.execute("SET LOCAL ROLE NONE");
        }
    }

    private static int pedidos(UUID clave) {
        return ((Number) columna(
                        "SELECT count(*) FROM identidad.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        AvisarASuperusuarios.TIPO_DEL_EVENTO,
                        clave))
                .intValue();
    }

    @Test
    @DisplayName(
            "Dadas dos alarmas críticas · Cuando el evaluador pide avisar · Entonces sale un solo pedido con las dos, para cada superusuario de sistemas activo y para nadie más")
    void unSoloPedidoParaCadaSuperusuario() {
        enTransaccionQueSeDeshace(() -> {
            UUID general = operador();
            UUID sistemas = operador();
            UUID soporte = operador();
            fixtura.asignarRol(general, rolLlamado("SUPER_ADMIN"), operador());
            fixtura.asignarRol(sistemas, rolLlamado("SYSTEMS_ADMIN"), operador());
            fixtura.asignarRol(sistemas, rolLlamado("ADMIN_PLATAFORMA"), operador());
            fixtura.asignarRol(soporte, rolLlamado("SOPORTE"), operador());
            UUID clave = UUID.randomUUID();

            assertThat(avisar(operador(), clave, 48)).isEqualTo(2);

            assertThat(pedidos(clave)).isEqualTo(1);
            String carga =
                    (String) columna("SELECT payload::text FROM identidad.evento_dominio WHERE agregado_id = ?", clave);
            assertThat(carga)
                    .contains(general.toString(), sistemas.toString(), "ALR-16", "DISPARADA", "ALR-07", "RESUELTA")
                    .doesNotContain(soporte.toString(), "@", "+591");
        });
    }

    @Test
    @DisplayName("reintento: la misma clave no pide otro correo ni gasta el tope")
    void laMismaClave() {
        enTransaccionQueSeDeshace(() -> {
            fixtura.asignarRol(operador(), rolLlamado("SYSTEMS_ADMIN"), operador());
            UUID evaluador = operador();
            UUID clave = UUID.randomUUID();

            int primera = avisar(evaluador, clave, 1);

            assertThat(avisar(evaluador, clave, 1)).isEqualTo(primera);
            assertThat(pedidos(clave)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("rechaza avisar si no hay ningún superusuario activo (AP-CU08-19): no se da por entregado")
    void sinNadie() {
        enTransaccionQueSeDeshace(() -> {
            UUID suspendido = operador();
            fixtura.asignarRol(suspendido, rolLlamado("SYSTEMS_ADMIN"), operador());
            dsl.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", suspendido);
            UUID clave = UUID.randomUUID();

            assertThatThrownBy(() -> avisar(operador(), clave, 48))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-19"));
            assertThat(pedidos(clave)).isZero();
        });
    }

    @Test
    @DisplayName("rechaza el pedido que pasa el tope del día")
    void elTope() {
        enTransaccionQueSeDeshace(() -> {
            fixtura.asignarRol(operador(), rolLlamado("SYSTEMS_ADMIN"), operador());
            UUID evaluador = operador();
            avisar(evaluador, UUID.randomUUID(), 2);
            avisar(evaluador, UUID.randomUUID(), 2);
            UUID tercera = UUID.randomUUID();

            assertThatThrownBy(() -> avisar(evaluador, tercera, 2))
                    .isInstanceOfSatisfying(LimiteDeUsoExcedido.class, e -> assertThat(e.reintentarEn())
                            .isPositive());
            assertThat(pedidos(tercera)).isZero();
        });
    }
}
