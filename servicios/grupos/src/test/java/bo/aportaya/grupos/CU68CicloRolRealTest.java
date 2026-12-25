package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU68Postular.EntradaPostulacion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · postulacion y admision por el organizador con el ROL REAL del servicio ({@code svc_grupos}): la
 * persona postula bajo SU sesion y el organizador decide bajo la suya, con RLS forzada sobre
 * {@code grupos.solicitud_ingreso} y {@code grupos.participante}. Las demas pruebas de CU-68 corren como el dueno de la
 * base y no ven las politicas. Datos sinteticos.
 */
class CU68CicloRolRealTest extends BaseDeCU68 {

    private static ContextoSesion participante(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(e -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return casoDeUso.get();
        });
    }

    /** Grupo abierto de 3 cupos: el organizador en el 1 (ACTIVO), el 2 LIBRE, el 3 ocupado. Devuelve {grupo, organizador}. */
    private UUID[] grupoConOrganizadorYCupoLibre() {
        UUID grupo = fixtura.grupoAbierto(3);
        UUID organizador = fixtura.usuario();
        UUID participanteOrg = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                    (id, grupo_id, usuario_id, estado, es_organizador, fecha_ingreso,
                     reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, 'ACTIVO', true, now(), 0, 0, 0)
                """,
                participanteOrg,
                grupo,
                organizador);
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                VALUES (gen_random_uuid(), ?, 1, ?, 'OCUPADO', 1.00, now())
                """,
                grupo,
                participanteOrg);
        dslFixtura.execute(
                "INSERT INTO grupos.cupo (id, grupo_id, numero, estado, fraccion) VALUES (gen_random_uuid(), ?, 2, 'LIBRE', 1.00)",
                grupo);
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, estado, fraccion, asignado_en)
                VALUES (gen_random_uuid(), ?, 3, 'OCUPADO', 1.00, now())
                """,
                grupo);
        dslFixtura.execute("UPDATE grupos.grupo SET cupos_ocupados = 2 WHERE id = ?", grupo);
        return new UUID[] {grupo, organizador};
    }

    private static EntradaPostulacion entrada(UUID grupo) {
        return new EntradaPostulacion(
                grupo,
                (short) 1,
                "quiero entrar",
                false,
                new BigDecimal("450.00"),
                true,
                100,
                0,
                new BigDecimal("0.80"),
                new BigDecimal("0.90"),
                new BigDecimal("0.70"),
                new BigDecimal("0.10"),
                false);
    }

    @Test
    @DisplayName("rls: EJEC-6 · con svc_grupos, la persona postula y el organizador del grupo la admite")
    void postularYAdmitirConElRolReal() {
        criterioVigente();
        UUID[] g = grupoConOrganizadorYCupoLibre();
        UUID postulante = fixtura.usuario();

        var postulacion = comoServicio(() -> postularCU.postular(entrada(g[0]), participante(postulante)));

        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*)::int FROM grupos.solicitud_ingreso WHERE id = ? AND usuario_id = ? AND estado = 'PENDIENTE'",
                                postulacion.solicitudId(),
                                postulante)
                        .get(0, Integer.class))
                .isEqualTo(1);

        var decidir = new CU68AceptarIngreso(new Datos(dsl), new Outbox("grupos"));
        var decision = comoServicio(() ->
                decidir.decidir(postulacion.solicitudId(), true, null, new BigDecimal("700"), participante(g[1])));

        assertThat(decision.estado()).isEqualTo("APROBADA");
        assertThat(decision.participanteId()).isNotNull();
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*)::int FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?",
                                g[0],
                                postulante)
                        .get(0, Integer.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: EJEC-6 · con svc_grupos, la misma persona no puede postular dos veces al mismo grupo (lee su solicitud)")
    void segundaPostulacionSeRechazaConElRolReal() {
        criterioVigente();
        UUID[] g = grupoConOrganizadorYCupoLibre();
        UUID postulante = fixtura.usuario();
        comoServicio(() -> postularCU.postular(entrada(g[0]), participante(postulante)));

        // Bajo RLS el postulante ve su propia solicitud: si no la viera, `yaPostulo` diria que no y entraria otra.
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> comoServicio(() -> postularCU.postular(entrada(g[0]), participante(postulante))))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeNegocio.class);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT count(*)::int FROM grupos.solicitud_ingreso WHERE grupo_id = ? AND usuario_id = ?",
                                g[0],
                                postulante)
                        .get(0, Integer.class))
                .isEqualTo(1);
    }
}
