package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.socios.dominio.ControlEnListas.Estado;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.infraestructura.CoincidenciasRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosKafka;
import bo.aportaya.publicidad.socios.infraestructura.ConsumidorDeCribadosLiberadosKafka;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** R-PUB-35 · una coincidencia confirmada frena al negocio, y quien es parte de el no resuelve nada suyo (CU-143). */
class CU143FrenoPorCoincidenciaTest extends BaseDeSocios {

    private static final String DUENA_CON_COINCIDENCIA = "3000019";

    private final ConsumidorDeCribadosKafka resueltos =
            new ConsumidorDeCribadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());
    private final ConsumidorDeCribadosLiberadosKafka liberados =
            new ConsumidorDeCribadosLiberadosKafka(datos, controlesRepo, frenoRepo, transacciones, Reloj.delSistema());

    private CoincidenciasDeSocio coincidencias() {
        return new CoincidenciasDeSocio(
                tx, new CoincidenciasRepositorio(), partes, frenoRepo, enCumplimiento, metricas);
    }

    private void aviso(UUID socio, UUID cribado, String resultado, UUID quien) {
        assertThat(resueltos.procesar(UUID.randomUUID(), UUID.randomUUID(), cuerpo(socio, cribado, resultado, quien)))
                .isTrue();
    }

    private static String cuerpo(UUID socio, UUID cribado, String resultado, UUID quien) {
        return "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"resultado\":\"%s\",\"resueltoPor\":\"%s\"}"
                .formatted(cribado, socio, resultado, quien);
    }

    private static String liberacion(UUID socio, UUID cribado, UUID quien) {
        return "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"liberadoPor\":\"%s\"}".formatted(cribado, socio, quien);
    }

    /** Un alta completa cuya duena declarada coincide con una lista. Devuelve el cribado de esa duena. */
    private UUID duenaConCoincidencia(UUID socio, UUID operador) {
        cumplimiento.porDocumento.put(DUENA_CON_COINCIDENCIA, "COINCIDENCIA_POTENCIAL");
        declarar(socio, operador, "Duena Sintetica Observada", DUENA_CON_COINCIDENCIA);
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        return UUID.fromString(uno(
                "SELECT cribado_id FROM publicidad.beneficiario_final_socio WHERE socio_comercial_id = ? AND sustituido_en IS NULL",
                socio));
    }

    private void declarar(UUID socio, UUID operador, String nombre, String documento) {
        cargar.declararBeneficiarios(
                socio, List.of(beneficiario(nombre, documento, "100")), version(socio), sesionDe(operador));
    }

    private void noSeAprueba(UUID socio, UUID quien, String falta) {
        assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(quien)))
                .isInstanceOfSatisfying(ErrorDeSocio.class, e -> {
                    assertThat(e.codigo()).isEqualTo("AP-CU143-05");
                    assertThat(e.detalle().get("faltantes")).isEqualTo(List.of(falta));
                });
        laBaseRechaza(
                "UPDATE publicidad.expediente_kyb_socio SET estado = 'APROBADO', resuelto_por = ?, resuelto_en = now() WHERE socio_comercial_id = ?",
                quien,
                socio);
    }

    private static void laBaseRechaza(String sql, Object... parametros) {
        assertThatThrownBy(() -> fixtura.execute(sql, parametros)).hasMessageContaining("R-PUB-35");
    }

    @Test
    @DisplayName(
            "rechaza aprobar un negocio con una coincidencia confirmada aunque cambien al dueño y el control nuevo salga limpio; solo la liberación lo destraba")
    void cambiarAlDuenoNoBorraLaConfirmada() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        UUID cribado = duenaConCoincidencia(socio, operador);
        UUID oficial = usuario();
        aviso(socio, cribado, "CONFIRMADA", oficial);

        declarar(socio, operador, "Otra Persona Limpia", "1000002");
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        noSeAprueba(socio, usuario(), "COINCIDENCIA_CONFIRMADA");
        var frenado = expedientes.ver(socio, sesionDe(usuario()));
        assertThat(frenado.ficha().estado()).isEqualTo("OBSERVADO");
        assertThat(frenado.controles()).singleElement().satisfies(c -> {
            assertThat(c.nombre()).isEqualTo("Duena Sintetica Observada");
            assertThat(c.estado()).isEqualTo(Estado.CONFIRMADA);
            assertThat(c.vigente()).isFalse();
        });
        assertThatThrownBy(() -> cargar.enviarARevision(socio, version(socio), sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU143-05"));

        assertThat(coincidencias().ver(cribado, sesionDe(oficial)).laConfirme()).isTrue();
        assertThat(coincidencias().ver(cribado, sesionDe(usuario())).laConfirme())
                .isFalse();
        assertThatThrownBy(() ->
                        liberados.procesar(UUID.randomUUID(), UUID.randomUUID(), liberacion(socio, cribado, oficial)))
                .hasMessageContaining("ck_cribado_de_socio_liberado");
        UUID otroOficial = usuario();
        assertThat(liberados.procesar(UUID.randomUUID(), UUID.randomUUID(), liberacion(socio, cribado, otroOficial)))
                .isTrue();
        // Quien la confirmo o la libero no aprueba: lo dice el servidor y tambien la base.
        for (UUID parteDeLaDecision : List.of(oficial, otroOficial)) {
            assertThatThrownBy(() -> resolver(socio, "APROBAR", null, sesionDe(parteDeLaDecision)))
                    .isInstanceOfSatisfying(
                            ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU143-06"));
            laBaseRechaza(
                    "UPDATE publicidad.expediente_kyb_socio SET estado = 'APROBADO', resuelto_por = ?, resuelto_en = now() WHERE socio_comercial_id = ?",
                    parteDeLaDecision,
                    socio);
        }
        var aprobado = resolver(socio, "APROBAR", null, sesionDe(usuario()));
        assertThat(aprobado.ficha().estado()).isEqualTo("APROBADO");
        assertThat(aprobado.controles()).extracting(c -> c.estado()).containsExactly(Estado.LIBERADA);
    }

    @ParameterizedTest
    @ValueSource(strings = {"COINCIDENCIA_SIN_RESOLVER", "COINCIDENCIA_CONFIRMADA"})
    @DisplayName("rechaza aprobar tras cambiar al representante de un negocio con una coincidencia, resuelta o no")
    void cambiarAlRepresentanteNoLaBorra(String falta) {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        cumplimiento.resultado = "COINCIDENCIA_POTENCIAL";
        UUID cribado = cribar(socio, UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .cribadoId();
        UUID anterior = UUID.fromString(
                uno("SELECT representante_legal_id FROM publicidad.socio_comercial WHERE id = ?", socio));
        if (falta.endsWith("CONFIRMADA")) {
            aviso(socio, cribado, "CONFIRMADA", usuario());
        }
        UUID otro = usuario();
        identidad.niveles.put(otro, "INTERMEDIO");
        designar(socio, otro, sesionDe(operador));
        cumplimiento.resultado = "SIN_COINCIDENCIA";
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        noSeAprueba(socio, usuario(), falta);
        // Y sigue en la bandeja de cumplimiento, que es donde se resuelve o se libera.
        assertThat(coincidencias().ver(cribado, sesionDe(usuario())).confirmada())
                .isEqualTo(falta.endsWith("CONFIRMADA"));
        // Haber sido el representante controlado tambien cuenta: no se sale del medio cambiando de cargo.
        assertThat(coincidencias().intervino(socio, anterior, sesionDe(usuario())))
                .isTrue();
    }

    @Test
    @DisplayName(
            "rechaza que resuelva o decida quien abrió el alta, su representante, quien tiene un acceso activo, su dueño y quien fue su dueño")
    void quienEsParteNoResuelveNada() {
        UUID abrio = usuario();
        UUID socio = expedienteCompleto(abrio);
        UUID cribado = duenaConCoincidencia(socio, abrio);
        UUID representante = UUID.fromString(
                uno("SELECT representante_legal_id FROM publicidad.socio_comercial WHERE id = ?", socio));
        UUID conAcceso = vinculado(socio, "ADMIN");
        UUID duena = usuario();
        accesos.nombres.put(duena, "Persona Dueña de");
        UUID exDuena = usuario();
        accesos.nombres.put(exDuena, "Antigua Titular");
        declarar(socio, abrio, "TITULAR SOCIOS ANTIGUA", "1000003");
        declarar(socio, abrio, "Socios Dueña Persona", "1000004");
        UUID ajeno = usuario();
        assertThat(coincidencias().intervino(socio, ajeno, sesionDe(ajeno))).isFalse();
        for (UUID parte : List.of(abrio, representante, conAcceso, duena, exDuena)) {
            assertThat(coincidencias().intervino(socio, parte, sesionDe(ajeno))).isTrue();
            for (String decision : List.of("APROBAR", "OBSERVAR", "RECHAZAR")) {
                assertThatThrownBy(() -> resolver(socio, decision, "Motivo de prueba", sesionDe(parte)))
                        .isInstanceOfSatisfying(
                                ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU143-06"));
            }
        }
        // La base, sin pasar por el servidor. A quien solo abrio el alta lo frena cumplimiento y R-PUB-12.
        for (UUID parte : List.of(representante, conAcceso, duena, exDuena)) {
            laBaseRechaza(
                    "UPDATE publicidad.cribado_de_socio SET resultado = 'DESCARTADA', resuelto_por = ?, resuelto_en = now() WHERE cribado_id = ?",
                    parte,
                    cribado);
            laBaseRechaza(
                    "UPDATE publicidad.expediente_kyb_socio SET estado = 'RECHAZADO', motivo_decision = 'x', resuelto_por = ?, resuelto_en = now() WHERE socio_comercial_id = ?",
                    parte,
                    socio);
            assertThatThrownBy(() -> aviso(socio, cribado, "DESCARTADA", parte)).hasMessageContaining("R-PUB-35");
        }
        aviso(socio, cribado, "CONFIRMADA", ajeno);
        laBaseRechaza(
                "UPDATE publicidad.cribado_de_socio SET liberado_por = ?, liberado_en = now() WHERE cribado_id = ?",
                duena,
                cribado);
        laBaseRechaza("UPDATE publicidad.cribado_de_socio SET resultado = 'DESCARTADA' WHERE cribado_id = ?", cribado);
        accesos.caida = true;
        assertThatThrownBy(() -> coincidencias().intervino(socio, usuario(), sesionDe(ajeno)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(503));
    }

    @Test
    @DisplayName(
            "rechaza que alguien del equipo habilite el paquete o dé accesos a su propio negocio, o que se lo designe por su identificador")
    void desdeElEquipoNoSeAdministraLoPropio() {
        UUID socio = socioActivoConProducto();
        UUID propio = vinculado(socio, "ADMIN");
        assertThatThrownBy(() ->
                        cu175.habilitar(socio, GENERAL, null, UUID.randomUUID().toString(), sesionDe(propio)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(403));
        // Con un acceso propio entra como usuario del negocio, con sus limites; sin el, no lo toca desde el equipo.
        UUID representante = UUID.fromString(
                uno("SELECT representante_legal_id FROM publicidad.socio_comercial WHERE id = ?", socio));
        UUID vinculo = UUID.fromString(
                uno("SELECT id FROM publicidad.representante_socio_comercial WHERE usuario_id = ?", propio));
        assertThatThrownBy(() ->
                        cambios.revocar(socio, vinculo, UUID.randomUUID().toString(), sesionDe(representante), true))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.codigo()).isEqualTo("AP-CU145-03"));
        UUID operador = usuario();
        UUID nuevo = expedienteCompleto(operador);
        UUID interno = usuario();
        identidad.niveles.put(interno, "COMPLETO");
        accesos.internos.add(interno);
        assertThatThrownBy(() -> designar(nuevo, interno, sesionDe(operador)))
                .isInstanceOfSatisfying(
                        ErrorDeSocio.class, e -> assertThat(e.estado()).isEqualTo(404));
    }

    @Test
    @DisplayName(
            "fuera de orden: una liberación que llega antes que la confirmación se rechaza para reintentarse, y repetida no hace nada")
    void liberacionAntesDeTiempo() {
        UUID operador = usuario();
        UUID socio = expedienteCompleto(operador);
        UUID cribado = duenaConCoincidencia(socio, operador);
        UUID evento = UUID.randomUUID();
        String cuerpo = liberacion(socio, cribado, usuario());
        assertThatThrownBy(() -> liberados.procesar(evento, UUID.randomUUID(), cuerpo))
                .isInstanceOf(IllegalStateException.class);
        aviso(socio, cribado, "CONFIRMADA", usuario());
        assertThat(coincidencias().listar(true, 50, null, sesionDe(usuario())).items())
                .anySatisfy(c -> assertThat(c.cribadoId()).isEqualTo(cribado));
        assertThat(liberados.procesar(evento, UUID.randomUUID(), cuerpo)).isTrue();
        assertThat(liberados.procesar(evento, UUID.randomUUID(), cuerpo)).isFalse();
        assertThat(expedientes.ver(socio, sesionDe(usuario())).faltantes()).isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza vender mientras el negocio está frenado, aunque ya estuviera aprobado; liberado, vuelve a vender")
    void unNegocioFrenadoNoVende() {
        UUID socio = socioActivoConProducto();
        // Una coincidencia que seguia sin resolver cuando el alta ya estaba aprobada: publicidad se entera por el
        // aviso.
        UUID cribado = controlAnotado(socio);
        aviso(socio, cribado, "CONFIRMADA", usuario());
        assertThat(uno("SELECT publicidad.socio_verificado(?)", socio)).isEqualTo("false");
        liberados.procesar(UUID.randomUUID(), UUID.randomUUID(), liberacion(socio, cribado, usuario()));
        assertThat(uno("SELECT publicidad.socio_verificado(?)", socio)).isEqualTo("true");
    }
}
