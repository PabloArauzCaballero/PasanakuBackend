package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.auditoria.aplicacion.ConsultarBitacora;
import bo.aportaya.auditoria.aplicacion.RegistroDeCambiosDeAcceso;
import bo.aportaya.auditoria.aplicacion.RegistroDeCambiosDeAcceso.Resultado;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio.CambioDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * GU-07 · contra PostgreSQL real: el cambio de acceso entra a {@code comun.bitacora_evento} una sola vez por evento,
 * con su hash de cadena, y {@code GET /auditoria/bitacora} lo devuelve.
 */
class CUBitacoraDeAccesosTest extends BaseDeAuditoria {

    private final RegistroDeCambiosDeAcceso registro =
            new RegistroDeCambiosDeAcceso(new Datos(dsl), new BitacoraRepositorio());

    private static CambioDeAcceso cambio(UUID usuario, UUID actor) {
        return new CambioDeAcceso(
                "usuario_interno",
                usuario,
                "CAMBIO_PERMISOS",
                actor,
                "INTERNAL_IDENTITY_ADMIN",
                "PANEL_ADMIN",
                UUID.randomUUID(),
                "{\"evento\":\"identidad.usuario_interno_roles_asignados\",\"carga\":{\"roles\":\"SOPORTE\"}}",
                "rotacion de turno",
                OffsetDateTime.of(2026, 11, 24, 15, 0, 0, 0, ZoneOffset.UTC));
    }

    private Resultado registrar(UUID evento, CambioDeAcceso cambio) {
        return transaccion.execute(t -> registro.registrar(evento, cambio));
    }

    private long filas(UUID usuario) {
        return (Long) dslFixtura.fetchValue("SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id = ?", usuario);
    }

    @Test
    @DisplayName("correcto: el cambio queda en la bitacora con actor, motivo y hash de la cadena")
    void queda() {
        UUID usuario = UUID.randomUUID();
        UUID actor = fixtura.usuarioConId(UUID.randomUUID());

        assertThat(registrar(UUID.randomUUID(), cambio(usuario, actor))).isEqualTo(Resultado.REGISTRADO);

        var fila = dslFixtura.fetchOne(
                "SELECT accion, actor_usuario_id, motivo, hash_registro FROM comun.bitacora_evento WHERE entidad_id = ?",
                usuario);
        assertThat(fila.get("accion", String.class)).isEqualTo("CAMBIO_PERMISOS");
        assertThat(fila.get("actor_usuario_id", UUID.class)).isEqualTo(actor);
        assertThat(fila.get("motivo", String.class)).isEqualTo("rotacion de turno");
        assertThat(fila.get("hash_registro", String.class)).hasSize(64);
    }

    @Test
    @DisplayName("duplicado: el mismo evento entregado dos veces deja una sola fila")
    void duplicadoUnaVez() {
        UUID usuario = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        var cambio = cambio(usuario, null);

        assertThat(registrar(evento, cambio)).isEqualTo(Resultado.REGISTRADO);
        assertThat(registrar(evento, cambio)).isEqualTo(Resultado.DUPLICADO);

        assertThat(filas(usuario)).isEqualTo(1L);
    }

    @Test
    @DisplayName("consultable: la bitacora filtrada por entidad devuelve el cambio de acceso")
    void consultable() {
        UUID usuario = UUID.randomUUID();
        registrar(UUID.randomUUID(), cambio(usuario, null));

        var pagina = transaccion.execute(
                t -> new ConsultarBitacora(new Datos(dsl), new BitacoraRepositorio(), new ObjectMapper())
                        .listar(
                                "usuario_interno",
                                "CAMBIO_PERMISOS",
                                null,
                                null,
                                null,
                                100,
                                null,
                                null,
                                contexto(),
                                "10.0.0.8",
                                false));

        assertThat(pagina.getItems())
                .anySatisfy(e -> assertThat(e.getEntidadId()).isEqualTo(usuario));
    }

    @Test
    @DisplayName(
            "rechaza mostrar documentos, cuentas, telefonos o correos: se tapan al leer y la fila guardada no cambia")
    void taparAlLeerSinTocarLaFila() {
        UUID entidad = UUID.randomUUID();
        String nuevo =
                "{\"resultado\": \"DESCARTADA\", \"fundamento\": \"El CI 1234567 es de otra persona, a@b.example.test\","
                        + " \"titular\": {\"telefono\": 71234567}, \"montoPendiente\": \"15000\"}";
        dslFixtura.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, origen, correlation_id, valor_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), 'usuario_interno', ?, 'CAMBIO_ESTADO', 'PANEL_ADMIN', gen_random_uuid(),
                        ?::jsonb, 'Llamo del +591 71234567', now())
                """,
                entidad,
                nuevo);
        UUID id = (UUID) dslFixtura.fetchValue("SELECT id FROM comun.bitacora_evento WHERE entidad_id = ?", entidad);

        var leido = transaccion.execute(
                t -> new ConsultarBitacora(new Datos(dsl), new BitacoraRepositorio(), new ObjectMapper())
                        .buscarPorId(id, contexto(), "10.0.0.8", false)
                        .orElseThrow());

        assertThat(leido.getMotivo()).isEqualTo("Llamo del •••");
        assertThat(leido.getValorNuevo().toString())
                .contains("DESCARTADA", "El CI ••• es de otra persona, •••", "telefono=•••", "15000")
                .doesNotContain("1234567", "b.example.test");
        assertThat((String) dslFixtura.fetchValue(
                        "SELECT valor_nuevo ->> 'fundamento' FROM comun.bitacora_evento WHERE id = ?", id))
                .contains("1234567");
    }

    @Test
    @DisplayName(
            "rechaza · D9 fila 27: listar la bitacora deja 1 fila de rastro por actor listado; sin origen no se lee")
    void listarDejaRastroPorActor() {
        UUID usuario = UUID.randomUUID();
        UUID actor = fixtura.usuarioConId(UUID.randomUUID());
        registrar(UUID.randomUUID(), cambio(usuario, actor));
        registrar(UUID.randomUUID(), cambio(usuario, actor));
        var consulta = new ConsultarBitacora(new Datos(dsl), new BitacoraRepositorio(), new ObjectMapper());

        transaccion.execute(t -> consulta.listar(
                "usuario_interno",
                "CAMBIO_PERMISOS",
                actor,
                null,
                null,
                100,
                null,
                null,
                contexto(),
                "10.0.0.8",
                false));

        // dos eventos del mismo actor: una sola fila (una por persona listada)
        assertThat((Long) dslFixtura.fetchValue(
                        "SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                        OPERADOR,
                        actor))
                .isEqualTo(1L);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> transaccion.execute(t -> consulta.listar(
                        "usuario_interno",
                        "CAMBIO_PERMISOS",
                        actor,
                        null,
                        null,
                        100,
                        null,
                        null,
                        contexto(),
                        null,
                        false)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName(
            "reserva: un control sobre personas se ve sin quien, sobre que ni por que, y no aparece filtrando por actor")
    void loReservado() {
        UUID actor = fixtura.usuarioConId(UUID.randomUUID());
        for (String entidad : java.util.List.of("cribado_contraparte", "freno_de_salidas", "control_de_personas")) {
            UUID evento = UUID.randomUUID();
            dslFixtura.execute(
                    """
                    INSERT INTO comun.bitacora_evento
                        (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, valor_nuevo, motivo,
                         fecha_hora)
                    VALUES (?, ?, gen_random_uuid(), 'CAMBIO_ESTADO', ?, 'BACKOFFICE', 'PANEL_ADMIN', gen_random_uuid(),
                            '{"fundamento":"texto reservado"}', 'motivo reservado', now())
                    """,
                    evento,
                    entidad,
                    actor);
            var consulta = new ConsultarBitacora(new Datos(dsl), new BitacoraRepositorio(), new ObjectMapper());
            var pagina = transaccion.execute(t ->
                    consulta.listar(entidad, null, null, null, null, 100, null, null, contexto(), "10.0.0.8", true));
            var enLista = pagina.getItems().stream()
                    .filter(e -> evento.equals(e.getId()))
                    .findFirst()
                    .orElseThrow();
            var porId = transaccion
                    .execute(t -> consulta.buscarPorId(evento, contexto(), "10.0.0.8", true))
                    .orElseThrow();
            for (var fila : java.util.List.of(enLista, porId)) {
                assertThat(fila.getHashRegistro()).isNotBlank();
                assertThat(fila.getEntidadId()).isEqualTo(new UUID(0, 0));
                assertThat(fila.getCorrelationId()).isEqualTo(new UUID(0, 0));
                assertThat(fila.getActorUsuarioId()).isNull();
                assertThat(fila.getActorRol()).isNull();
                assertThat(fila.getValorNuevo()).isNull();
                assertThat(fila.getMotivo()).isNull();
            }
            assertThat(transaccion
                            .execute(t -> consulta.listar(
                                    null, null, actor, null, null, 100, null, null, contexto(), "10.0.0.8", true))
                            .getItems())
                    .isEmpty();
            // Sin el permiso de lo reservado la fila no aparece, aunque quien la escribio no le haya puesto la marca.
            assertThat(transaccion
                            .execute(t -> consulta.listar(
                                    entidad, null, null, null, null, 100, null, null, contexto(), "10.0.0.8", false))
                            .getItems())
                    .isEmpty();
            var sinPermiso = transaccion.execute(t -> consulta.buscarPorId(evento, contexto(), "10.0.0.8", false));
            assertThat(sinPermiso).isEmpty();
        }
    }
}
