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
 * EJEC-19d · {@code Consultas.titularDelParticipante} sobre PostgreSQL real y con el ROL de produccion
 * ({@code svc_grupos}, con sus politicas de fila): lado productor del contrato que consume
 * {@code TitularDelParticipantePorHttp} en `garantia`. Datos sinteticos.
 *
 * <p>Tres niveles: correcto (el participante da su usuario), limite (cualquier estado, incluido uno terminal; dos
 * participantes del mismo grupo no se confunden) e invalido (inexistente: vacio). La politica de fila deja ver solo lo
 * propio, asi que quien pregunta (un servicio, no el titular) debe leer con rol de sistema: la prueba lo exige.
 */
class TitularDelParticipanteRepositorioTest extends BaseDeCU60 {

    private Consultas consultas;

    @BeforeEach
    void preparar() {
        consultas = new Consultas(new Datos(dsl), new ConsultasRepositorio(), new CalendarioDeAportesRepositorio());
    }

    private static ContextoSesion garantia() {
        // Quien pregunta es la cuenta de servicio de garantia: NO es el titular de ningun participante.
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

    private Optional<UUID> titularDe(UUID participante) {
        return transaccion.execute(s -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return consultas
                    .titularDelParticipante(participante, garantia())
                    .map(bo.aportaya.grupos.dominio.TitularDelCupo::usuarioId);
        });
    }

    @Test
    @DisplayName("correcto · un participante activo da el usuario del que es, aunque quien pregunta sea otro")
    void participanteActivo() {
        UUID grupo = fixtura.grupoConformado(4);
        UUID usuario = fixtura.usuario();
        UUID participante = participante(grupo, usuario, "ACTIVO");

        assertThat(titularDe(participante)).contains(usuario);
    }

    @Test
    @DisplayName(
            "limite · EN_MORA y un estado terminal se resuelven igual; dos participantes del grupo no se confunden")
    void cualquierEstadoYSinConfusion() {
        UUID grupo = fixtura.grupoConformado(4);
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        UUID enMora = participante(grupo, ana, "EN_MORA");
        UUID retirado = participante(grupo, beto, "RETIRADO");

        assertThat(titularDe(enMora)).contains(ana);
        assertThat(titularDe(retirado)).contains(beto);
    }

    @Test
    @DisplayName("invalido · un participante que no existe da vacio: no se inventa un titular")
    void inexistente() {
        assertThat(titularDe(UUID.randomUUID())).isEmpty();
    }
}
