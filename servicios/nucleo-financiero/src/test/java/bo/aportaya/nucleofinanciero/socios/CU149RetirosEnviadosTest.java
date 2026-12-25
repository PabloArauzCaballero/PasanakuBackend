package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.ConsultarRetirosEnviados;
import bo.aportaya.nucleofinanciero.socios.dominio.RetiroEnviado;
import bo.aportaya.nucleofinanciero.socios.infraestructura.RetirosEnviadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-149 · lo que ve quien decide un caso: que retiros de un negocio pudieron salir desde una hora. */
class CU149RetirosEnviadosTest extends BaseDeRetiroDeSocio {

    private static final OffsetDateTime HORA = OffsetDateTime.of(2026, 12, 20, 12, 0, 0, 0, ZoneOffset.UTC);

    private final ConsultarRetirosEnviados consulta =
            new ConsultarRetirosEnviados(new Datos(dsl), new RetirosEnviadosRepositorio());
    private ContextoSesion oficial;

    @BeforeEach
    void quienDecide() {
        oficial = contextoDe(usuario());
        cuentaLista();
    }

    private UUID orden(String estado, Integer enviadaMin, Integer pagadaMin) {
        UUID id = retirar("10.00", UUID.randomUUID().toString()).salida().ordenRetiroId();
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.orden_retiro
                   SET estado = ?, solicitada_en = CAST(? AS timestamptz) - interval '1 day',
                       enviada_en = CAST(? AS timestamptz), pagada_en = CAST(? AS timestamptz)
                 WHERE id = ?
                """,
                estado,
                HORA,
                enviadaMin == null ? null : HORA.plusMinutes(enviadaMin),
                pagadaMin == null ? null : HORA.plusMinutes(pagadaMin),
                id);
        return id;
    }

    private ConsultarRetirosEnviados.Pagina ver(UUID negocio, int limite, Optional<String> cursor) {
        return transaccion.execute(t -> consulta.desde(negocio, HORA, limite, cursor, oficial));
    }

    private List<Integer> vistosEnLaBitacora(UUID negocio) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (valor_nuevo ->> 'vistos')::int FROM comun.bitacora_evento
                         WHERE entidad = 'socio_comercial' AND entidad_id = ? AND accion = 'ACCESO_DATOS'
                           AND actor_usuario_id = ? AND motivo = 'consultarRetirosEnviadosDesde'
                         ORDER BY secuencia
                        """,
                        negocio,
                        oficial.usuarioId())
                .getValues(0, Integer.class);
    }

    @Test
    @DisplayName(
            "cuadre · estan los mandados desde esa hora, los que seguian en curso y los pagados despues; el sin hora dice que no se sabe; los de antes no")
    void cuales() {
        UUID justo = orden("PAGADA", 0, 1);
        UUID enCurso = orden("EN_PROCESO", -30, null);
        UUID pagadoDespues = orden("PAGADA", -30, 5);
        UUID sinHora = orden("EN_PROCESO", null, null);
        orden("PAGADA", -30, -20);
        orden("PAGADA", null, -20);
        orden("AUTORIZADA", null, null);

        var items = ver(socio, 50, Optional.empty()).items();

        assertThat(items)
                .extracting(RetiroEnviado::ordenId)
                .containsExactlyInAnyOrder(justo, enCurso, pagadoDespues, sinHora);
        assertThat(items)
                .filteredOn(r -> r.enviadoEn().isEmpty())
                .extracting(RetiroEnviado::ordenId)
                .containsExactly(sinHora);
    }

    @Test
    @DisplayName(
            "cuadre · de a paginas estan todos una vez, y cada mirada deja su rastro con cuantos vio, sin nombrar a nadie del negocio")
    void paginas() {
        var todos = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            todos.add(orden("EN_PROCESO", i, null));
        }
        var vistos = new ArrayList<UUID>();
        Optional<String> cursor = Optional.empty();
        do {
            var pagina = ver(socio, 2, cursor);
            pagina.items().forEach(r -> vistos.add(r.ordenId()));
            cursor = pagina.proximoCursor();
        } while (cursor.isPresent());

        assertThat(vistos).containsExactlyInAnyOrderElementsOf(todos);
        assertThat(vistosEnLaBitacora(socio)).containsExactly(2, 2, 1);
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ?",
                        oficial.usuarioId()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls · otro negocio, o uno sin billetera, es una lista vacia y tambien deja rastro; un cursor roto se rechaza")
    void otroNegocio() {
        orden("EN_PROCESO", 1, null);
        UUID sinBilletera = UUID.randomUUID();

        assertThat(ver(sinBilletera, 50, Optional.empty()).items()).isEmpty();
        assertThat(vistosEnLaBitacora(sinBilletera)).containsExactly(0);
        assertThatThrownBy(() -> ver(socio, 50, Optional.of("roto"))).isInstanceOf(ErrorDeNegocio.class);
    }
}
