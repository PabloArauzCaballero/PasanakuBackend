package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion.EntradaEvento;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje.EntradaPuntaje;
import bo.aportaya.transparencia.dominio.IndicadoresDeReputacion;
import bo.aportaya.transparencia.dominio.PuntajeDeReputacion;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-71 · Lo que la base y el caso de uso rechazan. */
class CU71RechazosTest extends BaseDeTransparencia {

    private static final IndicadoresDeReputacion INDICADORES = new IndicadoresDeReputacion(
            new BigDecimal("0.90"), new BigDecimal("0.05"), new BigDecimal("6000.00"), 2, 0, 0, 14);

    private record Caso(UUID usuario, UUID grupo, UUID participante, ContextoSesion ctx) {}

    private Caso conHistorial() {
        UUID usuario = fixtura.usuario();
        UUID grupo = fixtura.grupo();
        UUID participante = fixtura.participante(grupo, usuario);
        var ctx = contextoDe(usuario);
        String[] tipos = {"APORTE_ANTICIPADO", "APORTE_PUNTUAL", "DEUDA_CASTIGADA"};
        String[] referencias = {"OBLIGACION_APORTE", "OBLIGACION_APORTE", "REGISTRO_INCUMPLIMIENTO"};
        for (int i = 0; i < 3; i++) {
            int indice = i;
            transaccion.execute(t -> eventoCU.registrar(
                    new EntradaEvento(
                            usuario,
                            grupo,
                            participante,
                            tipos[indice],
                            referencias[indice],
                            UUID.randomUUID(),
                            "Hecho " + indice,
                            true,
                            OffsetDateTime.now(ZoneOffset.UTC)),
                    ComoElServicio.operador(ctx)));
        }
        return new Caso(usuario, grupo, participante, ctx);
    }

    private List<PuntajeDeReputacion.Medicion> mediciones() {
        return List.of(
                new PuntajeDeReputacion.Medicion(
                        "PUNTUALIDAD_DE_APORTE", new BigDecimal("18"), new BigDecimal("0.9000")),
                new PuntajeDeReputacion.Medicion("MORA_ACUMULADA", new BigDecimal("3"), new BigDecimal("0.1000")));
    }

    @Test
    @DisplayName("rechaza por R-AUD-01")
    void rechazaRAUD01() {
        // El puntaje se recalcula y se reemplaza —no es append-only—, pero los eventos
        // de los que sale si lo son. Es lo que hace que un puntaje viejo se pueda
        // reconstruir aunque la fila ya no este.
        Caso c = conHistorial();
        transaccion.execute(t -> puntajeCU.recalcular(
                new EntradaPuntaje(c.usuario(), mediciones(), List.of(), INDICADORES),
                ComoElServicio.operador(c.ctx())));

        assertThat(rechazaLaBase("DELETE FROM transparencia.evento_reputacion WHERE usuario_id = ?", c.usuario()))
                .contains("R-AUD-01");
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.evento_reputacion WHERE usuario_id = ?", c.usuario()))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("rechaza por R-REP-02")
    void rechazaRREP02() {
        // Un solo puntaje vigente por usuario. Dos harian que dos consultas del mismo
        // dia dieran numeros distintos, y no habria forma de decir cual manda.
        Caso c = conHistorial();
        transaccion.execute(t -> puntajeCU.recalcular(
                new EntradaPuntaje(c.usuario(), mediciones(), List.of(), INDICADORES),
                ComoElServicio.operador(c.ctx())));

        assertThat(rechazaLaBase(
                        """
                        INSERT INTO transparencia.puntaje_reputacion
                            (usuario_id, modelo_id, puntaje, nivel_confianza, indice_puntualidad,
                             tasa_incumplimiento, grupos_completados, grupos_abandonados,
                             incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
                             modelo_version, vigente_desde, calculado_en, proximo_recalculo_en)
                        SELECT usuario_id, modelo_id, 999.00, nivel_confianza, indice_puntualidad,
                               tasa_incumplimiento, grupos_completados, grupos_abandonados,
                               incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
                               modelo_version, now(), now(), now() + interval '30 days'
                          FROM transparencia.puntaje_reputacion WHERE usuario_id = ? AND vigente_hasta IS NULL
                        """,
                        c.usuario()))
                .contains("uq_puntaje_reputacion_vigente");
    }

    @Test
    @DisplayName("rechaza por R-REP-03")
    void rechazaRREP03() {
        // El total es la suma de sus componentes, y lo verifica la base al confirmar.
        // Es lo que hace que el numero se pueda abrir factor por factor y discutir.
        Caso c = conHistorial();
        var salida = transaccion.execute(t -> puntajeCU.recalcular(
                new EntradaPuntaje(c.usuario(), mediciones(), List.of(), INDICADORES),
                ComoElServicio.operador(c.ctx())));

        // Se verifica al escribir: un puntaje nuevo sin sus partes no entra. Se cierra el vigente (lo unico que se le
        // puede hacer, R-REP-02) y se escribe otro por 100 puntos mas, sin componentes.
        // El cierre usa greatest(now(), vigente_desde) y el nuevo arranca donde cierra el viejo: vigente_desde lo
        // escribio el caso de uso con el reloj de la JVM y now() es el de la base. Si la base va atrasada mas de lo
        // que separa las dos transacciones (~20 ms; paso con la VM de Docker Desktop), now() < vigente_desde y el
        // tstzrange de ex_puntaje_vigente se invierte antes de que R-REP-03 llegue a hablar (H6.S1.M6).
        assertThat(rechazaAlConfirmar(
                        """
                        WITH cerrado AS (
                            UPDATE transparencia.puntaje_reputacion
                               SET vigente_hasta = greatest(now(), vigente_desde)
                             WHERE id = ? RETURNING *)
                        INSERT INTO transparencia.puntaje_reputacion
                            (usuario_id, modelo_id, puntaje, nivel_confianza, indice_puntualidad,
                             tasa_incumplimiento, grupos_completados, grupos_abandonados,
                             incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
                             modelo_version, vigente_desde, calculado_en, proximo_recalculo_en)
                        SELECT usuario_id, modelo_id, puntaje + 100, nivel_confianza, indice_puntualidad,
                               tasa_incumplimiento, grupos_completados, grupos_abandonados,
                               incumplimientos_abiertos, antiguedad_meses, eventos_considerados,
                               modelo_version, vigente_hasta, vigente_hasta, vigente_hasta + interval '30 days'
                          FROM cerrado
                        """,
                        salida.puntajeId()))
                .contains("R-REP-03");
        // Antes (HUECO H-3) se podia borrar un componente y recortar la explicacion dejando el numero intacto. Desde
        // R9-08 el desglose es append-only: ni el dueño de la base lo toca.
        assertThat(rechazaAlConfirmar(
                        """
                        DELETE FROM transparencia.componente_score
                         WHERE puntaje_id = ? AND codigo_factor = 'MORA_ACUMULADA'
                        """,
                        salida.puntajeId()))
                .contains("R-AUD-01");
        // Y el total ya escrito no se toca: del vigente solo se cierra la vigencia (R-REP-02, R9-08).
        assertThat(rechazaAlConfirmar(
                        "UPDATE transparencia.puntaje_reputacion SET puntaje = 1.00 WHERE id = ?", salida.puntajeId()))
                .contains("R-REP-02");
    }

    @Test
    @DisplayName("rechaza por R-REP-02: cambiar el id de un modelo con puntajes calculados no reescribe su historia")
    void rechazaCambiarElIdDeUnModeloConHistoria() {
        // R9-12: las FK del esquema son ON UPDATE CASCADE (patron del generador). Cambiar el id de un modelo
        // arrastraria el modelo_id de los puntajes ya calculados, que es justo la historia que R-REP-02 protege: el
        // disparador lo rechaza. Ningun codigo cambia ids (son UUID inmutables); si alguna vez hiciera falta, es una
        // migracion consciente, no un UPDATE.
        Caso c = conHistorial();
        var salida = transaccion.execute(t -> puntajeCU.recalcular(
                new EntradaPuntaje(c.usuario(), mediciones(), List.of(), INDICADORES),
                ComoElServicio.operador(c.ctx())));

        assertThat(rechazaAlConfirmar(
                        """
                        UPDATE transparencia.modelo_scoring SET id = gen_random_uuid()
                         WHERE id = (SELECT modelo_id FROM transparencia.puntaje_reputacion WHERE id = ?)
                        """,
                        salida.puntajeId()))
                .contains("R-REP-02");
    }

    @Test
    @DisplayName("rechaza por R-REP-07")
    void rechazaRREP07() {
        // La etapa del puntaje se deriva de tramos sin solape dentro del modelo: si dos se
        // pisaran, el mismo puntaje caeria en dos etapas y el recalculo no sabria cual dar.
        // La base lo verifica al confirmar (ex_etapa_sin_solape es diferida).
        assertThat(rechazaAlConfirmar(
                        """
                        INSERT INTO transparencia.etapa (modelo_id, codigo, nombre, orden, desde, hasta)
                        VALUES (?, 'INTRUSA', 'Intrusa', 99, 540.00, 560.00)
                        """,
                        fixtura.modeloVigente()))
                .contains("ex_etapa_sin_solape");
        assertThat(contar(
                        "SELECT count(*)::int FROM transparencia.etapa WHERE codigo = 'INTRUSA' AND modelo_id = ?",
                        fixtura.modeloVigente()))
                .isZero();
    }
}
