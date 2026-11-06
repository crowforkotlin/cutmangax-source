#!/usr/bin/env node
/**
 * 配置加密 + 签名工具。
 *
 * 仓库里放的是**密文**，不是明文 JSON：
 *
 *   site.json       ← ChaCha20-Poly1305 密文（ciphertext || tag[16]）
 *   site.json.sig   ← 对密文字节的 Ed25519 分离签名，128 位小写十六进制
 *
 * 客户端顺序固定：先验签，再解密。两步都无法跳过——密钥与公钥都在 so 里。
 *
 * 为什么 repo 里有明文（`*.json.plain`）：密文不可读，改动前得先解密看内容、
 * 改完再加密。把明文留在本地便于 review diff，但**它不进仓库**（见 .gitignore）。
 *
 * 用法：
 *   node config-crypt.mjs --unseal-dir .            # 密文 → *.json.plain
 *   node config-crypt.mjs --seal-dir .              # *.json.plain → 密文 + .sig
 *   node config-crypt.mjs --seal-dir . --check      # 只校验，不写文件
 *   node config-crypt.mjs --unseal site.json        # 单个文件
 */

import { readFile, writeFile, readdir, unlink } from 'node:fs/promises';
import { join } from 'node:path';
import { createCipheriv, createDecipheriv, createHmac, timingSafeEqual } from 'node:crypto';
import * as ed25519 from '@noble/ed25519';

/* ------------------------------------------------------------------ 常量 */

/** 与 native 的 config_cipher.c 保持一致；改动会让所有已发布密文失效。 */
const MASTER_KEY_HEX =
  '0b636712a4ac4eaab85bb3798afd12e9f6390903680c442475ba814b61bc6128';

/** 密钥派生上下文，同 native 的 DERIVE_CONTEXT。 */
const DERIVE_CONTEXT = 'cutmangax.config.v1';

/** 签名域，同 native 的 DOMAIN。 */
const SIGNING_DOMAIN = 'cutmangax.config.v1';

/** 签名文件后缀。 */
export const SIGNATURE_SUFFIX = '.sig';

/** 明文副本后缀；只在本地存在，用于 review。 */
export const PLAIN_SUFFIX = '.plain';

/** Poly1305 标签长度。 */
const MAC_SIZE = 16;

/* -------------------------------------------------------------- 密钥派生 */

const MASTER_KEY = Buffer.from(MASTER_KEY_HEX, 'hex');

/**
 * 派生密钥或 nonce。
 *
 * 输入布局 `context || 0x00 || fileId || 0x00 || label`，与 native 的 derive() 逐字节一致。
 * 注意 context 不带结尾 NUL：JS 字符串没有隐式 NUL，C 侧用 strlen 语义对齐。
 *
 * @param {string} fileId 文件名（含扩展名）
 * @param {'k'|'n'} label 'k' 派生密钥，'n' 派生 nonce
 * @returns {Buffer}
 */
function derive(fileId, label) {
  const message = Buffer.concat([
    Buffer.from(DERIVE_CONTEXT, 'utf8'),
    Buffer.from([0x00]),
    Buffer.from(fileId, 'utf8'),
    Buffer.from(label, 'utf8'),
  ]);
  return createHmac('sha256', MASTER_KEY).update(message).digest();
}

/** 这份文件的对称密钥。 */
export function keyOf(fileId) {
  return derive(fileId, 'k');
}

/** 这份文件的 nonce（取派生结果前 12 字节）。 */
export function nonceOf(fileId) {
  return derive(fileId, 'n').subarray(0, 12);
}

/* ---------------------------------------------------------------- 加解密 */

/**
 * 加密。输出布局 `ciphertext || tag[16]`，与 native 完全一致。
 *
 * AAD 用 fileId：把密文绑定到文件名，改名字后解密会失败，而不是解出错误内容。
 *
 * @param {string} fileId 文件名
 * @param {Uint8Array|Buffer} plain 明文
 * @returns {Buffer} 密文
 */
export function seal(fileId, plain) {
  const cipher = createCipheriv('chacha20-poly1305', keyOf(fileId), nonceOf(fileId), {
    authTagLength: MAC_SIZE,
  });
  cipher.setAAD(Buffer.from(fileId, 'utf8'));
  const ciphertext = Buffer.concat([cipher.update(Buffer.from(plain)), cipher.final()]);
  return Buffer.concat([ciphertext, cipher.getAuthTag()]);
}

/**
 * 解密。认证失败返回 null，调用方必须当作失败，不能当空内容。
 *
 * @param {string} fileId 文件名
 * @param {Uint8Array|Buffer} sealed 密文
 * @returns {Buffer|null}
 */
export function unseal(fileId, sealed) {
  const buffer = Buffer.from(sealed);
  if (buffer.length <= MAC_SIZE) return null;
  const ciphertext = buffer.subarray(0, buffer.length - MAC_SIZE);
  const tag = buffer.subarray(buffer.length - MAC_SIZE);
  try {
    const decipher = createDecipheriv('chacha20-poly1305', keyOf(fileId), nonceOf(fileId), {
      authTagLength: MAC_SIZE,
    });
    decipher.setAAD(Buffer.from(fileId, 'utf8'));
    decipher.setAuthTag(tag);
    return Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  } catch {
    // 标签不匹配：密文被改、或文件名与加密时不一致
    return null;
  }
}

/* ------------------------------------------------------------------ 签名 */

/**
 * 拼出待签名消息 `domain\0 fileId\0 payload`。
 * 与 native 的 config_signature_build_message 逐字节一致。
 *
 * @param {string} fileId 文件名
 * @param {Uint8Array} payload 密文
 * @returns {Uint8Array}
 */
export function signingMessage(fileId, payload) {
  const domain = Buffer.from(SIGNING_DOMAIN, 'utf8');
  const id = Buffer.from(fileId, 'utf8');
  return Buffer.concat([domain, Buffer.from([0x00]), id, Buffer.from([0x00]), Buffer.from(payload)]);
}

/**
 * 解析私钥。接受 base64url、base64、64 位十六进制三种写法。
 * @param {string} value 私钥文本
 * @returns {Uint8Array} 32 字节 seed
 */
export function parseSeed(value) {
  const text = String(value || '').trim();
  if (text.length === 0) throw new Error('签名私钥为空');
  if (text.length === 64 && /^[0-9a-fA-F]+$/.test(text)) {
    return Uint8Array.from(text.match(/.{2}/g).map((byte) => parseInt(byte, 16)));
  }
  const normalized = text.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
  const seed = Uint8Array.from(Buffer.from(padded, 'base64'));
  if (seed.length !== 32) throw new Error(`签名私钥应为 32 字节，实际 ${seed.length} 字节`);
  return seed;
}

/** 对密文签名，返回 128 位小写十六进制。 */
export async function signSealed(seed, fileId, sealed) {
  const signature = await ed25519.signAsync(signingMessage(fileId, sealed), seed);
  return Buffer.from(signature).toString('hex');
}

/** 校验签名。 */
export async function verifySealed(publicKey, fileId, sealed, signatureHex) {
  if (!/^[0-9a-fA-F]{128}$/.test(String(signatureHex || '').trim())) return false;
  const signature = Uint8Array.from(signatureHex.trim().match(/.{2}/g).map((b) => parseInt(b, 16)));
  return ed25519.verifyAsync(signature, signingMessage(fileId, sealed), publicKey);
}

/** 由私钥派生公钥（base64url 无填充）。 */
export async function publicKeyOf(seed) {
  return Buffer.from(await ed25519.getPublicKeyAsync(seed))
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

/** 常数时间比较，避免把 tag 比对写成短路。 */
export function equalBytes(a, b) {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  if (left.length !== right.length) return false;
  return timingSafeEqual(left, right);
}
