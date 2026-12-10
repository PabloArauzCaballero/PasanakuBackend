package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo.GrupoDeLosRecursos;
import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo.NoEsDelGrupo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante.EntradaReemplazo;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo.EntradaDisolucion;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion;
import bo.aportaya.garantia.dominio.puertos.AdministracionDelGrupo;
import bo.aportaya.garantia.infraestructura.DisolucionRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S2.M3 (BOLA) · quien tiene el permiso {@code GRUPO_ADMINISTRAR} de un grupo no puede aprobar ni ejecutar el
 * reemplazo, ni iniciar o cerrar la disolucion, de OTRO grupo. Contra PostgreSQL real (el grupo de cada recurso sale de
 * su fila) y un doble del puerto hacia {@code grupos} en tres niveles (regla 65): correcto (administra el grupo),
 * limite (administra OTRO grupo; recurso inexistente; backoffice y sistema) e invalido ({@code grupos} no responde).
 * Lo que sigue pendiente es el contrato real contra el proceso de {@code grupos} (ver el pacto del consumidor).
 */
class CUAdministradorDelGrupoTest extends BaseDeGarantia {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    /** Doble: solo estos grupos son administrados por quien llama; {@code null} = grupos no responde. */
    private static final class GruposDeEnsayo implements AdministracionDelGrupo {
        final Set<UUID> administrados = new HashSet<>();
        final List<UUID> preguntados = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Boolean> administra(UUID grupoId) {
            preguntados.add(grupoId);
            return caido ? Optional.empty() : Optional.of(administrados.contains(grupoId));
        }
    }

    private static AdministradorDelGrupo con(GruposDeEnsayo grupos) {
        // En produccion la lectura corta del grupo corre en la transaccion de solo lectura que le pone Spring; aca se
        // arma
        // a mano, asi que se la damos igual. La pregunta a `grupos` queda FUERA de ella, como en produccion.
        var recursos = new GrupoDeLosRecursos(new Datos(dsl), new GestionRepositorio(), new DisolucionRepositorio()) {
            @Override
            public Optional<UUID> grupoDelReemplazo(UUID reemplazoId, ContextoSesion ctx) {
                return transaccion.execute(t -> super.grupoDelReemplazo(reemplazoId, ctx));
            }

            @Override
            public Optional<UUID> grupoDeLaDisolucion(UUID disolucionId, ContextoSesion ctx) {
                return transaccion.execute(t -> super.grupoDeLaDisolucion(disolucionId, ctx));
            }
        };
        return new AdministradorDelGrupo(grupos, recursos);
    }

    private record Disuelto(UUID grupoId, UUID disolucionId) {}

    private Disuelto disolucion() {
        var escenario = fixtura.escenario(fixtura.usuario());
        var participantes = new ArrayList<UUID>();
        participantes.add(escenario.participanteId());
        for (int i = 1; i < 6; i++) {
            participantes.add(fixtura.otroParticipante(escenario.grupoId()));
        }
        var posiciones = new ArrayList<CuadreDeDisolucion.Posicion>();
        for (int i = 0; i < participantes.size(); i++) {
            posiciones.add(new CuadreDeDisolucion.Posicion(
                    participantes.get(i), bob("2000.00"), i < 3 ? bob("4000.00") : bob("0.00")));
        }
        var salida = transaccion.execute(t -> disolucionCU.iniciar(
                new EntradaDisolucion(
                        escenario.grupoId(),
                        "MORA_GENERALIZADA",
                        "Tres cupos en mora sostenida",
                        bob("12000.00"),
                        bob("12000.00"),
                        bob("6000.00"),
                        posiciones),
                contextoDe(fixtura.usuario())));
        return new Disuelto(escenario.grupoId(), salida.disolucionId());
    }

    private record ConReemplazo(UUID grupoId, UUID reemplazoId) {}

    private ConReemplazo reemplazo() {
        UUID usuario = fixtura.usuario();
        var escenario = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        UUID politica = fixtura.politica(escenario.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        UUID fondo = fixtura.fondo(escenario.grupoId(), politica, "50000.00");
        fixtura.aportarAlFondo(fondo, escenario.participanteId(), "50000.00", "50000.00");
        var expediente = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        escenario.participanteId(),
                        escenario.grupoId(),
                        escenario.periodoId(),
                        escenario.cupoId(),
                        escenario.obligacionId(),
                        "ABANDONO_DE_GRUPO",
                        "CRITICA",
                        "REPORTE_DE_ORGANIZADOR",
                        bob("1000.00"),
                        60,
                        true,
                        "ACTA_ACUERDO",
                        "Acta de expulsion aprobada por el grupo",
                        null,
                        null),
                gestor));
        fixturaDeDeudor.cubiertoPorElFondo(expediente.expedienteId(), "1000.00", gestor.usuarioId(), true);
        UUID entrante = fixtura.otroParticipante(escenario.grupoId());
        var salida = transaccion.execute(t -> reemplazoCU.proponer(
                new EntradaReemplazo(expediente.expedienteId(), escenario.cupoId(), entrante, bob("0.00"), true),
                gestor));
        return new ConReemplazo(escenario.grupoId(), salida.reemplazoId());
    }

    @Test
    @DisplayName(
            "correcto: quien administra el grupo del reemplazo y de la disolucion pasa, y se pregunta por ESE grupo")
    void administradorDelGrupoPasa() {
        var d = disolucion();
        var r = reemplazo();
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(d.grupoId());
        grupos.administrados.add(r.grupoId());
        var guardian = con(grupos);
        var actor = contextoDe(fixtura.usuario());

        guardian.exigirDelGrupo(d.grupoId(), 67, actor);
        guardian.exigirDeLaDisolucion(d.disolucionId(), actor);
        guardian.exigirDelReemplazo(r.reemplazoId(), actor);

        assertThat(grupos.preguntados).containsExactly(d.grupoId(), d.grupoId(), r.grupoId());
    }

    @Test
    @DisplayName(
            "limite: el administrador de OTRO grupo recibe 404 al cerrar la disolucion y al ejecutar el reemplazo ajenos,"
                    + " y la disolucion queda abierta")
    void administradorDeOtroGrupoNoPasa() {
        var ajena = disolucion();
        var reemplazoAjeno = reemplazo();
        var propio = disolucion();
        var grupos = new GruposDeEnsayo();
        grupos.administrados.add(propio.grupoId());
        var guardian = con(grupos);
        var intruso = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> guardian.exigirDeLaDisolucion(ajena.disolucionId(), intruso))
                .isInstanceOf(NoEsDelGrupo.class)
                .hasMessage("Ese recurso no existe.");
        assertThatThrownBy(() -> guardian.exigirDelGrupo(ajena.grupoId(), 67, intruso))
                .isInstanceOf(NoEsDelGrupo.class);
        assertThatThrownBy(() -> guardian.exigirDelReemplazo(reemplazoAjeno.reemplazoId(), intruso))
                .isInstanceOf(NoEsDelGrupo.class);
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.disolucion_anticipada WHERE id = ? AND estado <> 'CERRADA'",
                        ajena.disolucionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite: un recurso inexistente responde IGUAL que uno ajeno (no se cuenta si existe) y sin preguntar a grupos")
    void inexistenteComoAjeno() {
        var grupos = new GruposDeEnsayo();
        var guardian = con(grupos);
        var actor = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> guardian.exigirDeLaDisolucion(UUID.randomUUID(), actor))
                .isInstanceOf(NoEsDelGrupo.class)
                .hasMessage("Ese recurso no existe.");
        assertThatThrownBy(() -> guardian.exigirDelReemplazo(UUID.randomUUID(), actor))
                .isInstanceOf(NoEsDelGrupo.class)
                .hasMessage("Ese recurso no existe.");
        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("limite: el backoffice y el sistema no son «de un grupo»: no se les pregunta a grupos")
    void backofficeYSistemaNoSePreguntan() {
        var d = disolucion();
        var grupos = new GruposDeEnsayo();
        var guardian = con(grupos);

        guardian.exigirDeLaDisolucion(
                d.disolucionId(), ContextoSesion.de(fixtura.usuario(), "BACKOFFICE", new Traza("t-bo")));
        guardian.exigirDeLaDisolucion(
                d.disolucionId(), ContextoSesion.deSistema(UUID.randomUUID(), new Traza("t-sis")));

        assertThat(grupos.preguntados).isEmpty();
    }

    @Test
    @DisplayName("invalido: grupos sin responder es 503 reintentable (falla cerrado), nunca un «si» supuesto ni un 404")
    void gruposCaidoFallaCerrado() {
        var d = disolucion();
        var r = reemplazo();
        var grupos = new GruposDeEnsayo();
        grupos.caido = true;
        var guardian = con(grupos);
        var actor = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> guardian.exigirDelGrupo(d.grupoId(), 67, actor))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> guardian.exigirDeLaDisolucion(d.disolucionId(), actor))
                .isInstanceOf(ServicioNoDisponible.class);
        assertThatThrownBy(() -> guardian.exigirDelReemplazo(r.reemplazoId(), actor))
                .isInstanceOf(ServicioNoDisponible.class);
    }
}
