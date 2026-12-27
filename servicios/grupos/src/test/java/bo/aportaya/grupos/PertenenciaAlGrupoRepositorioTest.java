package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Condicion 105 · {@code Consultas.pertenece} sobre PostgreSQL real y con el ROL de produccion ({@code svc_grupos}, con sus
 * politicas de fila). Quien pregunta es la cuenta de servicio de nucleo, que no es de ningun grupo: la
 * politica de fila no puede taparle la respuesta.
 */
class PertenenciaAlGrupoRepositorioTest extends BaseDeCU60 {

    private Consultas consultas;

    @BeforeEach
    void preparar() {
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    private static ContextoSesion nucleo() {
        return ContextoSesion.de(
                UUID.randomUUID(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private UUID participante(UUID grupo, UUID usuario, String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                  (id, grupo_id, usuario_id, alias, estado, es_organizador, fecha_ingreso,
                   reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, 'Integrante de prueba', ?, false, now(), 0, 0, 0)
                """,
                id,
                grupo,
                usuario,
                estado);
        return id;
    }

    private Optional<Boolean> pertenece(UUID grupo, UUID usuario) {
        return transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.pertenece(grupo, usuario, nucleo());
        });
    }

    @ParameterizedTest(name = "correcto · quien esta o estuvo adentro ({0}) pertenece")
    @ValueSource(strings = {"ACTIVO", "EN_MORA", "SUSPENDIDO", "RETIRADO", "EXPULSADO", "REEMPLAZADO"})
    void adentro(String estado) {
        UUID grupo = fixtura.grupoConformado(4);
        UUID usuario = fixtura.usuario();
        participante(grupo, usuario, estado);

        assertThat(pertenece(grupo, usuario)).contains(true);
    }

    @ParameterizedTest(name = "limite · solo {0}: todavia no es del grupo")
    @ValueSource(strings = {"INVITADO", "POSTULANTE"})
    void todaviaNo(String estado) {
        UUID grupo = fixtura.grupoConformado(4);
        UUID usuario = fixtura.usuario();
        participante(grupo, usuario, estado);

        assertThat(pertenece(grupo, usuario)).contains(false);
    }

    @Test
    @DisplayName("limite · quien creo el grupo pertenece aunque no participe; estar en otro grupo no cuenta")
    void creadorYOtroGrupo() {
        UUID grupo = fixtura.grupoConformado(4);
        UUID otroGrupo = fixtura.grupoConformado(4);
        UUID creador = fixtura.usuario();
        UUID deOtro = fixtura.usuario();
        participante(otroGrupo, deOtro, "ACTIVO");
        dslFixtura.execute(
                """
                INSERT INTO grupos.alta_grupo (grupo_id, creador_id, clave_idempotencia, huella_solicitud, fondo_por_periodo)
                VALUES (?, ?, gen_random_uuid(), repeat('a', 64), '500.00 BOB')""",
                grupo,
                creador);

        assertThat(pertenece(grupo, creador)).contains(true);
        assertThat(pertenece(grupo, deOtro)).contains(false);
    }

    @Test
    @DisplayName("invalido · un grupo que no existe da vacio: no se contesta «no pertenece»")
    void inexistente() {
        assertThat(pertenece(UUID.randomUUID(), fixtura.usuario())).isEmpty();
    }
}
