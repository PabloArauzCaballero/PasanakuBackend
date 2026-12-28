package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.IndicadoresDeReclamos;
import bo.aportaya.cumplimiento.infraestructura.IndicadoresDeReclamosRepositorio;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · reclamos. Datos sinteticos, en años futuros propios. */
class CUIndicadoresDeReclamosTest extends BaseDeIndicadoresDeCumplimiento {

    private final IndicadoresDeReclamos calculador = new IndicadoresDeReclamos(new IndicadoresDeReclamosRepositorio());

    private void reclamo(UUID usuario, String ingreso, String plazo, String respuesta) {
        UUID punto = gobiernoFixtura.puntoDeReclamo(corto("PR"), "APP", true);
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.reclamo_cliente
                    (id, codigo, usuario_id, punto_reclamo_id, categoria, producto, descripcion, canal_ingreso, estado,
                     fecha_ingreso, dias_habiles_plazo, plazo_respuesta, fecha_respuesta, conservar_hasta)
                VALUES (gen_random_uuid(), ?, ?, ?, 'SERVICIO', 'PASANAKU', 'Reclamo de prueba', 'APP', ?,
                        ?::timestamptz, 5, ?::timestamptz, ?::timestamptz, (?::timestamptz + interval '11 years')::date)
                """,
                corto("R"),
                usuario,
                punto,
                respuesta == null ? "INGRESADO" : "CERRADO",
                ingreso,
                plazo,
                respuesta,
                ingreso);
    }

    @Test
    @DisplayName("ingresados, sin responder, en plazo y dias de respuesta coinciden con la consulta directa")
    void losCuatro() {
        var antes = valor(calcular(calculador, "2175-01"), "RECLAMOS_ABIERTOS");
        UUID repetida = fixtura.usuario();
        // En plazo (2 dias), tarde (8 dias), sin responder con plazo vencido, y uno respondido despues del cierre.
        reclamo(repetida, "2175-01-05T10:00:00-04:00", "2175-01-10T10:00:00-04:00", "2175-01-07T10:00:00-04:00");
        reclamo(repetida, "2175-01-05T10:00:00-04:00", "2175-01-10T10:00:00-04:00", "2175-01-13T10:00:00-04:00");
        reclamo(fixtura.usuario(), "2175-01-06T10:00:00-04:00", "2175-01-11T10:00:00-04:00", null);
        reclamo(
                fixtura.usuario(),
                "2175-01-30T10:00:00-04:00",
                "2175-02-05T10:00:00-04:00",
                "2175-02-02T10:00:00-04:00");

        var c = calcular(calculador, "2175-01");

        assertThat(valor(c, "RECLAMOS_INGRESADOS"))
                .isEqualByComparingTo("4")
                .isEqualByComparingTo(
                        directo(
                                """
                SELECT count(*)::numeric FROM cumplimiento.reclamo_cliente WHERE fecha_ingreso >=
                '2175-01-01T00:00:00-04:00' AND fecha_ingreso < '2175-02-01T00:00:00-04:00'"""));
        assertThat(valor(c, "RECLAMOS_ABIERTOS").subtract(antes)).isEqualByComparingTo("2");
        assertThat(valor(c, "RECLAMOS_ABIERTOS"))
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT count(*)::numeric FROM cumplimiento.reclamo_cliente
                         WHERE fecha_ingreso < '2175-02-01T00:00:00-04:00'
                           AND (fecha_respuesta IS NULL OR fecha_respuesta >= '2175-02-01T00:00:00-04:00')
                        """));
        var plazo = de(c, "RECLAMOS_EN_PLAZO");
        assertThat(plazo.indicador().denominador()).isEqualByComparingTo("3");
        assertThat(plazo.indicador().valor())
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT round(100.0 * sum((fecha_respuesta IS NOT NULL AND fecha_respuesta <= plazo_respuesta)::int)
                                     / count(*), 2)
                          FROM cumplimiento.reclamo_cliente
                         WHERE plazo_respuesta >= '2175-01-01T00:00:00-04:00'
                           AND plazo_respuesta < '2175-02-01T00:00:00-04:00'
                        """));
        // Dos personas: una con alguno fuera de plazo y la otra tambien. El grupo «todo en plazo» esta vacio.
        assertThat(plazo.personas().total()).isZero();
        var tiempo = de(c, "TIEMPO_RESPUESTA_RECLAMO");
        assertThat(tiempo.indicador().valor())
                .isEqualByComparingTo("5")
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT round(avg(fecha_respuesta::date - fecha_ingreso::date), 2)
                          FROM cumplimiento.reclamo_cliente
                         WHERE fecha_respuesta >= '2175-01-01T00:00:00-04:00'
                           AND fecha_respuesta < '2175-02-01T00:00:00-04:00'
                        """));
        assertThat(tiempo.personas().total()).isEqualTo(1);
    }

    @Test
    @DisplayName("sin reclamos en el periodo: ingresados, en plazo y dias no tienen valor")
    void vacio() {
        var c = calcular(calculador, "1980-01");

        for (String codigo : new String[] {"RECLAMOS_INGRESADOS", "RECLAMOS_EN_PLAZO", "TIEMPO_RESPUESTA_RECLAMO"}) {
            assertThat(de(c, codigo).indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);
        }
        assertThat(valor(c, "RECLAMOS_ABIERTOS")).isEqualByComparingTo("0");
    }
}
