package bo.aportaya.conversaciones.web;

import bo.aportaya.conversaciones.web.generado.ConversacionesApi;
import org.springframework.web.bind.annotation.RestController;

/**
 * El unico controlador de conversaciones: hereda las rutas de cada lote de la Ola 3 (ADR-070). Lo congela la
 * orquestadora; ningun lote lo edita. Las rutas de cada caso de uso viven en su {@code Rutas*} y reciben sus
 * dependencias por setter, asi este archivo no crece ni se vuelve un punto de conflicto entre lotes.
 */
@RestController
public class ConversacionesController extends RutasDeTiempoReal implements ConversacionesApi {}
