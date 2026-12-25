package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush.ResultadoDePrueba;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush.Medida;
import bo.aportaya.notificaciones.aplicacion.CampanaNoEncontrada;
import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import bo.aportaya.notificaciones.infraestructura.CampanaPushRepositorio.Contenido;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-180 · armar, probar y aprobar; CU-182 · medir sin inventar. */
class CU180YCU182CampanaPushTest extends BaseDeCampanas {

    private Optional<Integer> medida(UUID campana, String codigo) {
        return medicion.resultados(campana, autora).stream()
                .filter(m -> m.codigo().equals(codigo))
                .map(Medida::valor)
                .findFirst()
                .orElseThrow();
    }

    private int convertir(UUID persona, java.time.OffsetDateTime cuando) {
        return this.<Integer>en(dsl -> medicion.convertir(dsl, persona, "PAGAR_APORTE", cuando));
    }

    private static ContextoSesion sesionDe(UUID persona) {
        return ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("Correcto: crear dos veces con la misma clave deja una sola campana")
    void crearEsIdempotente() {
        UUID clave = UUID.randomUUID();
        var una = gestion.crear(contenido("TODOS", null), clave, autora);
        assertThat(gestion.crear(contenido("TODOS", null), clave, autora).id()).isEqualTo(una.id());
        assertThatThrownBy(() -> gestion.crear(contenido("TODOS", null), clave, revisor))
                .hasMessageContaining("otra campana");
        assertThat(gestion.listar(25, null, null, autora)).hasSize(1);
    }

    @Test
    @DisplayName("Invalido: quien la creo no la aprueba, y no se aprueba una edicion que cambio")
    void cuatroOjos() {
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        gestion.pedirAprobacion(c.id(), autora);
        assertThatThrownBy(() -> gestion.aprobar(c.id(), 1, autora)).hasMessageContaining("otra persona");

        gestion.editar(c.id(), 1, contenido("ANDROID", null), autora);
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("BORRADOR");
        gestion.pedirAprobacion(c.id(), autora);
        assertThatThrownBy(() -> gestion.aprobar(c.id(), 1, revisor)).hasMessageContaining("cambio");

        assertThat(gestion.aprobar(c.id(), 2, revisor).revisadaPor()).contains(revisor.usuarioId());
        assertThatThrownBy(() -> gestion.editar(c.id(), 2, contenido("TODOS", null), autora))
                .hasMessageContaining("cambio");
    }

    @Test
    @DisplayName("Invalido: rechazar sin motivo no se puede; con motivo queda y se puede corregir")
    void rechazo() {
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        gestion.pedirAprobacion(c.id(), autora);
        assertThatThrownBy(() -> gestion.rechazar(c.id(), 1, " ", revisor)).hasMessageContaining("por que");
        assertThat(gestion.rechazar(c.id(), 1, "Falta la fecha", revisor).motivoRechazo())
                .contains("Falta la fecha");
        assertThat(gestion.editar(c.id(), 1, contenido("TODOS", null), autora).motivoRechazo())
                .isEmpty();
    }

    @Test
    @DisplayName("Invalido: texto vacio, largo, con variables, destino que mueve dinero o fecha pasada")
    void contenidoInvalido() {
        for (var texto : java.util.List.of(
                new TextoDeCampana("", "x", "/pasanaku"),
                new TextoDeCampana("a".repeat(51), "x", "/pasanaku"),
                new TextoDeCampana("a", "b".repeat(151), "/pasanaku"),
                new TextoDeCampana("Hola {{nombre}}", "x", "/pasanaku"),
                new TextoDeCampana("a", "b\nc", "/pasanaku"),
                new TextoDeCampana("a", "b", "/billetera/retirar"))) {
            assertThatThrownBy(() -> gestion.crear(
                            new Contenido("n", texto, "TODOS", "INFORMAR", null), UUID.randomUUID(), autora))
                    .as(texto.toString())
                    .isInstanceOf(RuntimeException.class);
        }
        assertThatThrownBy(() -> gestion.crear(
                        contenido("TODOS", reloj.ahora().minusSeconds(1).atOffset(ZoneOffset.UTC)),
                        UUID.randomUUID(),
                        autora))
                .hasMessageContaining("ya paso");
        assertThat(new TextoDeCampana("a".repeat(50), "b".repeat(150), "/pasanaku").problema())
                .isEmpty();
    }

    @Test
    @DisplayName("La prueba sale solo al telefono de quien la pide y no cuenta; sin telefono dice que hacer")
    void prueba() {
        alcanzable();
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        assertThatThrownBy(() -> gestion.probar(c.id(), autora)).hasMessageContaining("entra a la app");

        String mio = telefono(autora.usuarioId(), "ANDROID");
        assertThat(gestion.probar(c.id(), autora)).isEqualTo(ResultadoDePrueba.ACEPTADA);
        assertThat(proveedor.telefonos).containsExactly(mio);
        assertThat(fixtura.fetchCount(
                        org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("notificaciones", "destinatario_campana"))))
                .isZero();
    }

    @Test
    @DisplayName(
            "Medir: antes de empezar y en lo que nadie informa dice sin medicion; el toque cuenta una vez y del dueno")
    void medir() {
        UUID p = alcanzable();
        var c = aprobada(new Contenido(
                "Aportes",
                new TextoDeCampana("Ponete al dia", "Mira tu estado.", "/pasanaku/mi-estado"),
                "TODOS",
                "PAGAR_APORTE",
                null));
        assertThat(medida(c.id(), "ENVIADOS")).isEmpty();
        envio.prepararLasQueTocan();
        envio.enviarLote(10);
        UUID envioId = UUID.fromString(proveedor.avisos.get(0).datos().get("envioId"));

        assertThat(medida(c.id(), "ACEPTADOS")).contains(1);
        assertThat(medida(c.id(), "RECIBIDOS")).isEmpty();
        assertThat(medida(c.id(), "TOCADOS")).contains(0);

        assertThatThrownBy(() -> medicion.tocar(envioId, sesionDe(persona()))).isInstanceOf(CampanaNoEncontrada.class);
        medicion.tocar(envioId, sesionDe(p));
        medicion.tocar(envioId, sesionDe(p));
        assertThat(medida(c.id(), "TOCADOS")).contains(1);

        reloj.adelantar(Duration.ofHours(72));
        var justo = reloj.ahora().atOffset(ZoneOffset.UTC);
        assertThat(convertir(p, justo.plusSeconds(1))).isZero();
        assertThat(convertir(p, justo)).isEqualTo(1);
        assertThat(convertir(p, justo)).isZero();
        assertThat(medida(c.id(), "CONVERSIONES")).contains(1);
    }

    @Test
    @DisplayName("Medir: una campana que solo informa no muestra cero conversiones, muestra que no se mide")
    void sinObjetivo() {
        alcanzable();
        var c = aprobada(contenido("TODOS", null));
        envio.prepararLasQueTocan();
        assertThat(medida(c.id(), "CONVERSIONES")).isEmpty();
    }

    @Test
    @DisplayName("La politica nace provisoria; al cambiarla queda decidida y la anterior no se borra")
    void politica() {
        assertThat(gestion.politica(autora).provisoria()).isTrue();
        gestion.definirPolitica(new PoliticaDeMarketing(LocalTime.of(21, 0), LocalTime.of(8, 0), 1, 7, true), autora);
        assertThat(gestion.politica(autora).provisoria()).isFalse();
        assertThat(gestion.politica(autora).maximoEnvios()).isEqualTo(1);
        assertThat(fixtura.fetchCount(
                        org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("notificaciones", "politica_marketing"))))
                .isEqualTo(2);
    }
}
