import { csrf } from './api.js';

function decodificarBase64Url(valor) {
  const base64 = valor.replace(/-/g, '+').replace(/_/g, '/');
  const binario = atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='));
  return Uint8Array.from(binario, (caracter) => caracter.charCodeAt(0));
}

function codificarBase64Url(buffer) {
  const bytes = new Uint8Array(buffer);
  let binario = '';
  bytes.forEach((byte) => { binario += String.fromCharCode(byte); });
  return btoa(binario).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}

function credencialPublica(credencial) {
  const respuesta = credencial.response;
  const datos = {
    id: credencial.id,
    rawId: codificarBase64Url(credencial.rawId),
    type: credencial.type,
    authenticatorAttachment: credencial.authenticatorAttachment,
    clientExtensionResults: credencial.getClientExtensionResults(),
    response: {
      clientDataJSON: codificarBase64Url(respuesta.clientDataJSON),
    },
  };
  if (respuesta.attestationObject) {
    datos.response.attestationObject = codificarBase64Url(respuesta.attestationObject);
    if (respuesta.getTransports) datos.response.transports = respuesta.getTransports();
  } else {
    datos.response.authenticatorData = codificarBase64Url(respuesta.authenticatorData);
    datos.response.signature = codificarBase64Url(respuesta.signature);
    if (respuesta.userHandle) datos.response.userHandle = codificarBase64Url(respuesta.userHandle);
  }
  return datos;
}

function opcionesRegistro(opciones) {
  return {
    ...opciones,
    challenge: decodificarBase64Url(opciones.challenge),
    user: { ...opciones.user, id: decodificarBase64Url(opciones.user.id) },
    excludeCredentials: (opciones.excludeCredentials || []).map((c) => ({ ...c, id: decodificarBase64Url(c.id) })),
  };
}

function opcionesAutenticacion(opciones) {
  return {
    ...opciones,
    challenge: decodificarBase64Url(opciones.challenge),
    allowCredentials: (opciones.allowCredentials || []).map((c) => ({ ...c, id: decodificarBase64Url(c.id) })),
  };
}

async function postJson(url, body) {
  const token = await csrf();
  const respuesta = await fetch(url, {
    method: 'POST',
    credentials: 'same-origin',
    headers: { 'Content-Type': 'application/json', Accept: 'application/json', [token.header]: token.token },
    body: JSON.stringify(body),
  });
  const data = await respuesta.json().catch(() => ({}));
  if (!respuesta.ok) throw new Error(data.message || 'No se pudo completar el registro de la passkey.');
  return data;
}

export function passkeysDisponibles() {
  return window.isSecureContext && !!window.PublicKeyCredential && !!navigator.credentials;
}

export async function registrarPasskey(etiqueta) {
  if (!passkeysDisponibles()) throw new Error('Windows Hello requiere un navegador compatible y una conexión segura (HTTPS o localhost).');
  const opciones = await postJson('/webauthn/register/options', {});
  const credencial = await navigator.credentials.create({ publicKey: opcionesRegistro(opciones) });
  if (!credencial) throw new Error('Se canceló el registro de Windows Hello.');
  return postJson('/webauthn/register', {
    publicKey: { credential: credencialPublica(credencial), label: etiqueta.trim() || 'Windows Hello' },
  });
}

export async function autenticarPasskey() {
  if (!passkeysDisponibles()) throw new Error('Windows Hello requiere un navegador compatible y una conexión segura (HTTPS o localhost).');
  const opciones = await postJson('/webauthn/authenticate/options', {});
  const credencial = await navigator.credentials.get({ publicKey: opcionesAutenticacion(opciones) });
  if (!credencial) throw new Error('Se canceló el inicio de sesión con Windows Hello.');
  return postJson('/login/webauthn', credencialPublica(credencial));
}

export async function completarPasskeyMfa() {
  return postJson('/api/auth/passkey/completar', {});
}
