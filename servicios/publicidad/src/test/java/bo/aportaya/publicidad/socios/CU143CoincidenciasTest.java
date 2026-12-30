package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeDatosPedidosKafka;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-143 paso 6a · la bandeja del oficial, quien intervino y el pedido de datos, contra PostgreSQL real. */
class CU143CoincidenciasTest extends BaseDeSocios {

    private CoincidenciasDeSocio coincidencias() {
        return new CoincidenciasDeSocio(
                tx, new CoincidenciasRepositorio(), vinculos, frenoRepo, enCumplimiento, metricas);
    }

    /** Un negocio con coincidencia en la empresa y en su beneficiaria. */
    private UUID conCoincidencias(UUID operador) {
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        UUID representante = usuario();
        identidad.niveles.put(representante, "COMPLETO");
        designar(socio, representante, sesionDe(operador));
        beneficiarioUnico(socio, operador);
        cumplimiento.resultado = "COINCIDENCIA_POTENCIAL";
        cumplimiento.porDocumento.put("1000001", "COINCIDENCIA_POTENCIAL");
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        return socio;
    }

    private List<CoincidenciaDeSocio> de(UUID socio, UUID quienMira) {
        var todas = new java.util.ArrayList<CoincidenciaDeSocio>();
        String cursor = null;
        do {
            var p = coincidencias().listar(false, 1, cursor, sesionDe(quienMira));
            assertThat(p.items()).hasSizeLessThanOrEqualTo(1);
            todas.addAll(p.items());
            cursor = p.proximoCursor().orElse(null);
        } while (cursor != null);
        assertThat(todas).extracting(CoincidenciaDeSocio::cribadoId).doesNotHaveDuplicates();
        return todas.stream().filter(c -> c.socioId().equals(socio)).toList();
    }

    @Test
    @DisplayName(
            "Dado un negocio y su beneficiaria con coincidencia · Cuando el oficial abre la bandeja · Entonces ve las dos, sin el documento entero")
    void bandeja() {
        UUID operador = usuario();
        UUID socio = conCoincidencias(operador);
        var suyas = de(socio, usuario());
        assertThat(suyas).hasSize(2).allSatisfy(c -> {
            assertThat(c.intervine()).isFalse();
            assertThat(c.esperaDatos()).isFalse();
            assertThat(c.documentoEnmascarado()).startsWith("***").hasSize(6);
        });
        assertThat(suyas).extracting(CoincidenciaDeSocio::delNegocio).containsExactlyInAnyOrder(true, false);
        assertThat(de(socio, operador)).allMatch(CoincidenciaDeSocio::intervine);
        UUID una = suyas.get(0).cribadoId();
        assertThat(coincidencias().ver(una, sesionDe(usuario())).cribadoId()).isEqualTo(una);
        fixturaDeResuelta(socio, una);
        assertThatThrownBy(() -> coincidencias().ver(una, sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
        assertThat(de(socio, usuario())).hasSize(1);
    }

    private void fixturaDeResuelta(UUID socio, UUID cribado) {
        tx.en(
                sesionDe(usuario()),
                dsl -> controlesRepo.resolver(dsl, socio, cribado, "DESCARTADA", usuario(), ahora()));
    }

    @Test
    @DisplayName(
            "rechaza dar por ajeno a quien abrió, cargó, pidió el control o envió; quien solo decidió no cuenta, y sin expediente es 404")
    void quienIntervino() {
        var coincidencias = coincidencias();
        UUID abrio = usuario();
        UUID socio = conCoincidencias(abrio);
        UUID envio = usuario();
        UUID decidio = usuario();
        tx.en(sesionDe(envio), dsl -> {
            cargaRepo.anotar(
                    dsl,
                    socio,
                    envio,
                    bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion.ENVIO_A_REVISION,
                    ahora());
            return null;
        });
        tx.en(sesionDe(decidio), dsl -> {
            cargaRepo.anotar(
                    dsl,
                    socio,
                    decidio,
                    bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Actuacion.DECISION,
                    ahora());
            return null;
        });
        assertThat(coincidencias.intervino(socio, abrio, "127.0.0.1", sesionDe(usuario())))
                .isTrue();
        assertThat(coincidencias.intervino(socio, envio, "127.0.0.1", sesionDe(usuario())))
                .isTrue();
        assertThat(coincidencias.intervino(socio, decidio, "127.0.0.1", sesionDe(usuario())))
                .isFalse();
        assertThat(coincidencias.intervino(socio, usuario(), "127.0.0.1", sesionDe(usuario())))
                .isFalse();
        assertThatThrownBy(() -> coincidencias.intervino(UUID.randomUUID(), abrio, "127.0.0.1", sesionDe(usuario())))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
    }

    private static java.time.OffsetDateTime ahora() {
        return java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC);
    }

    @Test
    @DisplayName(
            "evento duplicado: el pedido de datos observa el expediente una vez, dice qué falta y no por qué; uno fuera de la lista se rechaza")
    void datosPedidos() {
        UUID operador = usuario();
        UUID socio = conCoincidencias(operador);
        var consumidor = new ConsumidorDeDatosPedidosKafka(
                datos, new CoincidenciasRepositorio(), controlesRepo, transacciones, Reloj.delSistema());
        UUID cribado = de(socio, usuario()).stream()
                .filter(c -> !c.delNegocio())
                .findFirst()
                .orElseThrow()
                .cribadoId();
        String cuerpo = "{\"cribadoId\":\"" + cribado + "\",\"referenciaId\":\"" + socio
                + "\",\"datos\":[\"DOMICILIO\",\"DOCUMENTO_DE_IDENTIDAD\"]}";
        UUID evento = UUID.randomUUID();
        int antes = version(socio);
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), cuerpo)).isTrue();
        assertThat(consumidor.procesar(evento, UUID.randomUUID(), cuerpo)).isFalse();
        assertThat(version(socio)).isEqualTo(antes + 1);
        var ficha = expedientes.ver(socio, sesionDe(operador)).ficha();
        assertThat(ficha.estado()).isEqualTo("OBSERVADO");
        assertThat(ficha.motivoDecision())
                .contains("documento de identidad vigente", "comprobante de domicilio")
                .doesNotContainIgnoringCase("lista", "coincidencia");
        assertThat(de(socio, usuario())).allMatch(CoincidenciaDeSocio::esperaDatos);
        assertThatThrownBy(() -> consumidor.procesar(
                        UUID.randomUUID(), UUID.randomUUID(), cuerpo.replace("DOMICILIO", "PORQUE_SI")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
