package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante;
import bo.aportaya.publicidad.aplicacion.CU110AltaDeAnunciante.EntradaAnunciante;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza.EntradaPieza;
import bo.aportaya.publicidad.aplicacion.CU112ModerarPieza.EntradaRevision;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.infraestructura.CreativaRepositorio;
import bo.aportaya.publicidad.infraestructura.OrganizadoresPorHttp;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H4.S5.M3 · regla 98.8.4: con {@code organizador} apagado, publicidad FALLA CERRADO — CU-110 no da de alta a un
 * organizador (AP-CU110-05) y CU-112 no deja moderar la pieza de un organizador (AP-CU112-05) — sin escribir nada. Caso
 * de uso real, PostgreSQL real y ADAPTADOR REAL ({@link OrganizadoresPorHttp}) contra un servidor HTTP de verdad que se
 * apaga ({@link DependidoDeEnsayo}). Vivo, el contrato decide: HABILITADO pasa, SUSPENDIDO no (AP-CU110-01), y el
 * dueno de la pieza no la modera (AP-CU112-03).
 */
class CU110CaidaDeOrganizadorTest extends EscenarioDeCampana {

    private OrganizadoresPorHttp adaptador(DependidoDeEnsayo organizador) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new OrganizadoresPorHttp(
                RestClient.builder().requestFactory(fabrica),
                organizador.urlBase(),
                new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 3),
                CredencialDeServicio.fija("token-de-servicio-publicidad"));
    }

    private static String estado(UUID organizador, UUID usuario, String estado) {
        return "{\"organizadorId\":\"%s\",\"usuarioId\":\"%s\",\"estado\":\"%s\"}"
                .formatted(organizador, usuario, estado);
    }

    private static EntradaAnunciante deOrganizador(UUID organizador) {
        return new EntradaAnunciante(
                "ORGANIZADOR", organizador, null, "Pasanaku del barrio", new BigDecimal("5000.00"), "BOB");
    }

    private int anunciantesDe(UUID organizador) {
        return contar("SELECT count(*)::int FROM publicidad.anunciante WHERE organizador_id = ?", organizador);
    }

    @Test
    @DisplayName(
            "rechaza el alta con AP-CU110-05 si organizador esta apagado, sin escribir; vivo, HABILITADO da de alta y SUSPENDIDO rechaza con AP-CU110-01")
    void altaConOrganizadorCaido() {
        UUID organizador = UUID.randomUUID();
        UUID usuario = UUID.randomUUID();
        try (var vivo = new DependidoDeEnsayo().responder(200, estado(organizador, usuario, "HABILITADO"))) {
            var cu110 = new CU110AltaDeAnunciante(
                    new Datos(dsl),
                    new AnuncianteRepositorio(),
                    adaptador(vivo),
                    new Outbox("publicidad"),
                    Reloj.delSistema(),
                    transaccion.getTransactionManager());
            // organizador_id es ahora una referencia logica: no hace falta la fila ajena para escribirla.
            UUID real = fixtura.organizador("HABILITADO");
            vivo.responder(200, estado(real, usuario, "HABILITADO"));
            assertThat(cu110.darDeAlta(deOrganizador(real), operaciones).anuncianteId())
                    .isNotNull();

            vivo.responder(200, estado(organizador, usuario, "SUSPENDIDO"));
            assertThatThrownBy(() -> cu110.darDeAlta(deOrganizador(organizador), operaciones))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU110-01"));

            vivo.responder(200, estado(organizador, usuario, "HABILITADO"));
            vivo.caer();
            assertThatThrownBy(() -> cu110.darDeAlta(deOrganizador(organizador), operaciones))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU110-05"));
            assertThat(anunciantesDe(organizador)).isZero();
        }
    }

    @Test
    @DisplayName(
            "rechaza moderar con AP-CU112-05 si organizador esta apagado; vivo, el dueno no modera (AP-CU112-03) y otro si")
    void moderacionConOrganizadorCaido() {
        UUID dueno = fixtura.usuarioDelOrganizador(organizadorId);
        UUID piezaA = transaccion.execute(t -> moderacionCU.subir(
                new EntradaPieza(anuncianteId, "Promo", "Sumate", "https://cdn.aportaya.bo/promo.png", "IMAGEN"),
                operaciones));
        UUID piezaB = transaccion.execute(t -> moderacionCU.subir(
                new EntradaPieza(anuncianteId, "Promo 2", "Sumate", "https://cdn.aportaya.bo/promo2.png", "IMAGEN"),
                operaciones));
        try (var organizador = new DependidoDeEnsayo().responder(200, estado(organizadorId, dueno, "HABILITADO"))) {
            var cu112 = new CU112ModerarPieza(
                    new Datos(dsl),
                    new CreativaRepositorio(),
                    adaptador(organizador),
                    new Outbox("publicidad"),
                    Reloj.delSistema(),
                    transaccion.getTransactionManager());

            assertThatThrownBy(() -> cu112.moderar(new EntradaRevision(piezaA, "APROBADA", null), contextoDe(dueno)))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU112-03"));
            var moderador = contextoDe(fixtura.usuario());
            assertThat(cu112.moderar(new EntradaRevision(piezaA, "APROBADA", null), moderador)
                            .estadoModeracion())
                    .isEqualTo("APROBADA");

            organizador.caer();
            assertThatThrownBy(() -> cu112.moderar(new EntradaRevision(piezaB, "APROBADA", null), moderador))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e ->
                            assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU112-05"));
            assertThat(contar(
                            "SELECT count(*)::int FROM publicidad.revision_creativa WHERE pieza_creativa_id = ?",
                            piezaB))
                    .isZero();
        }
    }
}
