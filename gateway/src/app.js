import express from 'express';
import helmet from 'helmet';
import { rateLimit } from 'express-rate-limit';
import { join } from 'node:path';
import { createApiProxy } from './proxy.js';

const apiError = (res, status, message) => res.status(status).json({ success: false, error: { message } });

export function createApp({ backendOrigin, staticDir }) {
  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', false); // Never trust unverified client IP forwarding headers.
  app.use(helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'self'"],
        scriptSrc: ["'self'"],
        connectSrc: ["'self'"],
        styleSrc: ["'self'", "'unsafe-inline'"],
        imgSrc: ["'self'", 'data:'],
        fontSrc: ["'self'", 'data:'],
        frameSrc: ["https://www.google.com"],
        objectSrc: ["'none'"],
      },
    },
  }));

  const generalLimit = rateLimit({ windowMs: 15 * 60 * 1000, limit: 400, standardHeaders: 'draft-7', legacyHeaders: false });

  app.get('/health', async (_req, res) => {
    try {
      const response = await fetch(new URL('/api/public/stats', backendOrigin), { signal: AbortSignal.timeout(3000) });
      res.status(response.ok ? 200 : 503).json({ gateway: 'UP', springBoot: response.ok ? 'UP' : 'DOWN' });
    } catch {
      res.status(503).json({ gateway: 'UP', springBoot: 'DOWN' });
    }
  });

  // All existing hospital APIs are passed to Spring unchanged (Authorization, PDF, status codes).
  app.use('/api', generalLimit, createApiProxy(backendOrigin));

  const spaIndex = join(staticDir, 'index.html');
  app.use(express.static(staticDir, { index: false, fallthrough: true, maxAge: '1h' }));
  app.get('*', (req, res) => {
    if (req.path.includes('.') || req.path.startsWith('/api/')) return apiError(res, 404, 'Not found');
    return res.sendFile(spaIndex);
  });

  app.use((error, _req, res, _next) => {
    console.error('[gateway]', error.message);
    return apiError(res, 500, 'Gateway operation failed');
  });
  return app;
}
