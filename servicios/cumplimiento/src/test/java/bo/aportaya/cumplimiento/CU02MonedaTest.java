package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.EntradaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.SalidaDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia.TopeNuevo;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep.EntradaDeclaracion;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-02 · la moneda de los limites que desbloquea la elevacion (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>La moneda de cada tope es la de {@code catalogo.limite_operativo_billetera.moneda}. El escenario carga dos topes
 * SINTETICOS del mismo nivel, uno en USD y otro en BOB (ventanas SEMANA y ANIO, que la semilla no usa): una moneda
 * fija en el codigo, cualquiera sea, falla en alguno de los dos.
 */
class CU02MonedaTest extends BaseDeCumplimiento {

    private UUID topeEnUsd;
    private UUID topeEnBob;

    @BeforeEach
    void topeSintetico() {
        topeEnUsd = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO catalogo.limite_operativo_billetera
                    (id, concepto, nivel_debida_diligencia, ventana, monto_maximo, moneda,
                     base_normativa, vigente_desde, activo)
                VALUES (?, 'APORTE', 'ESTANDAR', 'SEMANA', 700.00, 'USD',
                        'SINTETICO — prueba EJEC-7b, no es un tope real', current_date - 1, true)
                """,
                topeEnUsd);
        topeEnBob = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO catalogo.limite_operativo_billetera
                    (id, concepto, nivel_debida_diligencia, ventana, monto_maximo, moneda,
                     base_normativa, vigente_desde, activo)
                VALUES (?, 'APORTE', 'ESTANDAR', 'ANIO', 9000.00, 'BOB',
                        'SINTETICO — prueba EJEC-7b, no es un tope real', current_date - 1, true)
                """,
                topeEnBob);
    }

    @AfterEach
    void quitarTope() {
        dslFixtura.execute("DELETE FROM catalogo.limite_operativo_billetera WHERE id IN (?, ?)", topeEnUsd, topeEnBob);
    }

    @Test
    @DisplayName(
            "Dado un nivel ESTANDAR con un tope en USD y otro en BOB en el catálogo · Cuando se eleva la diligencia a ESTANDAR · Entonces cada límite nuevo viaja con la moneda de su tope en el catálogo")
    void cadaTopeConSuMoneda() {
        ContextoSesion ctx = contexto();
        transaccion.execute(e -> pepCU.ejecutar(EntradaDeclaracion.noPep(ctx.usuarioId()), ctx));

        SalidaDiligencia salida = transaccion.execute(e -> diligenciaCU.ejecutar(
                new EntradaDiligencia(
                        ClaveIdempotencia.deHecho("diligencia", UUID.randomUUID()),
                        ctx.usuarioId(),
                        "ESTANDAR",
                        List.of("CEDULA", "DOMICILIO"),
                        fixtura.usuario(),
                        Optional.empty()),
                ctx));

        assertThat(salida.limitesNuevos())
                .filteredOn(t -> "APORTE".equals(t.concepto()) && "SEMANA".equals(t.ventana()))
                .singleElement()
                .satisfies(t -> {
                    assertThat(t.monto()).isEqualTo("700.00");
                    assertThat(t.moneda()).isEqualTo("USD");
                });
        assertThat(salida.limitesNuevos())
                .filteredOn(t -> "APORTE".equals(t.concepto()) && "ANIO".equals(t.ventana()))
                .extracting(TopeNuevo::moneda)
                .containsExactly("BOB");
    }
}
