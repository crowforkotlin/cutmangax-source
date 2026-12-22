import test from 'node:test';
import assert from 'node:assert/strict';
import { createCipheriv, randomBytes } from 'node:crypto';
import { getPublicKeyAsync } from '@noble/ed25519';

process.env.CUTMANG_MASTER_KEY = randomBytes(32).toString('hex');
const { seal, unseal, signSealed, verifySealed, keyOf, nonceOf } = await import('./config-crypt.mjs');
const id = 'site.json';
const plain = Buffer.from('{"test":true}');

test('randomized envelopes and signatures', async () => {
  const a = seal(id, plain);
  assert.notDeepEqual(a, seal(id, plain));
  assert.deepEqual(unseal(id, a), plain);
  const seed = randomBytes(32);
  const key = await getPublicKeyAsync(seed);
  const sig = await signSealed(seed, id, a);
  assert.equal(await verifySealed(key, id, a, sig), true);
  a[4] ^= 1;
  assert.equal(await verifySealed(key, id, a, sig), false);
  assert.equal(unseal(id, a), null);
});

test('legacy configuration remains readable', () => {
  const cipher = createCipheriv('chacha20-poly1305', keyOf(id), nonceOf(id), { authTagLength: 16 });
  cipher.setAAD(Buffer.from(id));
  const old = Buffer.concat([cipher.update(plain), cipher.final(), cipher.getAuthTag()]);
  assert.deepEqual(unseal(id, old), plain);
});
