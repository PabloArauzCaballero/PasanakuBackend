package bo.aportaya.kyc.aplicacion;

import bo.aportaya.kyc.infraestructura.IndicadoresDeKycRepositorio;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · NEGOCIO: KYC aprobados (paso 2 del embudo), por fecha de la decision.
 *
 * <p>H4.S3.M4 (inventario §4.7): se mudo de {@code IndicadoresDeIdentidad} con el mismo codigo, nombre y unidad. Lo
 * publica el trabajo comun de la plataforma ({@code PublicacionDeIndicadores}) por el outbox de kyc, que lo registra
 * en cuanto existe un {@link CalculadorDeIndicadores} en el contexto.
 */
@Component
public class IndicadoresDeKyc implements CalculadorDeIndicadores {

    private final IndicadoresDeKycRepositorio repositorio;

    public IndicadoresDeKyc(IndicadoresDeKycRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        long aprobados = repositorio.kycAprobados(
                dsl, periodo.rango().inicio(), periodo.rango().fin());
        return List.of(new Calculado(
                Indicador.publicar(
                        new Definicion("EMBUDO_KYC_APROBADO", Unidad.CONTEO, 0, false),
                        Medicion.conteo(aprobados),
                        null),
                "KYC aprobados"));
    }
}
