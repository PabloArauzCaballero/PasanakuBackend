package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.grupos.aplicacion.ConsultarMisLimites;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.aplicacion.InterruptoresDeGrupos;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.grupos.infraestructura.EmparejamientoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-093 · lo que una persona consulta de sus grupos, con {@code svc_grupos}: lo propio se ve y lo ajeno no. */
class CU69LecturasDeLaPersonaRolRealTest extends BaseDeCU60 {

    private UUID grupo;
    private UUID periodo;
    private UUID miParticipante;
    private UUID yo;
    private UUID companero;
    private UUID ajena;
    private Consultas consultas;

    @BeforeEach
    void escenario() {
        grupo = fixtura.grupoConformado(3);
        List<UUID> participantes = fixtura.participantesConCupo(grupo, 3);
        miParticipante = participantes.get(0);
        yo = usuarioDe(miParticipante);
        companero = usuarioDe(participantes.get(1));
        ajena = fixtura.usuario();
        periodo = fixtura.periodo(grupo, 1, new BigDecimal("1500.00"));
        dslFixtura.execute("UPDATE grupos.participante SET es_organizador = true WHERE id = ?", miParticipante);
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    private static UUID usuarioDe(UUID participante) {
        return dslFixtura
                .fetchOne("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                .get(0, UUID.class);
    }

    private static ContextoSesion sesion(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static <T> T en(Supplier<T> consulta) {
        return transaccion.execute(t -> consulta.get());
    }

    @Test
    @DisplayName("rls · mis participaciones: cada persona ve las suyas; quien no participa no ve ninguna")
    void misParticipaciones() {
        assertThat(en(() -> consultas.participacionesDe(sesion(yo))))
                .extracting(Consultas.Participacion::participanteId)
                .containsExactly(miParticipante);
        assertThat(en(() -> consultas.participacionesDe(sesion(ajena)))).isEmpty();
    }

    @Test
    @DisplayName("rls · mis limites: cuentan mis grupos, no los de otra persona")
    void misLimites() {
        var limites = new ConsultarMisLimites(new Datos(dsl), new EmparejamientoRepositorio(3), null);

        assertThat(en(() -> limites.consultar(sesion(yo))).organizados()).isEqualTo(1);
        assertThat(en(() -> limites.consultar(sesion(companero))).participaciones())
                .isEqualTo(1);
        assertThat(en(() -> limites.consultar(sesion(ajena))).participaciones()).isZero();
    }

    @Test
    @DisplayName("rls · admisibilidad de un pago: es mio solo con mi sesion, y a otra persona no se le da el rotulo")
    void admisibilidadDeUnPago() {
        var mia = en(() -> consultas.admisibilidadDePago(miParticipante, periodo, sesion(yo)));
        assertThat(mia.esDelUsuario()).isTrue();
        assertThat(mia.rotulo()).isPresent();

        var deOtra = en(() -> consultas.admisibilidadDePago(miParticipante, periodo, sesion(companero)));
        assertThat(deOtra.esDelUsuario()).isFalse();
        assertThat(deOtra.rotulo()).isEmpty();
    }

    @Test
    @DisplayName(
            "rls · administrar el grupo: si para quien lo organiza, no para un companero ni para alguien de afuera")
    void administrarElGrupo() {
        assertThat(en(() -> consultas.administraElGrupo(grupo, sesion(yo)))).isTrue();
        assertThat(en(() -> consultas.administraElGrupo(grupo, sesion(companero))))
                .isFalse();
        assertThat(en(() -> consultas.administraElGrupo(grupo, sesion(ajena)))).isFalse();
    }

    @Test
    @DisplayName("rls · compartir grupo: si entre dos integrantes; quien no es del grupo no se entera")
    void compartirGrupo() {
        var detalle = new ConsultarDetalleDelGrupo(new Datos(dsl), new InterruptoresDeGrupos("true", "true"));

        assertThat(en(() -> detalle.comparten(grupo, companero, sesion(yo)))).isTrue();
        assertThat(en(() -> detalle.comparten(grupo, yo, sesion(ajena)))).isFalse();
    }

    @Test
    @DisplayName("rls · mi actividad: cuenta mis grupos activos; preguntar por otra persona con mi sesion da cero")
    void miActividad() {
        assertThat(en(() -> consultas.gruposActivosDe(yo, sesion(yo)))).isEqualTo(1);
        assertThat(en(() -> consultas.gruposActivosDe(ajena, sesion(ajena)))).isZero();
        assertThat(en(() -> consultas.gruposActivosDe(yo, sesion(ajena)))).isZero();
        assertThat(en(() -> consultas.gruposActivosDe(yo, ComoElServicio.operador(sesion(ajena)))))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls · publicidad pregunta con su identidad de servicio si una persona creo un grupo")
    void creoUnGrupo() {
        dslFixtura.execute(
                """
                INSERT INTO grupos.alta_grupo (grupo_id, creador_id, clave_idempotencia, huella_solicitud, fondo_por_periodo)
                VALUES (?, ?, gen_random_uuid(), repeat('a', 64), '0.00')
                """,
                grupo,
                yo);
        var publicidad = ComoElServicio.operador(sesion(UUID.randomUUID()));

        assertThat(en(() -> consultas.creoUnGrupo(yo, publicidad))).isTrue();
        assertThat(en(() -> consultas.creoUnGrupo(ajena, publicidad))).isFalse();
    }

    @Test
    @DisplayName("rls · el paquete de un sorteo es publico: sale con el orden publicado; un sorteo inexistente, vacio")
    void paqueteDelSorteo() {
        UUID cupo = dslFixtura
                .fetchOne("SELECT id FROM grupos.cupo WHERE participante_id = ?", miParticipante)
                .get(0, UUID.class);
        UUID sorteo = dslFixtura
                .fetchOne(
                        """
                        INSERT INTO grupos.sorteo_turnos
                            (grupo_id, algoritmo, estado, hash_semilla_previo, fecha_compromiso, semilla_servidor, semilla_publica,
                             resultado, ejecutado_por, fecha_ejecucion)
                        VALUES (?, 'SINTETICO', 'REVELADO', repeat('b', 64), now() - interval '1 hour', 'servidor-sintetico', 'semilla-sintetica',
                                jsonb_build_array(?::text), ?, now())
                        RETURNING id
                        """,
                        grupo,
                        cupo,
                        yo)
                .get(0, UUID.class);
        var publico = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));

        assertThat(en(() -> consultas.paqueteDelSorteo(sorteo, publico)))
                .hasValueSatisfying(p -> assertThat(p.ordenPublicado()).hasSize(1));
        assertThat(en(() -> consultas.paqueteDelSorteo(UUID.randomUUID(), publico)))
                .isEmpty();
    }
}
