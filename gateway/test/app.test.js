import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { once } from 'node:events';
import { createApp } from '../src/app.js';

test('serves the React app for page addresses and real 404s for missing files', async () => {
  const dir = await mkdtemp(join(tmpdir(), 'meridian-static-'));
  await writeFile(join(dir, 'index.html'), '<title>Meridian</title>');
  const server = createApp({ backendOrigin: 'http://127.0.0.1:9', staticDir: dir }).listen(0, '127.0.0.1');
  await once(server, 'listening');
  const base = `http://127.0.0.1:${server.address().port}`;
  try {
    for (const path of ['/', '/support', '/patient/book']) {
      const response = await fetch(base + path);
      assert.equal(response.status, 200);
      assert.match(await response.text(), /Meridian/);
    }
    assert.equal((await fetch(`${base}/missing.js`)).status, 404);
    assert.equal((await fetch(`${base}/api/public/stats`)).status, 502);
  } finally {
    await new Promise((done) => server.close(done));
    await rm(dir, { recursive: true, force: true });
  }
});
