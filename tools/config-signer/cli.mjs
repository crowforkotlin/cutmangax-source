#!/usr/bin/env node
/**
 * 配置仓库 CLI：加密（seal）、解密（unseal）、校验（check）。
 *
 * 约定：
 *   <name>.json.plain  本地明文，用于阅读与 review，**不进仓库**
 *   <name>.json        仓库里的密文
 *   <name>.json.sig    对密文的 Ed25519 签名
 *
 * 三个子命令都只处理目录下的 `*.json.plain` / `*.json`，不会碰 `img/`。
 */

import { readFile, writeFile, readdir, unlink } from 'node:fs/promises';
import { pathToFileURL } from 'node:url';
import { join, basename } from 'node:path';
import {
  PLAIN_SUFFIX,
  SIGNATURE_SUFFIX,
  parseSeed,
  publicKeyOf,
  seal,
  signSealed,
  unseal,
  verifySealed,
} from './config-crypt.mjs';

/**
 * 列出目录里需要处理的配置名。
 * @param {string} dir 目录
 * @param {'plain'|'sealed'} kind plain 找 *.json.plain，sealed 找 *.json
 * @returns {Promise<string[]>} 文件名（不含 .plain）
 */
async function listConfigs(dir, kind) {
  const entries = await readdir(dir, { withFileTypes: true });
  const names = [];
  for (const entry of entries) {
    if (!entry.isFile()) continue;
    if (kind === 'plain') {
      if (entry.name.endsWith(`.json${PLAIN_SUFFIX}`)) {
        names.push(entry.name.slice(0, -PLAIN_SUFFIX.length));
      }
    } else if (entry.name.endsWith('.json')) {
      names.push(entry.name);
    }
  }
  return names.sort();
}

/** unseal：密文 → *.json.plain */
async function doUnseal(dir) {
  const names = await listConfigs(dir, 'sealed');
  let failed = 0;
  for (const name of names) {
    const sealed = await readFile(join(dir, name));
    const plain = unseal(name, sealed);
    if (plain === null) {
      console.log(`✘ ${name.padEnd(24)} 解密失败（密钥或文件名不匹配）`);
      failed += 1;
      continue;
    }
    await writeFile(join(dir, name + PLAIN_SUFFIX), plain);
    console.log(`✔ ${name.padEnd(24)} → ${name}${PLAIN_SUFFIX}（${plain.length} 字节）`);
  }
  return failed;
}

/** seal：*.json.plain → 密文 + 签名 */
async function doSeal(dir, seed) {
  const names = await listConfigs(dir, 'plain');
  if (names.length === 0) {
    console.log('没有 *.json.plain，先跑 --unseal-dir');
    return 0;
  }
  let failed = 0;
  for (const name of names) {
    const plain = await readFile(join(dir, name + PLAIN_SUFFIX));
    // 明文必须是合法 JSON：加密一个坏文件，客户端要到解析阶段才会报错
    try {
      JSON.parse(plain.toString('utf8'));
    } catch (error) {
      console.log(`✘ ${name.padEnd(24)} 明文不是合法 JSON: ${error.message}`);
      failed += 1;
      continue;
    }
    const sealed = seal(name, plain);
    await writeFile(join(dir, name), sealed);
    const signature = await signSealed(seed, name, sealed);
    await writeFile(join(dir, name + SIGNATURE_SUFFIX), signature + '\n', 'utf8');
    console.log(`✔ ${name.padEnd(24)} 密文 ${sealed.length} 字节，已签名`);
  }
  return failed;
}

/** check：验签 + 解密 + JSON 解析，全程不写文件 */
async function doCheck(dir, publicKey) {
  const names = await listConfigs(dir, 'sealed');
  let failed = 0;
  for (const name of names) {
    const sealed = await readFile(join(dir, name));
    let signatureHex;
    try {
      signatureHex = (await readFile(join(dir, name + SIGNATURE_SUFFIX), 'utf8')).trim();
    } catch {
      console.log(`✘ ${name.padEnd(24)} 缺少签名文件`);
      failed += 1;
      continue;
    }
    if (!(await verifySealed(publicKey, name, sealed, signatureHex))) {
      console.log(`✘ ${name.padEnd(24)} 验签失败`);
      failed += 1;
      continue;
    }
    const plain = unseal(name, sealed);
    if (plain === null) {
      console.log(`✘ ${name.padEnd(24)} 解密失败`);
      failed += 1;
      continue;
    }
    try {
      JSON.parse(plain.toString('utf8'));
    } catch {
      console.log(`✘ ${name.padEnd(24)} 明文不是合法 JSON`);
      failed += 1;
      continue;
    }
    // 明文副本只在本地存在（.gitignore 已排除）；这里只提示，不判失败，
    // 因为 --check 常用于"还没决定要不要删本地副本"的时候。
    let hasPlain = false;
    try {
      await readFile(join(dir, name + PLAIN_SUFFIX));
      hasPlain = true;
    } catch {
      hasPlain = false;
    }
    console.log(
      `✔ ${name.padEnd(24)} 验签+解密通过，明文 ${plain.length} 字节` +
      (hasPlain ? `（本地有 ${name}${PLAIN_SUFFIX}，注意别提交）` : '')
    );
  }
  return failed;
}

function parseArgs(argv) {
  const args = { check: false };
  for (let i = 0; i < argv.length; i += 1) {
    const item = argv[i];
    if (item === '--check') args.check = true;
    else if (item === '--dir') args.dir = argv[++i];
    else if (item === '--unseal-dir') { args.dir = argv[++i]; args.mode = 'unseal'; }
    else if (item === '--seal-dir') { args.dir = argv[++i]; args.mode = 'seal'; }
    else if (item === '--pub') args.pubText = argv[++i];
    else throw new Error(`未知参数: ${item}`);
  }
  return args;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  if (!args.dir) {
    console.error('用法: node cli.mjs --unseal-dir <dir> | --seal-dir <dir> [--check]');
    process.exit(2);
  }

  const seedText = process.env.CUTMANG_SIGN_SEED;
  let failed = 0;
  if (args.mode === 'unseal') {
    failed = await doUnseal(args.dir);
  } else if (args.mode === 'seal') {
    if (args.check) {
      const publicKey = args.pubText
        ? Uint8Array.from(Buffer.from(args.pubText.replace(/-/g, '+').replace(/_/g, '/'), 'base64'))
        : seedText
          ? await publicKeyOf(parseSeed(seedText))
          : null;
      if (!publicKey) throw new Error('--check 需要 --pub 或 CUTMANG_SIGN_SEED');
      failed = await doCheck(args.dir, publicKey);
    } else {
      if (!seedText) throw new Error('缺少私钥：设置 CUTMANG_SIGN_SEED');
      failed = await doSeal(args.dir, parseSeed(seedText));
    }
  } else {
    console.error('需要 --unseal-dir 或 --seal-dir');
    process.exit(2);
  }
  if (failed > 0) process.exit(1);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  main().catch((error) => {
    console.error(error.message);
    process.exit(1);
  });
}
