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
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-08 · condicion 173: a quien se le manda el correo de las alarmas criticas. Base real y rol {@code svc_identidad}. */
class CU08AvisoASuperusuariosTest extends BaseDeGobiernoCU08 {

    private static final List<Alarma> DOS =
            List.of(new Alarma("ALR-16", "DISPARADA", false), new Alarma("ALR-07", "RESUELTA", true));

    private static int avisar(UUID evaluador, UUID clave, int tope) {
        return avisar(evaluador, clave, tope, DOS);
    }

    private static int avisar(UUID evaluador, UUID clave, int tope, List<Alarma> alarmas) {
        return conElRolDelServicio(
                tope,
                caso -> caso.avisar(
                        clave,
                        alarmas,
                        ContextoSesion.de(
                                evaluador,
                                "SERVICIO_ALARMAS",
                                new Traza(UUID.randomUUID().toString()))));
    }

    private static int avisarPorEvento(UUID evento) {
        return conElRolDelServicio(
                1,
                caso -> caso.avisarPorEvento(
                        evento,
                        DOS,
                        ContextoSesion.deSistema(
                                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()))));
    }

    private static int conElRolDelServicio(int tope, ToIntFunction<AvisarASuperusuarios> acto) {
        var caso = new AvisarASuperusuarios(
                new Datos(dsl), new GobiernoDeAccesosRepositorio(), new Outbox("identidad"), Reloj.delSistema(), tope);
        siembra.execute("SET LOCAL ROLE svc_identidad");
        try {
            return acto.applyAsInt(caso);
        } finally {
            siembra.execute("SET LOCAL ROLE NONE");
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
            semilla.execute("UPDATE identidad.usuario SET estado = 'SUSPENDIDO' WHERE id = ?", suspendido);
            UUID clave = UUID.randomUUID();

            assertThatThrownBy(() -> avisar(operador(), clave, 48))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-19"));
            assertThat(pedidos(clave)).isZero();
        });
    }

    @Test
    @DisplayName("rechaza repetir la clave con otras alarmas (AP-CU08-20): no se dice aceptado a lo que no se avisó")
    void laMismaClaveConOtras() {
        enTransaccionQueSeDeshace(() -> {
            fixtura.asignarRol(operador(), rolLlamado("SYSTEMS_ADMIN"), operador());
            UUID evaluador = operador();
            UUID clave = UUID.randomUUID();
            avisar(evaluador, clave, 40);

            assertThatThrownBy(() -> avisar(evaluador, clave, 40, List.of(new Alarma("ALR-16", "RESUELTA", false))))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU08-20"));
            assertThat(pedidos(clave)).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("rechaza el pedido que pasa el tope del día, contado en correos: dos personas gastan dos por pedido")
    void elTope() {
        enTransaccionQueSeDeshace(() -> {
            superusuarios(2);
            UUID evaluador = operador();
            avisar(evaluador, UUID.randomUUID(), 5);
            avisar(evaluador, UUID.randomUUID(), 5);
            UUID tercera = UUID.randomUUID();

            assertThatThrownBy(() -> avisar(evaluador, tercera, 5))
                    .isInstanceOfSatisfying(LimiteDeUsoExcedido.class, e -> assertThat(e.reintentarEn())
                            .isPositive());
            assertThat(pedidos(tercera)).isZero();
        });
    }

    @Test
    @DisplayName(
            "Dado que hay más superusuarios que correos por día · Cuando el evaluador pide el primer aviso del día · Entonces sale igual, y el siguiente se rechaza")
    void elPrimeroSiempre() {
        enTransaccionQueSeDeshace(() -> {
            superusuarios(3);
            UUID evaluador = operador();

            assertThat(avisar(evaluador, UUID.randomUUID(), 1)).isEqualTo(3);
            assertThatThrownBy(() -> avisar(evaluador, UUID.randomUUID(), 1)).isInstanceOf(LimiteDeUsoExcedido.class);
        });
    }

    @Test
    @DisplayName(
            "Dados más de 50 superusuarios · Cuando el evaluador pide avisar · Entonces salen varios pedidos de hasta 50, y nadie queda afuera ni repetido")
    void enTandas() {
        enTransaccionQueSeDeshace(() -> {
            superusuarios(51);
            UUID clave = UUID.randomUUID();

            assertThat(avisar(operador(), clave, 60)).isEqualTo(51);

            assertThat(pedidos(clave)).isEqualTo(2);
            assertThat(((Number) columna(
                                    """
                                    SELECT count(DISTINCT d) FROM identidad.evento_dominio e,
                                           jsonb_array_elements_text(e.payload -> 'destinatarios') d
                                     WHERE e.agregado_id = ? AND jsonb_array_length(e.payload -> 'destinatarios') <= 50
                                    """,
                                    clave))
                            .intValue())
                    .isEqualTo(51);
        });
    }

    @Test
    @DisplayName("reintento: pedido por un evento sale una sola vez, no gasta el tope y sin superusuarios no falla")
    void porEvento() {
        enTransaccionQueSeDeshace(() -> {
            UUID evento = UUID.randomUUID();
            assertThat(avisarPorEvento(UUID.randomUUID())).isZero();
            superusuarios(2);

            assertThat(avisarPorEvento(evento)).isEqualTo(2);
            assertThat(avisarPorEvento(evento)).isEqualTo(2);
            avisarPorEvento(UUID.randomUUID());

            assertThat(pedidos(evento)).isEqualTo(1);
            assertThat(((Number)
                                    columna(
                                            "SELECT count(*) FROM identidad.tope_de_consulta WHERE operacion = 'AVISO_SUPERUSUARIOS'"))
                            .intValue())
                    .isZero();
        });
    }

    private void superusuarios(int cuantos) {
        UUID quien = operador();
        for (int i = 0; i < cuantos; i++) {
            fixtura.asignarRol(operador(), rolLlamado("SYSTEMS_ADMIN"), quien);
        }
    }
}
