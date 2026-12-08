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

/**
 * F1.S4.M2 (L3 DINERO-002) · {@code Consultas.usuarioDelAlias} sobre PostgreSQL real y con el rol de produccion
 * ({@code svc_grupos}): un alias compartido por dos personas NO resuelve a ninguna, porque la transferencia iria a
 * quien ganara el {@code LIMIT 1}. Datos sinteticos.
 *
 * <p>Correcto: alias de una sola persona. Limite: la misma persona con el alias en dos grupos sigue siendo una sola
 * persona. Invalido: alias de dos personas, o inexistente.
 */
class AliasDeTransferenciaRepositorioTest extends BaseDeCU60 {

    private Consultas consultas;

    @BeforeEach
    void preparar() {
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    private void participante(UUID grupo, UUID usuario, String alias) {
        dsl.execute(
                """
                INSERT INTO grupos.participante
                  (id, grupo_id, usuario_id, alias, estado, es_organizador, fecha_ingreso,
                   reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                VALUES (?, ?, ?, ?, 'ACTIVO', false, now(), 0, 0, 0)
                """,
                UUID.randomUUID(),
                grupo,
                usuario,
                alias);
    }

    private Optional<UUID> resolver(String alias) {
        return transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas.usuarioDelAlias(
                    alias,
                    ContextoSesion.de(
                            UUID.randomUUID(),
                            "PARTICIPANTE",
                            new Traza(UUID.randomUUID().toString())));
        });
    }

    @Test
    @DisplayName("correcto · un alias de una sola persona da su usuario")
    void aliasUnico() {
        String alias = "alias-" + UUID.randomUUID();
        UUID usuario = fixtura.usuario();
        participante(fixtura.grupoConformado(4), usuario, alias);

        assertThat(resolver(alias)).contains(usuario);
    }

    @Test
    @DisplayName("limite · la misma persona con el alias en dos grupos sigue siendo una sola persona")
    void mismaPersonaEnDosGrupos() {
        String alias = "alias-" + UUID.randomUUID();
        UUID usuario = fixtura.usuario();
        participante(fixtura.grupoConformado(4), usuario, alias);
        participante(fixtura.grupoConformado(4), usuario, alias);

        assertThat(resolver(alias)).contains(usuario);
    }

    @Test
    @DisplayName("invalido · el mismo alias en dos personas distintas no resuelve a ninguna")
    void aliasDeDosPersonas() {
        String alias = "alias-" + UUID.randomUUID();
        participante(fixtura.grupoConformado(4), fixtura.usuario(), alias);
        participante(fixtura.grupoConformado(4), fixtura.usuario(), alias);

        assertThat(resolver(alias)).isEmpty();
    }

    @Test
    @DisplayName("invalido · un alias inexistente no resuelve")
    void aliasInexistente() {
        assertThat(resolver("alias-" + UUID.randomUUID())).isEmpty();
    }
}
