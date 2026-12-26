package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones;
import bo.aportaya.cumplimiento.aplicacion.PonerAlDiaOperacionesUif.Salida;
import bo.aportaya.cumplimiento.infraestructura.FormulariosDeOperacionesRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * R-UIF-23 · corregir una cotizacion vuelve a medir lo medido con ella. El umbral de cargas es 1.000 dolares en 3 dias; el dia 0
 * es el 2026-11-10. Valores sinteticos.
 */
class CotizacionCorregidaRepositorioTest extends EscenarioDeUmbrales {

    /** Lo que hace tarifas al autorizar la correccion: la vieja deja de regir y entra la nueva, juntas. */
    private static void corregir(String fecha, String bolivianosPorDolar) {
        dslFixtura.transaction(t -> {
            t.dsl()
                    .execute(
                            """
                            UPDATE catalogo.tipo_cambio SET reemplazado_en = now()
                             WHERE fecha = ?::date AND fuente = 'MANUAL' AND reemplazado_en IS NULL
                            """,
                            fecha);
            t.dsl()
                    .execute(
                            """
                            INSERT INTO catalogo.tipo_cambio
                                (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, fuente_url, cargado_en)
                            VALUES (gen_random_uuid(), 'USD', 'BOB', ?::date, ?::numeric, 'MANUAL', 'https://ejemplo.invalid/', now())
                            """,
                            fecha,
                            bolivianosPorDolar);
        });
    }

    private UUID cargar(String monto, String moneda, int dia) {
        UUID id = confirmar("RECARGA", monto, moneda, mediodia(dia));
        avisar(id);
        return id;
    }

    /** Las medidas viejas y nuevas de una operacion, de la primera correccion a la ultima. */
    private List<String> medidas(UUID id) {
        return dslFixtura
                .fetch(
                        """
                        SELECT usd_anterior || ' -> ' || usd_nuevo FROM cumplimiento.medicion_corregida_uif
                         WHERE transaccion_id = ? ORDER BY corregida_en
                        """,
                        id)
                .getValues(0, String.class);
    }

    /** Lo que da ahora el formulario de esa operacion, de la primera vez que se lo midio de nuevo a la ultima. */
    private List<String> deNuevo(UUID id) {
        return dslFixtura
                .fetch(
                        """
                        SELECT v.usd_medido || ' ' || v.alcanza FROM cumplimiento.formulario_medido_de_nuevo_uif v
                          JOIN cumplimiento.registro_operacion_relevante r ON r.id = v.registro_operacion_id
                         WHERE r.transaccion_id = ? ORDER BY v.medido_en
                        """,
                        id)
                .getValues(0, String.class);
    }

    private static String formulario(UUID id) {
        return dslFixtura
                .fetch(
                        """
                        SELECT concat_ws(' ', id, monto_equivalente_usd, tipo_cambio_aplicado, cotizacion_id, monto_acumulado_ventana)
                          FROM cumplimiento.registro_operacion_relevante WHERE transaccion_id = ?
                        """,
                        id)
                .getValues(0, String.class)
                .toString();
    }

    @Test
    @DisplayName(
            "media de mas: el formulario queda igual, se ve que ya no alcanza, y deja de cortar la cuenta de la persona")
    void deMas() {
        cotizacion("2026-11-10", "0.70");
        UUID inflada = cargar("700.00", "BOB", 0);
        assertThat(registradas("PCC-01")).containsExactly(inflada);
        String informado = formulario(inflada);

        corregir("2026-11-10", "7.00");
        assertThat(puestaAlDia().ejecutar()).isEqualTo(new Salida(1, 0, 0, 1, 0));

        assertThat(medidas(inflada)).containsExactly("1000.00 -> 100.00");
        assertThat(formulario(inflada)).isEqualTo(informado);
        assertThat(deNuevo(inflada)).containsExactly("100.00 false");
        // Sin eso, estas 900 arrancarian una cuenta nueva y nunca se veria que con las 100 de antes llega a mil.
        UUID siguiente = cargar("900.00", "USD", 1);
        assertThat(registradas("PCC-01")).containsExactly(inflada, siguiente);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName(
            "media de menos: al corregirla nace el formulario que faltaba, uno solo, y las dos medidas quedan a la vista")
    void deMenos() {
        cotizacion("2026-11-10", "70.00");
        UUID corta = cargar("7000.00", "BOB", 0);
        assertThat(registradas("PCC-01")).isEmpty();

        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();

        assertThat(registradas("PCC-01")).containsExactly(corta);
        assertThat(medidas(corta)).containsExactly("100.00 -> 1000.00");
        assertThat(deNuevo(corta)).isEmpty();
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("repetir no duplica nada: ni medidas, ni formularios, ni mediciones nuevas de los formularios")
    void repetir() {
        cotizacion("2026-11-10", "0.70");
        UUID inflada = cargar("700.00", "BOB", 0);
        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();
        assertThat(puestaAlDia().ejecutar().corregidas()).isZero();
        avisar(inflada);
        assertThat(medidas(inflada)).hasSize(1);
        assertThat(deNuevo(inflada)).hasSize(1);
        assertThat(registradas("PCC-01")).containsExactly(inflada);
    }

    @Test
    @DisplayName("dos corridas a la vez: cada operacion se corrige una vez y nace un solo formulario")
    void aLaVez() {
        cotizacion("2026-11-10", "70.00");
        UUID a = cargar("3500.00", "BOB", 0);
        UUID b = cargar("3500.00", "BOB", 0);
        corregir("2026-11-10", "7.00");
        var una = CompletableFuture.supplyAsync(() -> puestaAlDia().ejecutar());
        var otra = CompletableFuture.supplyAsync(() -> puestaAlDia().ejecutar());
        assertThat(una.join().corregidas() + otra.join().corregidas()).isEqualTo(2);
        assertThat(una.join().fallidas() + otra.join().fallidas()).isZero();
        assertThat(medidas(a)).hasSize(1);
        assertThat(medidas(b)).hasSize(1);
        assertThat(registradas("PCC-01")).containsExactly(b);
    }

    @Test
    @DisplayName("el formulario de una operacion en dolares que sumaba una mal medida tambien se mide de nuevo")
    void arrastraALosDemas() {
        cotizacion("2026-11-10", "0.70");
        cargar("693.00", "BOB", 0);
        UUID enDolares = cargar("10.00", "USD", 1);
        assertThat(registradas("PCC-01")).containsExactly(enDolares);

        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();
        assertThat(medidas(enDolares)).isEmpty();
        assertThat(deNuevo(enDolares)).containsExactly("109.00 false");
        UUID ultima = cargar("891.00", "USD", 2);
        assertThat(registradas("PCC-01")).containsExactly(enDolares, ultima);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName(
            "si con la corregida sigue alcanzando, cierra la ventana como antes; corregir dos veces guarda cada paso")
    void sigueAlcanzando() {
        cotizacion("2026-11-10", "0.70");
        UUID grande = cargar("7000.00", "BOB", 0);
        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();
        cargar("999.00", "USD", 1);
        assertThat(registradas("PCC-01")).containsExactly(grande);
        assertThat(faltantes()).isZero();

        corregir("2026-11-10", "8.00");
        puestaAlDia().ejecutar();
        assertThat(medidas(grande)).containsExactly("10000.00 -> 1000.00", "1000.00 -> 875.00");
        assertThat(deNuevo(grande)).containsExactly("1000.00 true", "875.00 false");
        assertThat(registradas("PCC-01")).hasSize(2);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("si mientras tanto llego la oficial, se vuelve a medir con la oficial")
    void conLaOficial() {
        cotizacion("2026-11-10", "0.70");
        UUID una = cargar("700.00", "BOB", 0);
        cotizacion("2026-11-10", "10.00", "BCB");
        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();
        assertThat(medidas(una)).containsExactly("1000.00 -> 70.00");
    }

    @Test
    @DisplayName("la oficial del dia llega despues de medir: la medida no depende de la hora en que se cargo")
    void llegaLaDelDia() {
        cotizacion("2026-11-09", "10.00", "BCB");
        UUID temprana = cargar("9000.00", "BOB", 0);
        assertThat(registradas("PCC-01")).isEmpty();
        cotizacion("2026-11-10", "9.00", "BCB");
        UUID tarde = confirmar("RETIRO", "4.50", "BOB", mediodia(0).plusHours(2));
        avisar(tarde);
        puestaAlDia().ejecutar();
        assertThat(medidas(temprana)).containsExactly("900.00 -> 1000.00");
        assertThat(registradas("PCC-01")).contains(temprana);
        assertThat(faltantes()).isZero();
        assertThat(puestaAlDia().ejecutar().corregidas()).isZero();
    }

    @Test
    @DisplayName("la oficial llega despues de una manual: rige y se vuelve a medir; si vale lo mismo, no se toca nada")
    void llegaLaOficial() {
        cotizacion("2026-11-10", "8.00");
        cotizacion("2026-11-12", "7.00");
        UUID una = cargar("700.00", "BOB", 0);
        UUID otra = cargar("700.00", "BOB", 2);
        cotizacion("2026-11-10", "7.00", "BCB");
        cotizacion("2026-11-12", "7.00", "BCB");
        assertThat(puestaAlDia().ejecutar().corregidas()).isEqualTo(1);
        assertThat(medidas(una)).containsExactly("87.50 -> 100.00");
        assertThat(medidas(otra)).isEmpty();
    }

    @Test
    @DisplayName("una cotizacion de un dia posterior a la operacion no la vuelve a medir")
    void laPosteriorNoCuenta() {
        cotizacion("2026-11-10", "7.00", "BCB");
        UUID una = cargar("700.00", "BOB", 0);
        cotizacion("2026-11-11", "14.00", "BCB");
        assertThat(puestaAlDia().ejecutar().corregidas()).isZero();
        assertThat(medidas(una)).isEmpty();
    }

    @Test
    @DisplayName("un ROG de una sola operacion tambien se mide de nuevo, y la operacion pasa a sumar en su ventana")
    void rogIndividual() {
        cotizacion("2026-11-10", "0.70");
        UUID una = confirmar("ENTREGA_DE_FONDO", "1400.00", "BOB", mediodia(0));
        avisar(una);
        assertThat(registradas("ROG-03")).containsExactly(una);
        corregir("2026-11-10", "7.00");
        puestaAlDia().ejecutar();
        assertThat(deNuevo(una)).containsExactly("200.00 false");
        assertThat(faltantes()).isZero();
    }

    @ParameterizedTest(name = "serie {0}")
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8})
    @DisplayName("series al azar con una cotizacion mal cargada: despues de corregirla no falta ningun formulario")
    void series(long semilla) {
        long[] estado = {semilla};
        // Una serie fija por semilla: la misma falla se puede repetir.
        IntUnaryOperator azar = tope -> {
            estado[0] = (estado[0] * 1_103_515_245L + 12_345L) & 0x7fffffffL;
            return (int) ((estado[0] >> 8) % tope);
        };
        String mal = List.of("0.70", "70.00", "7.90", "6.00").get(azar.applyAsInt(4));
        cotizacion("2026-11-10", "7.00");
        cotizacion("2026-11-13", mal);
        for (int i = 0; i < 30; i++) {
            boolean bob = azar.applyAsInt(3) > 0;
            int usd = 50 + azar.applyAsInt(700);
            String tipo = List.of("RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "ENTREGA_DE_FONDO")
                    .get(azar.applyAsInt(4));
            avisar(confirmar(
                    tipo,
                    (bob ? usd * 7 : usd) + ".00",
                    bob ? "BOB" : "USD",
                    mediodia(azar.applyAsInt(12)).plusMinutes(i)));
        }
        assertThat(faltantes()).isZero();
        corregir("2026-11-13", "7.00");
        var salida = puestaAlDia().ejecutar();
        assertThat(salida.fallidas()).isZero();
        assertThat(salida.corregidas()).isPositive();
        assertThat(faltantes()).isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.operacion_evaluada_uif
                         WHERE usuario_id = ? AND moneda = 'BOB' AND monto_equivalente_usd <> round(monto / 7, 2)
                        """,
                        usuario))
                .isZero();
    }

    @Test
    @DisplayName("el control muestra las dos medidas, deja rastro de quien miro, y las dos tablas no se editan")
    void aLaVista() {
        cotizacion("2026-11-10", "0.70");
        UUID una = cargar("700.00", "BOB", 0);
        corregir("2026-11-10", "7.00");
        UUID oficial = fixtura.usuario();
        var consulta = new ConsultarFormulariosDeOperaciones(
                new Datos(dsl),
                new FormulariosDeOperacionesRepositorio(),
                new MedicionCorregidaRepositorio(),
                Reloj.delSistema(),
                400,
                5);
        var ctx = ContextoSesion.de(
                oficial, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        var antes = transaccion.execute(t -> consulta.control(ctx, "127.0.0.1"));
        assertThat(antes.porVolverAMedir()).isEqualTo(1);
        puestaAlDia().ejecutar();
        var despues = transaccion.execute(t -> consulta.control(ctx, "127.0.0.1"));
        assertThat(despues.porVolverAMedir()).isZero();
        assertThat(despues.corregidas())
                .filteredOn(c -> c.transaccionId().equals(una))
                .singleElement()
                .satisfies(c -> {
                    assertThat(c.antesUsd()).isEqualByComparingTo("1000");
                    assertThat(c.ahoraUsd()).isEqualByComparingTo("100");
                });
        assertThat(despues.medidosDeNuevo())
                .filteredOn(m -> m.titularId().equals(usuario))
                .singleElement()
                .satisfies(m -> assertThat(m.alcanza()).isFalse());
        assertThat(contar(
                        "SELECT count(*)::int FROM comun.registro_acceso_datos WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?",
                        oficial,
                        usuario))
                .isEqualTo(1);
        for (String borrado : List.of(
                "DELETE FROM cumplimiento.medicion_corregida_uif",
                "DELETE FROM cumplimiento.formulario_medido_de_nuevo_uif")) {
            assertThatThrownBy(() -> dslFixtura.execute(borrado)).hasMessageContaining("append-only");
        }
        for (String cambio : List.of(
                "UPDATE cumplimiento.medicion_corregida_uif SET usd_nuevo = 0",
                "UPDATE cumplimiento.formulario_medido_de_nuevo_uif SET alcanza = true")) {
            assertThatThrownBy(() -> transaccion.execute(t -> new Datos(dsl).conContexto(ctx, d -> d.execute(cambio))))
                    .hasMessageContaining("permission denied");
        }
        // La persona no puede enterarse de nada de esto: para ella las tablas estan vacias.
        var titular = ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        assertThat(transaccion
                        .execute(t -> new Datos(dsl)
                                .conContexto(
                                        titular,
                                        d -> d.fetchCount(
                                                org.jooq.impl.DSL.table("cumplimiento.medicion_corregida_uif"))))
                        .intValue())
                .isZero();
    }
}
