#!/usr/bin/env node
/**
 * 配置仓库签名工具。
 *
 * 每个配置文件两份：`<name>.json` 保存原文，`<name>.json.sig` 保存一行小写十六进制签名。
 * 签名覆盖 `domain\0<fileId>\0<payload>`，其中 payload 是 `.json` 的**逐字节原文**。
 * 之所以不做"读 JSON 再规范化后签名"，是因为任何一端重新序列化都会改变字节，
 * 客户端验签就会失败；签名只认文件里躺着的那串字节。
 *
 * 私钥只在签名端：本地用 `--seed` / `CUTMANG_SIGN_SEED`，CI 与 qq-trigger 用对应
 * 平台的 secret 注入。客户端只有公钥，拿到也伪造不出签名。
 *
 * 用法：
 *   node sign.mjs --dir ../ccc                    # 给目录下所有 *.json 生成 .sig
 *   node sign.mjs --dir ../ccc --check            # 只校验，不写文件
 *   node sign.mjs --file ../ccc/site.json         # 单个文件
 */

import { readFile, writeFile, readdir } from 'node:fs/promises';
import { join, basename } from 'node:path';
import * as ed25519 from '@noble/ed25519';

/** 与 lib_mangax/src/main/jni/signature/ConfigSignature.c 中的 DOMAIN 一致，改动必须两边同步。 */
const DOMAIN = 'cutmangax.config.v1';

/** 分隔符：domain 与 fileId、fileId 与 payload 之间各一个 0x00。 */
const SEP = 0x00;

/** 签名文件后缀。 */
export const SIGNATURE_SUFFIX = '.sig';

/**
 * 拼出待签名消息，与 native 的 build_message 逐字节一致。
 * @param {string} fileId 文件标识（含扩展名，例如 `site.json`）
 * @param {Uint8Array} payload 文件原文
 * @returns {Uint8Array}
 */
export function signingMessage(fileId, payload) {
  const domain = new TextEncoder().encode(DOMAIN);
  const id = new TextEncoder().encode(fileId);
  const message = new Uint8Array(domain.length + 1 + id.length + 1 + payload.length);
  let offset = 0;
  message.set(domain, offset);
  offset += domain.length;
  message[offset] = SEP;
  offset += 1;
  message.set(id, offset);
  offset += id.length;
  message[offset] = SEP;
  offset += 1;
  message.set(payload, offset);
  return message;
}

/**
 * 解析私钥。接受 base64url、base64 或 64 位十六进制三种写法，
 * 便于在不同平台注入 secret 时不必统一编码。
 * @param {string} value 私钥文本
 * @returns {Uint8Array} 32 字节 seed
 */
export function parseSeed(value) {
  const text = String(value || '').trim();
  if (text.length === 64 && /^[0-9a-fA-F]+$/.test(text)) {
    return Uint8Array.from(text.match(/.{2}/g).map((byte) => parseInt(byte, 16)));
  }
  const normalized = text.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
  const seed = Uint8Array.from(Buffer.from(padded, 'base64'));
  if (seed.length !== 32) throw new Error(`私钥应为 32 字节，实际 ${seed.length} 字节`);
  return seed;
}

/**
 * 对原始字节签名。
 * @param {Uint8Array} seed 32 字节私钥
 * @param {string} fileId 文件标识
 * @param {Uint8Array} payload 文件原文
 * @returns {Promise<string>} 128 位小写十六进制
 */
export async function signPayload(seed, fileId, payload) {
  const signature = await ed25519.signAsync(signingMessage(fileId, payload), seed);
  return Buffer.from(signature).toString('hex');
}

/**
 * 校验签名，供 --check 与测试使用。
 * @param {Uint8Array} publicKey 32 字节公钥
 * @param {string} fileId 文件标识
 * @param {Uint8Array} payload 文件原文
 * @param {string} signatureHex 128 位十六进制
 * @returns {Promise<boolean>}
 */
export async function verifyPayload(publicKey, fileId, payload, signatureHex) {
  if (!/^[0-9a-fA-F]{128}$/.test(signatureHex || '')) return false;
  const signature = Uint8Array.from(signatureHex.match(/.{2}/g).map((byte) => parseInt(byte, 16)));
  return ed25519.verifyAsync(signature, signingMessage(fileId, payload), publicKey);
}

/** 从 seed 派生公钥，base64url 无填充。 */
export async function publicKeyOf(seed) {
  return ed25519.getPublicKeyAsync(seed);
}

/**
 * 处理单个文件。
 * @param {string} path 文件路径
 * @param {{seed?: Uint8Array, check: boolean, publicKey?: Uint8Array}} options
 * @returns {Promise<{file: string, ok: boolean, action: string}>}
 */
async function processFile(path, options) {
  const payload = new Uint8Array(await readFile(path));
  const fileId = basename(path);
  const sigPath = path + SIGNATURE_SUFFIX;

  if (options.check) {
    if (!options.publicKey) throw new Error('--check 需要 --pub 或由 --seed 派生公钥');
    let existing;
    try {
      existing = (await readFile(sigPath, 'utf8')).trim();
    } catch {
      return { file: fileId, ok: false, action: '缺少签名文件' };
    }
    const ok = await verifyPayload(options.publicKey, fileId, payload, existing);
    return { file: fileId, ok, action: ok ? '验签通过' : '验签失败' };
  }

  if (!options.seed) throw new Error('缺少私钥：传 --seed 或设置 CUTMANG_SIGN_SEED');
  const signature = await signPayload(options.seed, fileId, payload);
  await writeFile(sigPath, signature + '\n', 'utf8');
  return { file: fileId, ok: true, action: '已签名' };
}

/** 解析命令行参数。 */
function parseArgs(argv) {
  const args = { check: false };
  for (let i = 0; i < argv.length; i += 1) {
    const item = argv[i];
    if (item === '--check') args.check = true;
    else if (item === '--dir') args.dir = argv[++i];
    else if (item === '--file') args.file = argv[++i];
    else if (item === '--seed') args.seedText = argv[++i];
    else if (item === '--pub') args.pubText = argv[++i];
    else throw new Error(`未知参数: ${item}`);
  }
  return args;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  if (!args.dir && !args.file) {
    console.error('用法: node sign.mjs --dir <dir> | --file <json> [--check] [--seed <s>] [--pub <p>]');
    process.exit(2);
  }

  const seedText = args.seedText || process.env.CUTMANG_SIGN_SEED;
  const seed = seedText ? parseSeed(seedText) : undefined;
  const publicKey = args.pubText
    ? Uint8Array.from(Buffer.from(args.pubText.replace(/-/g, '+').replace(/_/g, '/'), 'base64'))
    : seed
      ? await publicKeyOf(seed)
      : undefined;

  const targets = [];
  if (args.file) {
    targets.push(args.file);
  } else {
    for (const entry of await readdir(args.dir, { withFileTypes: true })) {
      if (!entry.isFile()) continue;
      if (!entry.name.endsWith('.json')) continue;
      // 更新历史这类清单文件同样签名；`.sig` 与临时文件不进列表
      targets.push(join(args.dir, entry.name));
    }
    targets.sort();
  }

  let failed = 0;
  for (const path of targets) {
    const result = await processFile(path, { seed, check: args.check, publicKey });
    if (!result.ok) failed += 1;
    console.log(`${result.ok ? '✔' : '✘'} ${result.file.padEnd(24)} ${result.action}`);
  }
  if (failed > 0) process.exit(1);
}

// 仅在被直接执行时跑 CLI，作为模块导入时不触发
if (import.meta.url === `file://${process.argv[1]}`) {
  main().catch((error) => {
    console.error(error.message);
    process.exit(1);
  });
}
