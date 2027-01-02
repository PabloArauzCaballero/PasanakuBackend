package bo.aportaya.grupos.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.PoliticaDelGrupo;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.EntradaPostulacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-68 · lo que la ruta arma para el motor: el valor neutro no es una afinidad medida. */
class MapeoDePostulacionTest {

    @Test
    @DisplayName("con historial de reputacion o sin el, las afinidades van marcadas como sin medir")
    void lasAfinidadesVanSinMedir() {
        var consultas = mock(Consultas.class);
        var afuera = mock(HechosDeOtrosServicios.class);
        when(consultas.politicaDelGrupo(any(), any()))
                .thenReturn(Optional.of(new PoliticaDelGrupo("ESTANDAR", 60, new BigDecimal("0.66"), 2)));
        when(afuera.restriccion(any())).thenReturn(new HechosDeOtrosServicios.Restriccion(false, BigDecimal.ZERO));
        when(afuera.nivelDeKycSiResponde(any())).thenReturn(Optional.empty());
        var ctx = ContextoSesion.de(
                UUID.randomUUID(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));

        for (boolean conHistorial : new boolean[] {false, true}) {
            when(afuera.reputacion(any()))
                    .thenReturn(new HechosDeOtrosServicios.Reputacion(conHistorial, new BigDecimal("87")));

            var entrada = MapeoDePostulacion.entrada(
                    UUID.randomUUID(), new EntradaPostulacion(1), consultas, afuera, new BigDecimal("0.50"), ctx);

            assertThat(entrada.afinidadesSinMedir()).isTrue();
        }
    }
}
