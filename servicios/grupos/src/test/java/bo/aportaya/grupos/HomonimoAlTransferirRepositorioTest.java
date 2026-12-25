package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-12 · transferir por nombre cuenta a todas las personas que la lista del grupo muestra con ese nombre, tengan alias o no.
 * Con {@code svc_grupos} y la politica de fila de quien pregunta. Datos sinteticos.
 */
class HomonimoAlTransferirRepositorioTest extends BaseDeCU60 {

    private static final String REPETIDO = "Ana";

    private Consultas consultas;
    private UUID grupo;
    private UUID yo;

    @BeforeEach
    void preparar() {
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
        grupo = fixtura.grupoConformado(4);
        yo = fixtura.usuario();
        participante(grupo, yo, "yo", "ACTIVO");
    }

    private UUID participante(UUID enGrupo, UUID usuario, String alias, String estado) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO grupos.participante
                  (id, grupo_id, usuario_id, alias, estado, es_organizador, fecha_ingreso,
                   reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, ?, ?, false, now(), 0, 0, 0)
                """,
                id,
                enGrupo,
                usuario,
                alias,
                estado);
        return id;
    }

    private Optional<UUID> buscar(String nombre) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.usuarioDelAliasOError(nombre, sesion());
        });
    }

    private ContextoSesion sesion() {
        return ContextoSesion.de(yo, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** Entro por CU-68 o por enlace: sin alias, con el nombre que puso al pedir entrar. */
    private UUID sinAlias(UUID usuario, String nombre) {
        UUID id = participante(grupo, usuario, null, "ACTIVO");
        dslFixtura.execute(
                """
                INSERT INTO grupos.solicitud_ingreso
                  (id, grupo_id, usuario_id, cupos_solicitados, estado, nombre_visible, revisada_por, fecha_solicitud, fecha_resolucion)
                VALUES (gen_random_uuid(), ?, ?, 1, 'APROBADA', ?, ?, now(), now())
                """,
                grupo,
                usuario,
                nombre,
                yo);
        return id;
    }

    @Test
    @DisplayName(
            "rechaza elegir entre dos que la lista muestra igual, aunque una no tenga alias; mientras es una sola, la encuentra")
    void unaSinAlias() {
        UUID verdadera = fixtura.usuario();
        sinAlias(verdadera, REPETIDO);
        assertThat(buscar(REPETIDO)).contains(verdadera);

        participante(grupo, fixtura.usuario(), REPETIDO, "ACTIVO");

        assertThatThrownBy(() -> buscar(REPETIDO)).hasMessageContaining("mas de una persona");
        // La ruta anterior no distingue: sin una sola persona, no hay destino.
        Optional<UUID> anterior = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.usuarioDelAlias(REPETIDO, sesion());
        });
        assertThat(anterior).isEmpty();
    }

    @Test
    @DisplayName("limite · mayusculas, tildes, espacios y signos no hacen otro nombre; una letra de mas, si")
    void parecidos() {
        UUID ella = fixtura.usuario();
        participante(grupo, ella, "Ana Perez", "ACTIVO");
        participante(grupo, fixtura.usuario(), "Ana Perezz", "ACTIVO");
        assertThat(buscar(" ana  pérez ")).contains(ella);

        for (String parecido : List.of("ANA PEREZ", "Ana  Pérez", " Ana Perez.", "Ana\u200b Perez", "Ａna Perez")) {
            UUID impostora = participante(grupo, fixtura.usuario(), parecido, "ACTIVO");
            assertThatThrownBy(() -> buscar("Ana Perez")).as(parecido).hasMessageContaining("mas de una persona");
            dslFixtura.execute("DELETE FROM grupos.participante WHERE id = ?", impostora);
        }
    }

    @Test
    @DisplayName("rls · una homonima de un grupo ajeno, con o sin alias, ni se encuentra ni se cuenta")
    void ajena() {
        UUID ella = fixtura.usuario();
        sinAlias(ella, REPETIDO);
        UUID mio = grupo;
        grupo = fixtura.grupoConformado(4);
        sinAlias(fixtura.usuario(), REPETIDO);
        sinAlias(fixtura.usuario(), "Ajena");
        grupo = mio;

        assertThat(buscar(REPETIDO)).contains(ella);
        assertThat(buscar("Ajena")).isEmpty();
    }

    @Test
    @DisplayName("limite · quien no tiene ningun nombre cargado no se encuentra por nombre, ni con uno vacio")
    void sinNombre() {
        participante(grupo, fixtura.usuario(), null, "ACTIVO");
        sinAlias(fixtura.usuario(), null);

        for (String nombre : List.of("", " ", "null", "Ana")) {
            assertThat(buscar(nombre)).as("«" + nombre + "»").isEmpty();
        }
    }
}
