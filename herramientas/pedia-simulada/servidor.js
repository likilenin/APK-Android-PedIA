// PedIA simulada para probar PedIA Móvil en el emulador sin tocar la PedIA real.
// Imita las rutas de la API de PedIA que usa la app, una impresora ESC/POS (puerto 9100)
// y una carpeta de actualizaciones (/actualizaciones/version.json + pedia-movil.apk).
const http = require('http');
const net = require('net');
const fs = require('fs');
const path = require('path');

// Varias PedIA simuladas a la vez (para probar la elección de local): PUERTO=4101 LOCAL='Otro local' node servidor.js
const PUERTO = Number(process.env.PUERTO) || 4100; // distinto de 4000 para no chocar con la PedIA real
const NOMBRE_LOCAL = process.env.LOCAL || 'Burger Pryto';
const CARPETA = __dirname;
const log = (...a) => console.log(new Date().toISOString().slice(11, 19), ...a);

const categorias = [
  { id: 5, nombre: 'Menús', orden: -1, activo: 1 },
  { id: 1, nombre: 'Hamburguesas', orden: 0, activo: 1 },
  { id: 2, nombre: 'Pizzas', orden: 1, activo: 1 },
  { id: 3, nombre: 'Bebidas', orden: 2, activo: 1 },
  { id: 4, nombre: 'Postres', orden: 3, activo: 1 },
  { id: 9, nombre: 'Pedidos por teléfono (no tocar)', orden: 999, activo: 1 },
];
let pid = 1;
const P = (categoria_id, nombre, precio, extra = {}) => ({
  id: pid++, categoria_id, nombre, precio, descripcion: null, foto_path: null, disponible: 1, orden: 0, opciones: [], ...extra,
});
const productos = [
  P(1, 'Hamburguesa clásica', 950, { descripcion: 'Ternera, lechuga, tomate y salsa de la casa', opciones: ['sin queso', 'sin cebolla', 'sin pepinillo', 'poco hecha'], ingredientes: ['Ternera', 'Lechuga', 'Tomate', 'Salsa de la casa', 'Queso'], alergenos: ['gluten', 'huevo', 'lacteos', 'sesamo'], alergenos_revisados: 1 }),
  P(1, 'Hamburguesa doble con bacon', 1290, { opciones: ['poco hecha', 'bien hecha'], ingredientes: ['Carne', 'Bacon', 'Queso'] }),
  P(1, 'Hamburguesa vegetal', 1050, { canal_kiosco: 0 }), // solo en la carta del local
  P(2, 'Pizza margarita', 1100, {
    ingredientes: ['Tomate', 'Mozzarella'], alergenos: ['gluten', 'lacteos'],
    extras_disponibles: [{ texto: 'Extra de mozzarella', suplemento: 120 }, { texto: 'Bacón', suplemento: 140 }],
    titulos_pasos: { extras: 'Pon extra', orden: ['extras', 'ingredientes', 'opciones'] }, // el paso de extras va primero y con otro nombre
  }),
  P(2, 'Pizza barbacoa', 1350, { opciones: ['sin cebolla', 'extra de queso'] }),
  P(2, 'Pizza cuatro quesos', 1300, { disponible: 0 }),
  P(3, 'Coca-Cola', 250),
  P(3, 'Agua', 150),
  P(3, 'Cerveza', 300),
  P(4, 'Tarta de queso', 550),
  P(4, 'Helado', 400),
  P(4, 'Menú Infantil', 700, { canal_barra: 0, ingredientes: ['Nuggets', 'Patatas'] }), // solo en la carta del kiosko
  P(9, 'Pedido telefónico (automático)', 0, { disponible: 0 }),
  P(5, 'Menú Hamburguesa', 900, {
    descripcion: 'Hamburguesa, patatas y bebida',
    grupos: [
      { id: 4, nombre: 'Tamaño', obligatorio: true, max_selecciones: 1, opciones: [
        { id: 41, texto: 'Normal', suplemento: 0, producto_id: null, agotada: false },
        { id: 42, texto: 'Grande', suplemento: 150, producto_id: null, agotada: false },
      ] },
      // Paso condicionado: solo sale si en «Tamaño» se elige «Grande».
      { id: 5, nombre: 'Salsa de la grande', obligatorio: true, max_selecciones: 1, solo_si: { grupo: 'Tamaño', opcion: 'Grande' }, opciones: [
        { id: 51, texto: 'Salsa brava', suplemento: 0, producto_id: null, agotada: false },
        { id: 52, texto: 'Salsa rosa', suplemento: 0, producto_id: null, agotada: false },
      ] },
      { id: 1, nombre: 'Hamburguesa', obligatorio: true, max_selecciones: 1, opciones: [
        { id: 11, texto: 'Hamburguesa clásica', suplemento: 0, producto_id: null, agotada: false },
        { id: 12, texto: 'Doble carne', suplemento: 200, producto_id: 2, agotada: false },
        { id: 13, texto: 'Pollo crispy', suplemento: 0, producto_id: null, agotada: true },
      ] },
      { id: 2, nombre: 'Bebida', obligatorio: true, max_selecciones: 1, opciones: [
        { id: 21, texto: 'Coca-Cola', suplemento: 0, producto_id: 7, agotada: false },
        { id: 22, texto: 'Agua', suplemento: 0, producto_id: 8, agotada: false },
        { id: 23, texto: 'Cerveza', suplemento: 50, producto_id: 9, agotada: false },
      ] },
      { id: 3, nombre: 'Extras', obligatorio: false, max_selecciones: 2, opciones: [
        { id: 31, texto: 'Bacon', suplemento: 100, producto_id: null, agotada: false },
        { id: 32, texto: 'Queso extra', suplemento: 50, producto_id: null, agotada: false },
      ] },
    ],
  }),
];
// Regalo de la oferta de pizzas: se elige el refresco (pasos). No está en ninguna carta y PedIA lo pone a 0 €.
const PASOS_REGALO = [{ id: 90, nombre: 'Elige tu refresco', obligatorio: true, max_selecciones: 1, opciones: [
  { id: 901, texto: 'Coca-Cola', agotada: false }, { id: 902, texto: 'Fanta', agotada: true }, { id: 903, texto: 'Agua', agotada: false },
] }];
productos.push(P(3, 'Refresco de regalo', 0, { canal_kiosco: 0, canal_barra: 0, grupos: PASOS_REGALO }));
const ID_REGALO = productos[productos.length - 1].id;
for (const p of productos) if (!p.grupos) p.grupos = [];

// CARTA_REAL=<carpeta>: usa una carta copiada de una PedIA de verdad (cat-barra.json y prod-barra.json, sacados con
//   GET /api/categorias y /api/productos): así se prueba el carrusel con productos reales sin mandar pedidos a esa PedIA.
if (process.env.CARTA_REAL) {
  const leer = (f) => JSON.parse(fs.readFileSync(path.join(process.env.CARTA_REAL, f), 'utf8'));
  categorias.length = 0;
  categorias.push(...leer('cat-barra.json'));
  productos.length = 0;
  productos.push(...leer('prod-barra.json'));
  for (const p of productos) if (!p.grupos) p.grupos = [];
}

// Bajas temporales (PedIA: dar de baja un producto o una familia para hoy). Se cambian con
//   curl "http://localhost:4100/simular-baja?producto=4&baja=1"   o   ?familia=2&baja=1   (baja=0 para volver a darlo de alta)
const bajasProductos = new Set();
const bajasFamilias = new Set();
const deBaja = (p) => bajasProductos.has(p.id) || bajasFamilias.has(p.categoria_id);
const vistaProducto = (p) => (deBaja(p) ? { ...p, de_baja: 1, disponible: 0 } : { ...p, de_baja: 0 });

// Salvapantallas del kiosko (GET /api/canales/kiosco/carta → salvapantallas). SIN_SALVAPANTALLAS=1 para una PedIA sin él;
// SALVA_ESPERA=15 para que empiece antes al probar.
const salvapantallas = {
  activo: true,
  espera_segundos: Number(process.env.SALVA_ESPERA) || 45,
  segundos_por_imagen: 5,
  transicion: process.env.SALVA_TRANSICION || 'fundido',
  incluir_ofertas: true,
  diapositivas: [
    { id: 1, imagen_path: '/uploads/salvapantallas/1.png', titulo: 'Pizzas recién hechas', texto: 'Del horno a tu mesa en 10 minutos', orden: 1, desde: null, hasta: null, segundos: null },
    { id: 2, imagen_path: '/uploads/salvapantallas/logo.png', titulo: null, texto: null, orden: 2, desde: null, hasta: null, segundos: 4 },
    { id: 3, imagen_path: '/uploads/salvapantallas/2.png', titulo: 'Menú infantil', texto: 'Con juguete de regalo', orden: 3, desde: null, hasta: null, segundos: null },
    { id: 4, imagen_path: '/uploads/salvapantallas/3.png', titulo: 'Caducada', texto: 'No debe salir', orden: 4, desde: '2020-01-01', hasta: '2020-01-31', segundos: null },
  ],
};

// Ofertas del kiosko (GET /api/canales/kiosco/carta → ofertas). SIN_OFERTAS=1 para una PedIA sin ofertas.
const ofertas = process.env.SIN_OFERTAS ? [] : [
  { id: 1, nombre: 'Cortapizzas de regalo', texto: 'Por pedidos de 25 € o más, te llevas un cortapizzas.', foto_path: null, desde: null, hasta: null,
    condicion: { tipo: 'importe', importe_minimo: 2500 }, regalo: { nombre: 'Cortapizzas', cantidad: 1, producto_id: null, pasos: [] } },
  { id: 2, nombre: '2 pizzas = refresco gratis', texto: 'Por cada 2 pizzas, un refresco de regalo.', foto_path: null, desde: '2020-01-01', hasta: null,
    condicion: { tipo: 'cantidad', cantidad: 2, familias: [{ id: 2, nombre: 'Pizzas' }], opcion: null, repetir: true },
    regalo: { nombre: 'Refresco', cantidad: 1, producto_id: ID_REGALO, pasos: PASOS_REGALO } },
];
const config = [
  { clave: 'local_nombre', valor: NOMBRE_LOCAL, cifrado: false },
  // Mesas por zonas, como PedIA: T1..T4 (terraza), S1..S6 (salón) y B1..B3 (barra). mesas_cantidad es la suma.
  { clave: 'mesas_terraza', valor: '4', cifrado: false },
  { clave: 'mesas_salon', valor: '6', cifrado: false },
  { clave: 'mesas_barra', valor: '3', cifrado: false },
  { clave: 'mesas_cantidad', valor: '13', cifrado: false },
  { clave: 'iva_porcentaje', valor: '10', cifrado: false },
];

// Camareros del local (Ajustes > Personal en PedIA). SIN_CAMAREROS=1 simula una PedIA sin lista (o sin esa función).
const camareros = process.env.SIN_CAMAREROS ? [] : [
  { id: 1, nombre: 'Ana', activo: true },
  { id: 2, nombre: 'Luis', activo: true },
  { id: 3, nombre: 'Marta', activo: true },
];
let codigoVivo = null;
const dispositivos = [];
const fallos = { n: 0, hasta: 0 };
if (process.env.EMPAREJADO) { codigoVivo = { codigo: process.env.CODIGO || '12345678', caduca: Date.now() + 10 * 60000 }; }
const nombreCamarero = (id) => (camareros.find((x) => x.id === id) || {}).nombre || null;
const camareroValido = (valor) => {
  if (valor === undefined || valor === null || valor === '') return null;
  const c = camareros.find((x) => x.id === Number(valor));
  if (!c) throw Object.assign(new Error('Ese camarero no existe'), { status: 404 });
  return c.id;
};
let pedidos = [];
let siguientePedido = 1;
let siguienteItem = 1;
const ahoraUtc = () => new Date().toISOString().slice(0, 19).replace('T', ' ');
const completar = (p) => {
  p.total = p.items.reduce((s, i) => s + i.cantidad * i.precio_unitario, 0);
  p.camarero_id = p.camarero_id ?? null;
  p.camarero_nombre = nombreCamarero(p.camarero_id);
  return p;
};
const linea = (it) => {
  const prod = productos.find((x) => x.id === it.producto_id);
  if (!prod) throw Object.assign(new Error(`producto ${it.producto_id} no existe`), { status: 400 });
  if (deBaja(prod)) throw Object.assign(new Error(`«${prod.nombre}» no está disponible hoy`), { status: 409, codigo: 'PRODUCTO_DE_BAJA' });
  if (!prod.disponible) throw Object.assign(new Error(`producto "${prod.nombre}" no está disponible`), { status: 409 });
  const elegidas = prod.grupos.flatMap((g) => g.opciones).filter((o) => (it.selecciones || []).includes(o.id));
  const faltan = prod.grupos.filter((g) => g.obligatorio && !g.opciones.some((o) => elegidas.includes(o)));
  if (faltan.length) throw Object.assign(new Error(`Falta elegir: ${faltan.map((g) => g.nombre).join(', ')}`), { status: 400 });
  // Extras con suplemento ("extra bacón +1,40 €", "doble extra bacón +2,80 €"): cada texto repetido es una vez más.
  const veces = new Map();
  for (const e of it.extras || []) veces.set(e, (veces.get(e) || 0) + 1);
  const extras = [...veces].map(([texto, n]) => ({ texto, n, def: (prod.extras_disponibles || []).find((x) => x.texto === texto) }));
  const textoExtra = ({ texto, n, def }) => {
    const base = /^extra\b/i.test(texto) ? texto.toLowerCase() : `extra ${texto}`.toLowerCase();
    const importe = def ? def.suplemento * n : 0;
    return `${n === 2 ? 'doble ' : n === 3 ? 'triple ' : n > 3 ? `${n}x ` : ''}${base}${importe ? ` +${(importe / 100).toFixed(2).replace('.', ',')} €` : ''}`;
  };
  const notas = [...elegidas.map((o) => o.texto), ...(it.notas ? [it.notas] : []), ...extras.map(textoExtra)].join(', ') || null;
  const precio = prod.id === ID_REGALO ? 0 : prod.precio + elegidas.reduce((s, o) => s + (o.suplemento || 0), 0) + extras.reduce((s, e) => s + (e.def ? e.def.suplemento * e.n : 0), 0);
  return { id: siguienteItem++, producto_id: prod.id, cantidad: it.cantidad || 1, precio_unitario: precio, notas, producto_nombre: prod.nombre, producto_iva_porcentaje: null };
};

// Un pedido de ejemplo ya abierto en la mesa 3, hace 25 minutos (no con una carta real: sus productos no existen ahí).
if (!process.env.CARTA_REAL) pedidos.push(completar({
  id: siguientePedido, numero_dia: siguientePedido++, tipo: 'mesa', mesa_numero: '3', estado: 'en_preparacion', estado_pago: 'pendiente',
  camarero_id: camareros.length ? 1 : null, notas: camareros.length ? null : 'Camarero: Ana', created_at: new Date(Date.now() - 25 * 60000).toISOString().slice(0, 19).replace('T', ' '),
  items: [linea({ producto_id: 1, cantidad: 2 }), linea({ producto_id: 7, cantidad: 2 })],
}));

function responder(res, codigo, cuerpo) {
  res.writeHead(codigo, { 'Content-Type': 'application/json' });
  res.end(cuerpo === undefined ? '' : JSON.stringify(cuerpo));
}

const servidor = http.createServer((req, res) => {
  let datos = '';
  req.on('data', (c) => (datos += c));
  req.on('end', () => {
    const url = new URL(req.url, 'http://x');
    const ruta = url.pathname;
    let body = {};
    try { body = datos ? JSON.parse(datos) : {}; } catch { /* vacío */ }
    log(req.method, req.url, datos ? datos.slice(0, 300) : '');
    try {
      if (ruta.startsWith('/actualizaciones/')) {
        const archivo = path.join(CARPETA, 'actualizaciones', path.basename(ruta));
        if (!fs.existsSync(archivo)) return responder(res, 404, { error: 'no hay' });
        const stat = fs.statSync(archivo);
        res.writeHead(200, { 'Content-Length': stat.size, 'Content-Type': ruta.endsWith('.json') ? 'application/json' : 'application/vnd.android.package-archive' });
        // Envío lento a propósito para ver la barra de progreso avanzar.
        const flujo = fs.createReadStream(archivo, { highWaterMark: 256 * 1024 });
        flujo.on('data', (trozo) => { flujo.pause(); res.write(trozo); setTimeout(() => flujo.resume(), ruta.endsWith('.apk') ? 120 : 0); });
        flujo.on('end', () => res.end());
        return;
      }
      // Como la PedIA nueva: nombre del local e identificador públicos (SALUD_ANTIGUA=1 para la de antes, solo { ok: true }).
      // Fotos (productos, ofertas y salvapantallas), como /uploads de PedIA: públicas.
      if (ruta.startsWith('/uploads/')) {
        const archivo = path.join(CARPETA, 'uploads', ...ruta.slice('/uploads/'.length).split('/').map((p) => path.basename(p)));
        if (!fs.existsSync(archivo)) return responder(res, 404, { error: 'no hay' });
        res.writeHead(200, { 'Content-Type': archivo.endsWith('.png') ? 'image/png' : 'image/jpeg' });
        return fs.createReadStream(archivo).pipe(res);
      }
      if (ruta === '/api/health') return responder(res, 200, process.env.SALUD_ANTIGUA ? { ok: true } : { ok: true, local_nombre: NOMBRE_LOCAL, pedia_id: process.env.PEDIA_ID || `sim-${PUERTO}` });
      // Emparejado de dispositivos (Ajustes > Red local > Emparejar un dispositivo): código de 8 cifras de un solo uso, 10 minutos,
      // 5 fallos seguidos = 1 minuto de espera. Con EMPAREJADO=1 todo lo que no sea público exige el token que entrega.
      if (ruta === '/simular-codigo') {
        codigoVivo = { codigo: String(Math.floor(Math.random() * 1e8)).padStart(8, '0'), caduca: Date.now() + 10 * 60000 };
        log('>>> CÓDIGO DE EMPAREJAMIENTO', codigoVivo.codigo);
        return responder(res, 200, { codigo: codigoVivo.codigo });
      }
      if (ruta === '/simular-quitar-dispositivos') {
        const n = dispositivos.length; dispositivos.length = 0;
        log('>>> DISPOSITIVOS QUITADOS', n);
        return responder(res, 200, { quitados: n });
      }
      // SIN_EMPAREJAR=1: una PedIA que aún no tiene el emparejado por código (con TOKEN, esa ruta da 401 como las demás).
      if (ruta === '/api/dispositivos/emparejar' && req.method === 'POST' && !process.env.SIN_EMPAREJAR) {
        if (fallos.hasta > Date.now()) return responder(res, 429, { error: 'Demasiados intentos. Espera un minuto y vuelve a probar.', codigo: 'DEMASIADOS_INTENTOS', espera_segundos: Math.ceil((fallos.hasta - Date.now()) / 1000) });
        const dado = String(body.codigo || '').replace(/[\s-]/g, '');
        if (!codigoVivo || codigoVivo.caduca < Date.now() || dado !== codigoVivo.codigo) {
          if (++fallos.n >= 5) { fallos.n = 0; fallos.hasta = Date.now() + 60000; }
          return responder(res, 401, { error: 'Código incorrecto o caducado. Pide uno nuevo en PedIA, en Ajustes > Red local.', codigo: 'CODIGO_INCORRECTO' });
        }
        codigoVivo = null; fallos.n = 0;
        const token = 'tk-' + Math.random().toString(36).slice(2) + Date.now().toString(36);
        dispositivos.push({ id: dispositivos.length + 1, nombre: String(body.nombre || 'Dispositivo').slice(0, 60), token });
        log('>>> DISPOSITIVO EMPAREJADO', body.nombre);
        return responder(res, 201, { ok: true, token, dispositivo_id: dispositivos.length, nombre: body.nombre });
      }
      const tokenRecibido = req.headers['x-dispositivo-token'];
      const autorizado = () => (process.env.TOKEN && tokenRecibido === process.env.TOKEN) || dispositivos.some((d) => d.token === tokenRecibido);
      if ((process.env.TOKEN || process.env.EMPAREJADO) && !ruta.startsWith('/pago') && !ruta.startsWith('/uploads') && !autorizado()) {
        return responder(res, 401, { error: 'Dispositivo no autorizado: falta o no es válido el token (X-Dispositivo-Token).', codigo: 'DISPOSITIVO_NO_AUTORIZADO' });
      }
      let mp;
      if ((mp = ruta.match(/^\/pago\/(\d+)\/tarjeta$/))) {
        const id = mp[1];
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        return res.end(`<!doctype html><html><head><meta name="viewport" content="width=device-width, initial-scale=1"><meta charset="utf-8"></head>
<body style="font-family:sans-serif;text-align:center;padding:40px;background:#f4f6f9">
<h2>Pasarela de pago SIMULADA</h2><p>Pedido ${id} · en la real aquí sale el formulario de tarjeta de Redsys</p>
<p><a id="pagar" href="/pago/${id}/simular-ok" style="display:inline-block;padding:18px 40px;background:#2f6fed;color:#fff;border-radius:12px;font-size:22px;text-decoration:none">Pagar</a></p>
<p><a id="cancelar" href="/pago/ko" style="font-size:20px">Cancelar</a></p></body></html>`);
      }
      if ((mp = ruta.match(/^\/pago\/(\d+)\/simular-ok$/))) {
        const p = pedidos.find((x) => x.id === Number(mp[1]));
        if (p) {
          p.estado_pago = 'pagado'; p.metodo_pago = 'tarjeta'; log('>>> PAGADO CON TARJETA (simulado)', p.id);
          if (p.cocina_retenida) { p.cocina_retenida = 0; log('>>> COMANDA A COCINA', p.id, '(al cobrarse)'); }
        }
        res.writeHead(302, { Location: '/pago/ok' });
        return res.end();
      }
      if (ruta === '/pago/ok' || ruta === '/pago/ko') {
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        return res.end(ruta === '/pago/ok' ? '<h1>Pago realizado</h1>' : '<h1>Pago no completado</h1>');
      }
      // Para probar cambios de ajustes en PedIA (p. ej. las mesas de una zona):
      //   curl -X POST http://localhost:4100/simular-config -d '{"clave":"mesas_barra","valor":"5"}'
      if (ruta === '/simular-config' && req.method === 'POST') {
        const c = config.find((x) => x.clave === body.clave);
        if (c) c.valor = String(body.valor); else config.push({ clave: body.clave, valor: String(body.valor), cifrado: false });
        log('>>> AJUSTE CAMBIADO', body.clave, '=', body.valor);
        return responder(res, 200, { ok: true });
      }
      // Para probar el pago con el móvil: curl -X POST http://localhost:4100/simular-pago/ID
      if ((mp = ruta.match(/^\/simular-pago\/(\d+)$/))) {
        const p = pedidos.find((x) => x.id === Number(mp[1]));
        if (!p) return responder(res, 404, { error: 'no existe' });
        p.estado_pago = 'pagado'; p.metodo_pago = 'tarjeta';
        log('>>> PAGADO CON EL MÓVIL (simulado)', p.id);
        if (p.cocina_retenida) { p.cocina_retenida = 0; log('>>> COMANDA A COCINA', p.id, '(al cobrarse)'); }
        return responder(res, 200, { ok: true });
      }
      if (ruta === '/simular-baja') {
        const baja = url.searchParams.get('baja') !== '0';
        const pr = Number(url.searchParams.get('producto')); const fa = Number(url.searchParams.get('familia'));
        if (pr) baja ? bajasProductos.add(pr) : bajasProductos.delete(pr);
        if (fa) baja ? bajasFamilias.add(fa) : bajasFamilias.delete(fa);
        log('>>> BAJAS', 'productos', [...bajasProductos], 'familias', [...bajasFamilias]);
        return responder(res, 200, { productos: [...bajasProductos], familias: [...bajasFamilias] });
      }
      const conBajas = url.searchParams.get('con_bajas') === '1';
      if (ruta === '/api/categorias') {
        const vista = categorias.map((c) => ({ ...c, de_baja: bajasFamilias.has(c.id) ? 1 : 0 }));
        return responder(res, 200, conBajas ? vista : vista.filter((c) => !c.de_baja));
      }
      if (ruta === '/api/productos') {
        const canal = (url.searchParams.get('canal') || '').toLowerCase();
        const lista = (canal ? productos.filter((p) => p[`canal_${canal}`] !== 0) : productos).map(vistaProducto);
        return responder(res, 200, conBajas ? lista : lista.filter((p) => !p.de_baja));
      }
      if (ruta === '/api/canales/kiosco/carta') return responder(res, 200, { ofertas, ...(process.env.SIN_SALVAPANTALLAS ? {} : { salvapantallas }) });
      if (ruta === '/api/config') return responder(res, 200, config);
      if (ruta === '/api/camareros' && req.method === 'GET') {
        if (process.env.SIN_CAMAREROS_404) return responder(res, 404, { error: 'ruta no simulada' });
        if (process.env.CAMAREROS_ERROR) return responder(res, 500, { error: 'fallo simulado' });
        return responder(res, 200, { camareros: camareros.filter((x) => x.activo) });
      }
      if (ruta === '/api/pedidos' && req.method === 'GET') {
        const estados = (url.searchParams.get('estados') || '').split(',').filter(Boolean);
        return responder(res, 200, pedidos.filter((p) => !estados.length || estados.includes(p.estado)));
      }
      if (ruta === '/api/pedidos' && req.method === 'POST') {
        if (!body.items || !body.items.length) return responder(res, 400, { error: 'el pedido no tiene items' });
        const p = completar({
          id: siguientePedido, numero_dia: siguientePedido++, tipo: body.tipo, mesa_numero: body.mesa_numero || null,
          estado: 'pendiente', estado_pago: 'pendiente', notas: body.notas || null, created_at: ahoraUtc(), items: body.items.map(linea),
          origen: body.origen || 'tpv', pago_previsto: body.pago_previsto || null, cocina_retenida: body.retener_cocina ? 1 : 0,
          camarero_id: camareroValido(body.camarero_id),
        });
        pedidos.push(p);
        log('>>> PEDIDO NUEVO', JSON.stringify(p));
        if (!p.cocina_retenida) log('>>> COMANDA A COCINA', p.id, '(al crear el pedido)');
        return responder(res, 201, p);
      }
      const m = ruta.match(/^\/api\/pedidos\/(\d+)(\/.*)?$/);
      if (m) {
        const p = pedidos.find((x) => x.id === Number(m[1]));
        if (!p) return responder(res, 404, { error: 'pedido no encontrado' });
        const resto = m[2] || '';
        let mi;
        if (resto === '' && req.method === 'GET') return responder(res, 200, p);
        if (resto === '' && req.method === 'DELETE') {
          pedidos = pedidos.filter((x) => x !== p);
          log('>>> PEDIDO BORRADO', p.id);
          return responder(res, 204);
        }
        if (resto === '/liberar-cocina') {
          p.pago_previsto = body.pago_previsto || p.pago_previsto;
          if (p.cocina_retenida) { p.cocina_retenida = 0; log('>>> COMANDA A COCINA', p.id, '(pagará en caja)'); }
          return responder(res, 200, p);
        }
        if (resto === '/pago-qr') return responder(res, 200, { url: `http://10.0.2.2:${PUERTO}/pago/${p.id}`, qrDataUrl: '' });
        if (resto === '/items' && req.method === 'POST') {
          const nueva = linea(body);
          const igual = p.items.find((i) => i.producto_id === nueva.producto_id && (i.notas || null) === nueva.notas);
          if (igual) igual.cantidad += nueva.cantidad; else p.items.push(nueva);
          log('>>> AÑADIDO A PEDIDO', p.id, JSON.stringify(body));
          return responder(res, 201, completar(p));
        }
        if ((mi = resto.match(/^\/items\/(\d+)$/))) {
          const item = p.items.find((i) => i.id === Number(mi[1]));
          if (!item) return responder(res, 404, { error: 'línea de pedido no encontrada' });
          if (req.method === 'DELETE') p.items = p.items.filter((i) => i !== item);
          else if (body.cantidad != null) item.cantidad = Number(body.cantidad);
          else { item.notas = (body.notas || '').trim() || null; log('>>> NOTA CAMBIADA', p.id, item.id, item.notas); }
          return responder(res, 200, completar(p));
        }
        if (resto === '/camarero' && req.method === 'PATCH') {
          p.camarero_id = camareroValido(body.camarero_id);
          log('>>> CAMARERO DE LA COMANDA', p.id, '->', nombreCamarero(p.camarero_id));
          return responder(res, 200, completar(p));
        }
        if (resto === '/marcar-pagado') { p.estado_pago = 'pagado'; return responder(res, 200, p); }
        if (resto === '/liberar-mesa') { p.mesa_numero = null; return responder(res, 200, p); }
        if (resto === '/mesa') { p.mesa_numero = String(body.mesa_numero); return responder(res, 200, p); }
        if (resto === '/reimprimir') {
          // Con un archivo "impresora-rota" en esta carpeta, la impresora simulada falla (PedIA contesta bien y lo anota en el pedido).
          const rota = fs.existsSync(path.join(CARPETA, 'impresora-rota'));
          p.impresion = rota ? { estado: 'error', ultimo_error: 'Impresora desconectada' } : { estado: 'enviado', ultimo_error: null };
          log(body.solo_principal ? '>>> TICKET PRINCIPAL (en cocina nada)' : '>>> REIMPRIMIR CON COCINAS', p.id, rota ? 'FALLA LA IMPRESORA' : '');
          return responder(res, 200, { ok: true });
        }
      }
      responder(res, 404, { error: 'ruta no simulada' });
    } catch (err) {
      responder(res, err.status || 500, { error: err.message, ...(err.codigo ? { codigo: err.codigo } : {}) });
    }
  });
});
servidor.listen(PUERTO, () => log(`PedIA simulada en :${PUERTO}`));

// Impresora ESC/POS simulada: guarda cada ticket recibido en tickets/ y lo muestra en texto.
fs.mkdirSync(path.join(CARPETA, 'tickets'), { recursive: true });
net.createServer((socket) => {
  const trozos = [];
  socket.on('data', (d) => trozos.push(d));
  socket.on('end', () => {
    const datos = Buffer.concat(trozos);
    const nombre = path.join(CARPETA, 'tickets', `ticket-${Date.now()}.bin`);
    fs.writeFileSync(nombre, datos);
    const texto = Buffer.from(datos.filter((b) => b === 0x0a || (b >= 0x20 && b !== 0x7f))).toString('latin1');
    log(`>>> TICKET IMPRESO (${datos.length} bytes) -> ${nombre}\n${texto}`);
  });
}).listen(Number(process.env.PUERTO_IMPRESORA) || 9100, () => log('Impresora simulada'));
