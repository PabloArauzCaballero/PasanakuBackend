package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.infraestructura.CalendarioDeAportesRepositorio;
import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import bo.aportaya.grupos.infraestructura.NombreVisible;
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

    private void conCupo(UUID participante, int numero) {
        dslFixtura.execute(
                """
                INSERT INTO grupos.cupo (id, grupo_id, numero, participante_id, estado, fraccion, asignado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, 'OCUPADO', 1.00, now())
                """,
                grupo,
                (short) numero,
                participante);
    }

    @Test
    @DisplayName(
            "rechaza · cuentan todas las que la lista muestra, tambien la que falta firmar o esta en mora; sola, todavia no es destino")
    void lasQueTodaviaNoReciben() {
        participante(grupo, fixtura.usuario(), REPETIDO, "ACTIVO");
        int numero = 1;
        for (String estado : List.of("ACEPTADO_PENDIENTE_FIRMA", "EN_MORA", "SUSPENDIDO")) {
            UUID otra = participante(grupo, fixtura.usuario(), REPETIDO, estado);
            conCupo(otra, numero++);
            assertThatThrownBy(() -> buscar(REPETIDO)).as(estado).hasMessageContaining("mas de una persona");
            dslFixtura.execute("UPDATE grupos.participante SET alias = 'Beto' WHERE id = ?", otra);
            assertThat(buscar("Beto")).as(estado).isEmpty();
            dslFixtura.execute("UPDATE grupos.participante SET alias = 'Otro' WHERE id = ?", otra);
        }
    }

    @Test
    @DisplayName(
            "limite · la comparacion no depende de como se creo la base: con --locale=C, «Ángel» y «Angel» son el mismo")
    void baseConLocaleC() throws Exception {
        var pg = bo.aportaya.plataforma.pruebas.BaseDePrueba.contenedor();
        String url = pg.getJdbcUrl();
        try (var c = java.sql.DriverManager.getConnection(url, pg.getUsername(), pg.getPassword());
                var s = c.createStatement()) {
            s.execute("DROP DATABASE IF EXISTS con_locale_c");
            s.execute("CREATE DATABASE con_locale_c ENCODING 'UTF8' LOCALE 'C' TEMPLATE template0");
        }
        try (var c = java.sql.DriverManager.getConnection(
                        url.replaceFirst("/[^/?]+(\\?|$)", "/con_locale_c$1"), pg.getUsername(), pg.getPassword());
                var s = c.prepareStatement("SELECT " + NombreVisible.comparable("?::text") + ", lower('Á')")) {
            for (var caso : java.util.Map.of(
                            "Ángel", "angel", "ANGEL", "angel", "PEÑA", "pena", "Peña", "pena", "Bjørn Łuk", "bjornluk")
                    .entrySet()) {
                s.setString(1, caso.getKey());
                try (var r = s.executeQuery()) {
                    r.next();
                    assertThat(r.getString(1)).as(caso.getKey()).isEqualTo(caso.getValue());
                    assertThat(r.getString(2))
                            .as("de verdad es una base con locale C")
                            .isEqualTo("Á");
                }
            }
        }
    }
}
