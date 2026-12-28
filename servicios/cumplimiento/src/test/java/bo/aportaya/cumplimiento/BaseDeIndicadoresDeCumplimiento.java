package bo.aportaya.cumplimiento;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Lo que comparten las pruebas de los tableros de cumplimiento. El contenedor se comparte y lo que esta «al cierre»
 * arrastra lo anterior: se escribe en años futuros propios y se compara contra una consulta directa, con la del dueño.
 */
abstract class BaseDeIndicadoresDeCumplimiento extends BaseDeCumplimiento {

    protected List<Calculado> calcular(CalculadorDeIndicadores calculador, String periodo) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(
                t -> new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    protected static Calculado de(List<Calculado> calculados, String codigo) {
        return calculados.stream()
                .filter(c -> c.indicador().codigo().equals(codigo))
                .findFirst()
                .orElseThrow();
    }

    protected static BigDecimal valor(List<Calculado> calculados, String codigo) {
        return de(calculados, codigo).indicador().valor();
    }

    /** La consulta directa, escrita aparte de la del repositorio. */
    protected BigDecimal directo(String sql, Object... valores) {
        return dslFixtura.fetchSingle(sql, valores).get(0, BigDecimal.class);
    }

    protected static String corto(String prefijo) {
        String codigo = prefijo + SufijoUnico.nuevo().replace("-", "");
        return codigo.substring(0, Math.min(14, codigo.length()));
    }
}
