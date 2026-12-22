import test from 'node:test';
import { randomBytes, createCipheriv } from 'node:crypto';
import { getPublicKeyAsync } from '@noble/ed25519';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, writeFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

const master = randomBytes(32);
process.env.CUTMANG_MASTER_KEY = master.toString('hex');
const { seal, signSealed, keyOf, nonceOf } = await import('./config-crypt.mjs');
const src = process.env.CMX_NATIVE_SRC || fileURLToPath(new URL('../../lib_mangax/src/main/jni/signature/', import.meta.url));

// Compile an isolated copy with ephemeral keys. No production signing material is needed.
test('native verifies and opens both generations of JS envelopes', async () => {
  const tmp = mkdtempSync(join(tmpdir(), 'cmx-test-'));
  try {
    const seed = randomBytes(32);
    function fixture(file, name, bytes) {
      const code = readFileSync(join(src, file), 'utf8');
      const marker = new RegExp('(' + name + '\\[.*?\\] = )\\{[^}]+\\}');
      if (!marker.test(code)) throw Error('Missing fixture declaration ' + name);
      writeFileSync(join(tmp, file), code.replace(marker, '$1{' + bytes.join(',') + '}'));
    }
    fixture('config_cipher.c', 'MASTER_KEY', master);
    fixture('config_signature_core.c', 'PUBLIC_KEY', await getPublicKeyAsync(seed));
    const id = 'site.json';
    const plain = Buffer.from('fixture');
    const legacy = createCipheriv('chacha20-poly1305', keyOf(id), nonceOf(id), { authTagLength: 16 });
    legacy.setAAD(Buffer.from(id));
    const old = Buffer.concat([legacy.update(plain), legacy.final(), legacy.getAuthTag()]);
    let code = '#include "config_cipher.h"\n#include "config_signature_core.h"\n#include <string.h>\nint main(void) {\n';
    for (const data of [old, seal(id, plain)]) {
      const sig = Buffer.from(await signSealed(seed, id, data), 'hex');
      code += '{ unsigned char out[128], data[]={' + data.join(',') + '}, sig[]={' + sig.join(',') + '};\n' +
        'if (!config_signature_verify("site.json",9,data,sizeof data,sig)) return 1;\n' +
        'if (config_cipher_open(out,sizeof out,"site.json",9,data,sizeof data)!=7 || memcmp(out,"fixture",7)) return 2;\n' +
        'data[5]^=1; if (config_signature_verify("site.json",9,data,sizeof data,sig)) return 3;\n' +
        'if (config_cipher_open(out,sizeof out,"site.json",9,data,sizeof data)) return 4; }\n';
    }
    writeFileSync(join(tmp, 'main.c'), code + 'return 0;}\n');
    const out = process.env.CMX_ANDROID_TEST_BIN || join(tmp, 'test');
    execFileSync(process.env.CC || 'cc', [
      ...(process.env.CMX_ANDROID_TEST_BIN ? ['--target=aarch64-linux-android23'] : []),
      '-I', src, 'main.c', 'config_cipher.c', 'config_signature_core.c',
      join(src, 'monocypher/monocypher.c'), join(src, 'monocypher/monocypher-ed25519.c'), '-o', out,
    ], { cwd: tmp });
    if (!process.env.CMX_ANDROID_TEST_BIN) execFileSync(out);
  } finally {
    rmSync(tmp, { recursive: true, force: true });
  }
});
