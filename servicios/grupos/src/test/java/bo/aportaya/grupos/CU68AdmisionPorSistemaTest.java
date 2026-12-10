package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S1.M8 (supuesto a confirmar con Pablo) · la admision no la decide una persona: {@code admitirPorSistema} resuelve la
 * solicitud de quien canjeo una invitacion valida. Los tres niveles del contrato (regla 65): correcto (entra), limite (el
 * ultimo cupo, el reintento, el grupo que inicio entre la comprobacion y la escritura) e invalido (solicitud ajena o
 * inexistente). Contra PostgreSQL real; la reputacion con la que se admite la lee antes el borde (invariante 6).
 */
class CU68AdmisionPorSistemaTest extends BaseDeCU68 {

    private static final BigDecimal PISO_DE_LA_ETAPA = new BigDecimal("500.00");

    private CU68AceptarIngreso admisiones() {
        return new CU68AceptarIngreso(new Datos(dsl), new Outbox("grupos"));
    }

    private ContextoSesion como(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Un grupo abierto con el organizador en el cupo 1 y {@code libres} cupos libres. */
    private UUID grupoConOrganizador(int libres, UUID organizador, UUID participanteOrganizador) {
        UUID grupo = fixtura.grupoAbierto(Math.max(3, 1 + libres));
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                    (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                     reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, 'ACTIVO', true, now(), 0, 0, 0)
                """,
                participanteOrganizador,
                grupo,
                organizador);
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                VALUES (gen_random_uuid(), ?, 1, ?, 'OCUPADO', 1.00, now())
                """,
                grupo,
                participanteOrganizador);
        for (int numero = 2; numero <= 1 + libres; numero++) {
            dslFixtura.execute(
                    """
                    INSERT INTO grupos.cupo (id, grupo_id, numero, estado, fraccion)
                    VALUES (gen_random_uuid(), ?, ?, 'LIBRE', 1.00)
                    """,
                    grupo,
                    numero);
        }
        dslFixtura.execute("UPDATE grupos.grupo SET cupos_ocupados = 1 WHERE id = ?", grupo);
        return grupo;
    }

    private boolean pendiente(UUID solicitud, UUID usuario) {
        return transaccion.execute(e -> admisiones().pendiente(solicitud, como(usuario)));
    }

    private UUID solicitud(UUID grupo, UUID usuario) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.solicitud_ingreso
                    (id, grupo_id, usuario_id, cupos_solicitados, mensaje, estado, fecha_solicitud)
                VALUES (?, ?, ?, 1, 'canje', 'PENDIENTE', now())
                """,
                id,
                grupo,
                usuario);
        return id;
    }

    private Object campo(String sql, Object... args) {
        return dslFixtura.fetchOne(sql, args).get(0);
    }

    @Test
    @DisplayName(
            "Dada una solicitud PENDIENTE de quien canjeó una invitación válida, con un cupo libre · Cuando el sistema la admite · Entonces la aprueba sin revisor humano, reserva el cupo, crea al participante pendiente de firma y deja el evento")
    void admite() {
        UUID organizador = fixtura.usuario();
        UUID participanteOrganizador = UUID.randomUUID();
        UUID grupo = grupoConOrganizador(2, organizador, participanteOrganizador);
        UUID postulante = fixtura.usuario();
        UUID solicitud = solicitud(grupo, postulante);

        var r = transaccion.execute(e -> admisiones().admitirPorSistema(solicitud, PISO_DE_LA_ETAPA, como(postulante)));

        assertThat(r.estado()).isEqualTo("APROBADA");
        assertThat(r.participanteId()).isNotNull();
        var fila = dslFixtura
                .fetchOne(
                        "SELECT estado, revisada_por, fecha_resolucion FROM grupos.solicitud_ingreso WHERE id = ?",
                        solicitud)
                .intoMap();
        assertThat(fila).containsEntry("estado", "APROBADA").containsEntry("revisada_por", null);
        assertThat(fila.get("fecha_resolucion")).isNotNull();
        var participante = dslFixtura
                .fetchOne(
                        "SELECT estado, invitado_por_id, reputacion_al_ingresar FROM grupos.participante WHERE id = ?",
                        r.participanteId())
                .intoMap();
        assertThat(participante)
                .containsEntry("estado", "ACEPTADO_PENDIENTE_FIRMA")
                .containsEntry("invitado_por_id", participanteOrganizador);
        assertThat((BigDecimal) participante.get("reputacion_al_ingresar")).isEqualByComparingTo(PISO_DE_LA_ETAPA);
        assertThat(campo("SELECT estado FROM grupos.cupo WHERE id = ?", r.cupoId()))
                .isEqualTo("RESERVADO");
        assertThat(campo("SELECT cupos_ocupados FROM grupos.grupo WHERE id = ?", grupo))
                .isEqualTo((short) 2);
        assertThat(campo(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE tipo = 'grupos.ingreso_aceptado' AND agregado_id = ?",
                        solicitud))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName(
            "Dada una solicitud ya admitida por el sistema · Cuando se repite la admisión · Entonces devuelve el mismo participante y no mueve nada")
    void reintentoIdempotente() {
        UUID organizador = fixtura.usuario();
        UUID grupo = grupoConOrganizador(2, organizador, UUID.randomUUID());
        UUID postulante = fixtura.usuario();
        UUID solicitud = solicitud(grupo, postulante);

        var primera =
                transaccion.execute(e -> admisiones().admitirPorSistema(solicitud, PISO_DE_LA_ETAPA, como(postulante)));
        var segunda =
                transaccion.execute(e -> admisiones().admitirPorSistema(solicitud, PISO_DE_LA_ETAPA, como(postulante)));

        assertThat(segunda.estado()).isEqualTo("APROBADA");
        assertThat(segunda.participanteId()).isEqualTo(primera.participanteId());
        assertThat(campo(
                        "SELECT count(*) FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?",
                        grupo,
                        postulante))
                .isEqualTo(1L);
        assertThat(campo("SELECT cupos_ocupados FROM grupos.grupo WHERE id = ?", grupo))
                .isEqualTo((short) 2);
        assertThat(campo(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE tipo = 'grupos.ingreso_aceptado' AND agregado_id = ?",
                        solicitud))
                .isEqualTo(1L);
        assertThat(pendiente(solicitud, postulante)).isFalse();
    }

    @Test
    @DisplayName(
            "Dado un grupo con un solo cupo libre y dos solicitudes PENDIENTES · Cuando el sistema admite a las dos · Entonces entra una y la otra se rechaza con motivo, y ninguna queda pendiente")
    void ultimoCupo() {
        UUID organizador = fixtura.usuario();
        UUID grupo = grupoConOrganizador(1, organizador, UUID.randomUUID());
        UUID uno = fixtura.usuario();
        UUID otro = fixtura.usuario();
        UUID solicitudUno = solicitud(grupo, uno);
        UUID solicitudOtro = solicitud(grupo, otro);

        var primera =
                transaccion.execute(e -> admisiones().admitirPorSistema(solicitudUno, PISO_DE_LA_ETAPA, como(uno)));
        var segunda =
                transaccion.execute(e -> admisiones().admitirPorSistema(solicitudOtro, PISO_DE_LA_ETAPA, como(otro)));

        assertThat(primera.estado()).isEqualTo("APROBADA");
        assertThat(segunda.estado()).isEqualTo("RECHAZADA");
        assertThat(segunda.participanteId()).isNull();
        assertThat(campo("SELECT count(*) FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?", grupo, otro))
                .isEqualTo(0L);
        assertThat(campo("SELECT cupos_ocupados FROM grupos.grupo WHERE id = ?", grupo))
                .isEqualTo((short) 2);
        assertThat(campo(
                        "SELECT count(*) FROM grupos.solicitud_ingreso WHERE grupo_id = ? AND estado = 'PENDIENTE'",
                        grupo))
                .isEqualTo(0L);
        var evento = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM grupos.evento_dominio WHERE tipo = 'grupos.ingreso_rechazado' AND agregado_id = ?",
                        solicitudOtro)
                .get(0)
                .toString();
        assertThat(evento).contains("Ya no hay cupos libres");
        // Repetir sobre la rechazada devuelve lo resuelto, no un error ni una admision.
        var repetida =
                transaccion.execute(e -> admisiones().admitirPorSistema(solicitudOtro, PISO_DE_LA_ETAPA, como(otro)));
        assertThat(repetida.estado()).isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName(
            "Dado un grupo que inició entre la comprobación y la escritura · Cuando el sistema admite a quien canjeó · Entonces la rechaza por sistema con AP-CU69-17 y no queda cupo ocupado ni solicitud pendiente")
    void grupoIniciado() {
        UUID organizador = fixtura.usuario();
        UUID grupo = grupoConOrganizador(2, organizador, UUID.randomUUID());
        UUID postulante = fixtura.usuario();
        UUID solicitud = solicitud(grupo, postulante);
        dslFixtura.execute("UPDATE grupos.grupo SET estado = 'CONFORMADO' WHERE id = ?", grupo);

        var r = transaccion.execute(e -> admisiones().admitirPorSistema(solicitud, PISO_DE_LA_ETAPA, como(postulante)));

        assertThat(r.estado()).isEqualTo("RECHAZADA");
        assertThat(campo(
                        "SELECT count(*) FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?",
                        grupo,
                        postulante))
                .isEqualTo(0L);
        assertThat(campo("SELECT cupos_ocupados FROM grupos.grupo WHERE id = ?", grupo))
                .isEqualTo((short) 1);
        assertThat(campo("SELECT estado FROM grupos.solicitud_ingreso WHERE id = ?", solicitud))
                .isEqualTo("RECHAZADA");
    }

    @Test
    @DisplayName(
            "Dada la solicitud de otra persona o una inexistente · Cuando el sistema la admite en nombre de quien llama · Entonces responde AP-CU68-08 y no mueve nada")
    void ajenaOInexistente() {
        UUID organizador = fixtura.usuario();
        UUID grupo = grupoConOrganizador(2, organizador, UUID.randomUUID());
        UUID postulante = fixtura.usuario();
        UUID intruso = fixtura.usuario();
        UUID solicitud = solicitud(grupo, postulante);

        assertThatThrownBy(() -> transaccion.execute(
                        e -> admisiones().admitirPorSistema(solicitud, PISO_DE_LA_ETAPA, como(intruso))))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU68-08"));
        assertThatThrownBy(() -> transaccion.execute(
                        e -> admisiones().admitirPorSistema(UUID.randomUUID(), PISO_DE_LA_ETAPA, como(postulante))))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU68-08"));

        assertThat(campo("SELECT estado FROM grupos.solicitud_ingreso WHERE id = ?", solicitud))
                .isEqualTo("PENDIENTE");
        assertThat(campo("SELECT cupos_ocupados FROM grupos.grupo WHERE id = ?", grupo))
                .isEqualTo((short) 1);
        assertThat(pendiente(solicitud, intruso)).isFalse();
        assertThat(pendiente(solicitud, postulante)).isTrue();
    }
}
