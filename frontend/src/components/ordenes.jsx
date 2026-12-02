import { useEffect, useRef, useState } from 'react';
import { Insignia } from './ui.jsx';

/* Catálogo de estados del ciclo de vida de una orden de reparación. */
export const ESTADOS_ORDEN = {
  RECIBIDA: { etiqueta: 'Recibida', clase: 'text-bg-secondary' },
  PENDIENTE_DIAGNOSTICO: { etiqueta: 'Pendiente de diagnóstico', clase: 'text-bg-info' },
  DIAGNOSTICADA: { etiqueta: 'Diagnosticada', clase: 'text-bg-warning' },
  FINALIZADA: { etiqueta: 'Finalizada', clase: 'text-bg-success' },
  CANCELADA: { etiqueta: 'Cancelada', clase: 'text-bg-danger' },
};

/** Insignia de estado de una orden con su color semántico.
 * @param {{estado: string}} props nombre del estado
 * @returns {JSX.Element} etiqueta de estado
 */
export function EstadoOrdenBadge({ estado }) {
  const e = ESTADOS_ORDEN[estado] || { etiqueta: estado || '—', clase: 'text-bg-light' };
  return <Insignia texto={e.etiqueta} clase={e.clase} />;
}

/** Formatea un importe monetario en pesos mexicanos.
 * @param {number|string} valor importe
 * @returns {string} texto monetario
 */
export function moneda(valor) {
  return Number(valor || 0).toLocaleString('es-MX', { style: 'currency', currency: 'MXN' });
}

/** Convierte la marca de tiempo local de un input datetime-local a ISO-8601 UTC.
 * @param {string} valor texto del input
 * @returns {string|null} cadena ISO o null
 */
export function aIso(valor) {
  if (!valor) return null;
  const d = new Date(valor);
  return Number.isNaN(d.getTime()) ? null : d.toISOString();
}

/** Valor por defecto (ahora) para un input datetime-local.
 * @returns {string} fecha y hora local aaa-mm-ddThh:mm
 */
export function ahoraLocal() {
  const d = new Date();
  const p = (n) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}

/** Lienzo de firma: dibujo a mano alzada o carga de firma autógrafa escaneada.
 * Siempre exporta un JPEG (data URL) para que el backend lo valide y lo estampe en el PDF.
 * @param {{valor?: string, onChange: (dataUrl: string) => void, alto?: number}} props firma vigente, callback y alto en px
 * @returns {JSX.Element} área de captura de firma
 */
export function FirmaCanvas({ valor, onChange, alto = 160 }) {
  const canvasRef = useRef(null);
  const dibujando = useRef(false);
  const ultimo = useRef(null);
  const [vacio, setVacio] = useState(!valor);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ratio = window.devicePixelRatio || 1;
    const ancho = canvas.clientWidth || 480;
    canvas.width = Math.round(ancho * ratio);
    canvas.height = Math.round(alto * ratio);
    const ctx = canvas.getContext('2d');
    ctx.scale(ratio, ratio);
    ctx.lineWidth = 2.2;
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    ctx.strokeStyle = '#0d2b45';
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, ancho, alto);
    if (valor) {
      const img = new Image();
      img.onload = () => ctx.drawImage(img, 0, 0, ancho, alto);
      img.src = valor;
      setVacio(false);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const posicion = (e) => {
    const rect = canvasRef.current.getBoundingClientRect();
    const punto = e.touches && e.touches.length > 0 ? e.touches[0] : e;
    return { x: punto.clientX - rect.left, y: punto.clientY - rect.top };
  };

  const publicar = () => {
    const canvas = canvasRef.current;
    if (canvas) onChange(canvas.toDataURL('image/jpeg', 0.85));
  };

  const iniciar = (e) => {
    e.preventDefault();
    dibujando.current = true;
    ultimo.current = posicion(e);
  };

  const trazar = (e) => {
    if (!dibujando.current) return;
    e.preventDefault();
    const ctx = canvasRef.current.getContext('2d');
    const p = posicion(e);
    ctx.beginPath();
    ctx.moveTo(ultimo.current.x, ultimo.current.y);
    ctx.lineTo(p.x, p.y);
    ctx.stroke();
    ultimo.current = p;
    if (vacio) setVacio(false);
  };

  const terminar = () => {
    if (!dibujando.current) return;
    dibujando.current = false;
    publicar();
  };

  const limpiarLienzo = () => {
    const canvas = canvasRef.current;
    const ctx = canvas.getContext('2d');
    ctx.save();
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.fillStyle = '#ffffff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.restore();
    setVacio(true);
    onChange('');
  };

  const cargarEscaneo = (e) => {
    const archivo = e.target.files && e.target.files[0];
    if (!archivo) return;
    const lector = new FileReader();
    lector.onload = () => {
      const img = new Image();
      img.onload = () => {
        const canvas = canvasRef.current;
        const ctx = canvas.getContext('2d');
        const ancho = canvas.clientWidth || 480;
        ctx.save();
        ctx.setTransform(1, 0, 0, 1, 0, 0);
        ctx.fillStyle = '#ffffff';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.restore();
        ctx.drawImage(img, 0, 0, ancho, alto);
        setVacio(false);
        publicar();
      };
      img.src = lector.result;
    };
    lector.readAsDataURL(archivo);
  };

  return (
    <div>
      <canvas
        ref={canvasRef}
        className="border rounded w-100 bg-white"
        style={{ height: alto, touchAction: 'none', cursor: 'crosshair', display: 'block' }}
        onMouseDown={iniciar}
        onMouseMove={trazar}
        onMouseUp={terminar}
        onMouseLeave={terminar}
        onTouchStart={iniciar}
        onTouchMove={trazar}
        onTouchEnd={terminar}
      />
      <div className="d-flex flex-wrap justify-content-between align-items-center mt-2 gap-2">
        <span className="small text-muted">{vacio ? 'Firma dentro del recuadro o carga un escaneo.' : 'Firma capturada.'}</span>
        <div className="d-flex gap-2">
          <label className="btn btn-sm btn-outline-secondary mb-0">
            Cargar escaneo
            <input type="file" accept="image/*" hidden onChange={cargarEscaneo} />
          </label>
          <button type="button" className="btn btn-sm btn-outline-danger" onClick={limpiarLienzo}>Limpiar</button>
        </div>
      </div>
    </div>
  );
}
