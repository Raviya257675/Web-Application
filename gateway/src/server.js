import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createApp } from './app.js';

const root = resolve(fileURLToPath(new URL('../', import.meta.url)));
const project = resolve(root, '..');
const port = Number(process.env.PORT || 5000);
const host = process.env.HOST || '127.0.0.1';
const backendOrigin = process.env.SPRING_URL || 'http://127.0.0.1:8080';
const staticDir = resolve(project, 'backend/src/main/resources/static');
if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('Invalid PORT');

const app = createApp({ backendOrigin, staticDir });
app.listen(port, host, () => {
  console.log(`Meridian Express gateway: http://${host}:${port}`);
  console.log(`React SPA + Spring Boot API: ${backendOrigin}`);
});
