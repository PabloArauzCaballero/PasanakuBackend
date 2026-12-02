package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.organizador.aplicacion.CU90HabilitacionBasica;
import bo.aportaya.organizador.aplicacion.CU90PostularOrganizador.EntradaPostulacion;
import bo.aportaya.organizador.aplicacion.ConsultarHabilitacion;
import bo.aportaya.organizador.infraestructura.ContratoRepositorio;
import bo.aportaya.organizador.infraestructura.OrganizadorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-6 (B-04b) · habilitacion de organizador con el ROL REAL del servicio ({@code svc_organizador}, RLS forzada sobre
 * {@code organizador.organizador} y {@code organizador.solicitud_organizador}): la persona postula y consulta bajo SU
 * sesion, el backoffice aprueba bajo la suya, y la via basica (contrato Aprendiz) escribe la ficha. Las demas pruebas
 * de CU-90 corren como el dueno de la base y no ven las politicas de fila. Datos sinteticos.
 */
class CU90CicloRolRealTest extends BaseDeResolucion {

    private static <T> T comoServicio(Supplier<T> casoDeUso) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_organizador");
            return casoDeUso.get();
        });
    }

    @Test
    @DisplayName(
            "rls: EJEC-6 · con svc_organizador, la persona postula, el backoffice aprueba y la persona ve su ficha")
    void postularAprobarYConsultarConElRolReal() {
        UUID solicitante = fixtura.usuario();
        var kyc = fixtura.kycAprobado(solicitante);

        var postulacion = comoServicio(() -> postulacionCU.postular(
                new EntradaPostulacion(
                        "Quiero organizar el pasanaku de mi barrio",
                        "Tres pasanakus como participante",
                        kyc,
                        new BigDecimal("82.00"),
                        medidos),
                contextoDe(solicitante)));
        assertThat(estadoSolicitud(postulacion.solicitudId())).isEqualTo("PENDIENTE");

        var resultado = comoServicio(() -> resolucionCU.resolver(
                entrada(postulacion.solicitudId(), UUID.randomUUID(), "APROBAR", "Cumple y tiene historial", 0),
                comoBackoffice(backoffice)));

        assertThat(resultado.decision().organizadorId()).isNotNull();
        assertThat(estadoSolicitud(postulacion.solicitudId())).isEqualTo("APROBADA");
        assertThat(contar(
                        "SELECT count(*) FROM organizador.organizador WHERE id=? AND usuario_id=?",
                        resultado.decision().organizadorId(),
                        solicitante))
                .isEqualTo(1);

        // La persona lee SU ficha bajo su sesion: la politica de fila le deja ver la propia (lectura por titular).
        var consultar = new ConsultarHabilitacion(new Datos(dsl));
        var personal = comoServicio(() -> consultar.personal(solicitante, contextoDe(solicitante)));
        assertThat(personal.organizadorId()).isEqualTo(resultado.decision().organizadorId());
    }

    @Test
    @DisplayName(
            "rls: EJEC-6 · con svc_organizador, la via basica crea la ficha Aprendiz, la firma y la deja habilitada")
    void habilitacionBasicaConElRolReal() {
        var basica = new CU90HabilitacionBasica(
                new Datos(dsl),
                new OrganizadorRepositorio(),
                new ContratoRepositorio(),
                new Outbox("organizador"),
                Reloj.delSistema(),
                GRUPOS_APRENDIZ,
                MONTO_APRENDIZ);
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);

        var r = comoServicio(() -> basica.habilitar(true, CU90HabilitacionBasica.VERSION, ctx));
        assertThat(r.esNueva()).isTrue();
        UUID token = fixtura.tokenDeFirma(usuario);
        Boolean firmado = comoServicio(() -> basica.firmar(r.contratoId(), token, ctx));

        assertThat(firmado).isTrue();
        assertThat(comoServicio(() -> basica.estado(ctx)).habilitado()).isTrue();
        assertThat(comoServicio(() -> contratoCU.puedeCrearGrupos(r.organizadorId(), ctx)))
                .isTrue();
    }
}
