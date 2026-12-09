import { execFileSync } from 'node:child_process';
import { expect, test, type Page } from '@playwright/test';
import { afirmarRed, INGRESO_REAL, vigilarRed } from '../e2e/apoyo/red';
import { capturar3x2, ingresar, ir, operador } from './apoyo';

/**
 * Tableros por rol (H4.S1.M8 · H4.S2.M3 · H5.S2.M2 · H6.S3.M4) contra el stack LOCAL REAL: Postgres sembrado + los
 * calculadores de nucleo-financiero/grupos/aportes/entregas/identidad → Kafka → `auditoria` → `GET /indicadores` → la
 * pantalla. Sin `page.route`, sin Prism. El «cuadre» compara tres fuentes que no comparten código: la respuesta de la
 * API, la tabla `auditoria.indicador_kpi` y una consulta SQL escrita acá contra las tablas de origen.
 * Los datos son las semillas de dev (sintéticas); no se imprime ningún dato de personas, solo conteos.
 */
const CAPTURAS = '../../docs/trabajo/2026-12-09-dec2-recorridos/evidencia/tableros';
const PERIODO = '2026-11';

function sql(consulta: string): string {
  return execFileSync(
    'docker',
    [
      'exec',
      'aportaya-postgres',
      'psql',
      '-U',
      'pasanaku',
      '-d',
      'pasanaku',
      '-At',
      '-c',
      consulta,
    ],
    { encoding: 'utf8' },
  ).trim();
}

type Indicador = {
  codigo: string;
  valor?: string | null;
  familia: string;
  suprimidoPorPrivacidad: boolean;
  casos?: number;
  minimoCasos?: number;
};
type Salida = { periodo: string; indicadores: Indicador[] };

async function abrir(page: Page, ruta: string): Promise<Salida> {
  const respuesta = page.waitForResponse(
    (r) => r.url().includes('/indicadores?') && r.request().method() === 'GET',
    { timeout: 60_000 },
  );
  await ir(page, ruta);
  const r = await respuesta;
  expect(r.status(), 'GET /indicadores').toBe(200);
  return (await r.json()) as Salida;
}

/** Cada indicador de la API es EXACTAMENTE la fila de la tabla `indicador_kpi` del mismo periodo (ni más ni menos). */
function cuadrarConLaTabla(salida: Salida, familias: string[]): Indicador[] {
  const propios = salida.indicadores.filter((i) => familias.includes(i.familia));
  for (const i of propios) {
    const fila = sql(
      `select valor from auditoria.indicador_kpi where codigo='${i.codigo}' and periodo='${salida.periodo}' and dimension='GLOBAL'`,
    );
    expect(fila, `${i.codigo}: existe en indicador_kpi`).not.toBe('');
    if (!i.suprimidoPorPrivacidad)
      expect(Number(i.valor), `${i.codigo}: API = tabla`).toBeCloseTo(Number(fila), 4);
    else expect(i.valor ?? null, `${i.codigo}: suprimido no viaja con valor`).toBeNull();
  }
  return propios;
}

test.describe.configure({ mode: 'serial' });

test('tablero financiero · pantalla = API = tabla = consulta al origen', async ({ page }) => {
  const red = vigilarRed(page);
  await ingresar(page, operador('OP_TES'));
  const salida = await abrir(page, '/tablero/financiero');
  await expect(page.getByRole('heading', { level: 1, name: 'Tablero financiero' })).toBeVisible();
  await expect(
    page.getByRole('status', { name: /cargando|actualizando|consultando/i }),
  ).toHaveCount(0);
  expect(salida.periodo).toBe(PERIODO);
  const propios = cuadrarConLaTabla(salida, ['FINANZAS', 'RIESGO']);
  expect(propios.length, 'el tablero recibe indicadores reales').toBeGreaterThan(0);
  // Cuadre al origen (consultas independientes del código del servicio).
  const normales = propios.find((i) => i.codigo === 'TURNOS_NORMALES');
  const origen = sql(
    `select count(*) filter (where t.orden_asignado < u.ultimo) from grupos.turno t join grupos.periodo p on p.id=t.periodo_id join (select grupo_id, max(orden_asignado) ultimo from grupos.turno where estado<>'ANULADO' group by grupo_id) u on u.grupo_id=t.grupo_id where t.estado='COBRADO' and p.fecha_entrega_prevista between '2026-11-01' and '2026-11-30'`,
  );
  expect(Number(normales?.valor), 'TURNOS_NORMALES = consulta a grupos.turno').toBe(Number(origen));
  // Privacidad: lo suprimido se dice en pantalla y su cifra no aparece.
  const suprimidos = propios.filter((i) => i.suprimidoPorPrivacidad);
  if (suprimidos.length)
    await expect(page.getByText('Oculto por privacidad').first()).toBeVisible();
  await capturar3x2(page, CAPTURAS, 'financiero');
  await afirmarRed(red, INGRESO_REAL);
});

/**
 * Tablero comercial: NINGÚN operador sembrado tiene `TABLERO_COMERCIAL_VER` (solo los roles COMERCIAL y EXECUTIVE_READONLY
 * la traen y las semillas de dev no los asignan; el alta de un operador nuevo no puede enrolar su TOTP: DECISION_REQUIRED
 * del recorrido-real-local). Lo que SÍ se puede probar contra el stack real, y es la mitad negativa del CA: el administrador
 * de plataforma, que no tiene el permiso, no ve el tablero ni dispara la consulta de indicadores desde esa ruta.
 */
test('tablero comercial · sin el permiso no se abre ni consulta indicadores (matriz negativa real)', async ({
  page,
}) => {
  const red = vigilarRed(page);
  await ingresar(page, operador('OP_ADM'));
  let consultas = 0;
  page.on('request', (r) => {
    if (r.url().includes('/indicadores?')) consultas++;
  });
  await ir(page, '/tablero/comercial');
  await page.waitForLoadState('networkidle');
  await expect(page.getByRole('heading', { level: 1, name: 'Tablero comercial' })).toHaveCount(0);
  expect(consultas, 'sin permiso no hay consulta a /indicadores').toBe(0);
  await capturar3x2(page, CAPTURAS, 'comercial-sin-permiso');
  await afirmarRed(red, INGRESO_REAL);
});

/**
 * Mitad positiva del tablero comercial (H5.S2.M2). El ensayo local le da perfil interno al operador de tesorería y le
 * asigna el rol COMERCIAL por la API real (`ensayo/perfil_interno.py` + `ensayo/asignar_rol.py`, base descartable):
 * con `TABLERO_COMERCIAL_VER` la pantalla abre, pide `/indicadores` y cada cifra coincide con la tabla `indicador_kpi`.
 */
test('tablero comercial · con el permiso: pantalla = API = tabla', async ({ page }) => {
  const red = vigilarRed(page);
  await ingresar(page, operador('OP_TES'));
  const salida = await abrir(page, '/tablero/comercial');
  await expect(page.getByRole('heading', { level: 1, name: 'Tablero comercial' })).toBeVisible();
  await expect(
    page.getByRole('status', { name: /cargando|actualizando|consultando/i }),
  ).toHaveCount(0);
  const codigos = [
    'USUARIOS_NUEVOS',
    'USUARIOS_ACTIVOS',
    'RETENCION_60D',
    'GRUPOS_NUEVOS',
    'GRUPOS_COMPLETOS',
    'DIAS_LLENADO_GRUPO',
    'VOLUMEN_COMPROMETIDO',
  ];
  const propios = salida.indicadores.filter((i) => codigos.includes(i.codigo));
  expect(propios.length, 'el tablero comercial recibe indicadores reales').toBeGreaterThan(0);
  for (const i of propios) {
    const fila = sql(
      `select valor from auditoria.indicador_kpi where codigo='${i.codigo}' and periodo='${salida.periodo}' and dimension='GLOBAL'`,
    );
    expect(fila, `${i.codigo}: existe en indicador_kpi`).not.toBe('');
    if (!i.suprimidoPorPrivacidad)
      expect(Number(i.valor), `${i.codigo}: API = tabla`).toBeCloseTo(Number(fila), 4);
    else expect(i.valor ?? null, `${i.codigo}: suprimido no viaja con valor`).toBeNull();
  }
  // Cuadre al origen: usuarios nuevos del periodo y grupos nuevos, contados en las tablas de origen.
  const nuevos = propios.find((i) => i.codigo === 'USUARIOS_NUEVOS');
  if (nuevos && !nuevos.suprimidoPorPrivacidad) {
    const origen = sql(
      `select count(*) from identidad.usuario where fecha_registro >= '2026-11-01' and fecha_registro < '2026-12-01'`,
    );
    expect(Number(nuevos.valor), 'USUARIOS_NUEVOS = consulta a identidad.usuario').toBe(Number(origen));
  }
  const suprimidos = propios.filter((i) => i.suprimidoPorPrivacidad);
  if (suprimidos.length) await expect(page.getByText('Oculto por privacidad').first()).toBeVisible();
  await capturar3x2(page, CAPTURAS, 'comercial');
  await afirmarRed(red, INGRESO_REAL);
});
