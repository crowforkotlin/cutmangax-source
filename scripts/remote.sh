#!/usr/bin/env bash
#
# remote/ 目录的日常操作。
#
# 背景：仓库里放的是**密文**。每份 `<name>.json` 是对应 `<name>.json.plain` 的
# ChaCha20-Poly1305 密文，再配一个对密文的 Ed25519 签名 `<name>.json.sig`。
# 客户端先验签再解密，两步都在 native 完成。
#
# 手工流程容易漏步骤（改了明文没重新加密、加密了没重签、提交了明文副本），
# 每种都会让客户端拿不到配置。这个脚本把整条链路串起来：
# 解密 → 校验 → 加密 → 签名 → 验签 → 提交 → 双推。
#
# 用法：
#   ./scripts/remote.sh unseal         密文 → *.json.plain（准备修改前先跑）
#   ./scripts/remote.sh seal           *.json.plain → 密文 + 签名
#   ./scripts/remote.sh check          只校验（验签 + 解密 + JSON 合法），不写文件
#   ./scripts/remote.sh commit "msg"   加密 + 签名 + 校验 + 提交 + 推送两个平台
#   ./scripts/remote.sh status         看哪些明文改了但还没重新加密
#
# 私钥从仓库外读取，环境变量 CUTMANG_SIGN_SEED_FILE 可覆盖默认路径。

set -euo pipefail

# 本脚本在源码仓库里，配置数据与它自己的 git 仓库在外面：
#   ROOT          源码仓库根（存放本脚本与签名工具）
#   CONFIG_REPO   只放密文与图片的公开仓库，可选 CUTMANG_CONFIG_REPO 覆盖
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CONFIG_REPO="${CUTMANG_CONFIG_REPO:-$ROOT/../cut-remote}"
REMOTE_DIR="$CONFIG_REPO"
SIGNER="$ROOT/tools/config-signer/cli.mjs"
SEED_FILE="${CUTMANG_SIGN_SEED_FILE:-$ROOT/../.cutmangax-secrets/wuya-1.seed}"
PUB_FILE="${CUTMANG_SIGN_PUB_FILE:-$ROOT/../.cutmangax-secrets/wuya-1.pub}"

die() { echo "错误: $*" >&2; exit 1; }
info() { echo "==> $*"; }

require_signer() {
    [[ -f "$SIGNER" ]] || die "找不到签名脚本 $SIGNER"
    [[ -d "$ROOT/tools/config-signer/node_modules/@noble/ed25519" ]] \
        || die "缺少依赖，先执行: npm --prefix tools/config-signer install"
}

require_seed() {
    [[ -f "$SEED_FILE" ]] || die "找不到私钥 $SEED_FILE
私钥不入库。放到该路径，或用 CUTMANG_SIGN_SEED_FILE 指定。"
}

# ① 目录约定检查：每个密文都要有 .sig；不能有孤立的 .sig
check_layout() {
    local missing=0
    for json in "$REMOTE_DIR"/*.json; do
        [[ -e "$json" ]] || continue
        [[ -f "$json.sig" ]] || { echo "  ✘ 缺少签名: ${json#$CONFIG_REPO/}.sig"; missing=$((missing + 1)); }
    done
    for sig in "$REMOTE_DIR"/*.json.sig; do
        [[ -e "$sig" ]] || continue
        [[ -f "${sig%.sig}" ]] || { echo "  ✘ 孤立签名: ${sig#$CONFIG_REPO/}"; missing=$((missing + 1)); }
    done
    (( missing == 0 )) || die "有 $missing 处签名缺失或孤立；执行 ./scripts/remote.sh seal 修复"
    echo "  ✔ 密文与签名配对完整"
}

# ② 解密到 *.json.plain，准备修改
do_unseal() {
    require_signer
    info "解密（密文 → *.json.plain）"
    node "$SIGNER" --unseal-dir "$REMOTE_DIR"
}

# ③ 加密并重签
do_seal() {
    require_signer; require_seed
    [[ -d "$ROOT/tools/config-signer/node_modules/@noble/ed25519" ]] || require_signer
    info "加密并签名（*.json.plain → 密文 + .sig）"
    CUTMANG_SIGN_SEED="$(cat "$SEED_FILE")" node "$SIGNER" --seal-dir "$REMOTE_DIR"
}

# ④ 纯校验：验签 + 解密 + JSON 合法
do_verify() {
    require_signer
    [[ -f "$PUB_FILE" ]] || die "找不到公钥 $PUB_FILE"
    info "验签 + 解密"
    node "$SIGNER" --seal-dir "$REMOTE_DIR" --check --pub "$(cat "$PUB_FILE")"
}

# ⑤ 找出"改了明文但没重新加密"的文件
#
# 判据：某个 *.json.plain 比对应的 *.json（密文）新 —— 说明改了明文没 seal。
# 明文不进 git，所以不能用 git diff 判断，只能比 mtime；
# 这个判断只在本地有意义，也就只有本地操作会用到。
stale_plain() {
    local stale=0
    for plain in "$REMOTE_DIR"/*.json.plain; do
        [[ -e "$plain" ]] || continue
        local sealed="${plain%.plain}"
        if [[ ! -f "$sealed" ]] || [[ "$plain" -nt "$sealed" ]]; then
            echo "  ⚠ ${plain#$CONFIG_REPO/} 比密文新（或密文不存在），需要重新 seal"
            stale=$((stale + 1))
        fi
    done
    return "$stale"
}

# ⑥ 查看工作区状态
do_status() {
    info "工作区状态"
    local stale=0
    stale_plain || stale=$?
    if (( stale > 0 )); then
        echo "  执行 ./scripts/remote.sh seal"
    else
        echo "  明文与密文一致（若改了明文，提交前仍会重新 seal）"
    fi
    # 明文副本被误提交是必须报出来的事故
    local tracked
    tracked=$(git -C "$CONFIG_REPO" ls-files '*.json.plain' | head -5)
    if [[ -n "$tracked" ]]; then
        echo "  ✘ 仓库里跟踪了明文副本："
        echo "$tracked" | sed 's/^/      /'
        echo "  执行: git -C $CONFIG_REPO rm --cached <file> 并从历史中清除"
        return 1
    fi
}

# ⑦ 加密 + 签名 + 校验 + 提交 + 双推
do_commit() {
    local msg="${1:-}"
    [[ -n "$msg" ]] || die "缺少提交信息，用法: ./scripts/remote.sh commit \"chore(remote): ...\""
    do_seal
    do_verify
    check_layout
    do_status > /dev/null || die "工作区状态异常，见 ./scripts/remote.sh status"

    info "提交"
    git -C "$CONFIG_REPO" add -A
    if git -C "$CONFIG_REPO" diff --cached --quiet; then
        echo "  配置无变化，跳过提交"
        return
    fi
    # 双保险：暂存区里出现明文副本就中止
    if git -C "$CONFIG_REPO" diff --cached --name-only | grep -q '\.json\.plain$'; then
        die "暂存区里有明文副本，拒绝提交"
    fi
    git -C "$CONFIG_REPO" -c user.name="${GIT_AUTHOR_NAME:-wuya}" \
                   -c user.email="${GIT_AUTHOR_EMAIL:-wuya@noreply.invalid}" \
                   commit -q -m "$msg"
    git -C "$CONFIG_REPO" log -1 --oneline
    info "推送到 gitee 与 gitlab"
    if ! git -C "$CONFIG_REPO" push origin main; then
        die "推送失败。本地提交已生成，修好凭据后执行: git -C $CONFIG_REPO push origin main"
    fi
}

case "${1:-}" in
    unseal) do_unseal ;;
    seal)   do_seal; do_verify; check_layout ;;
    check)  check_layout; do_verify; do_status ;;
    status) do_status ;;
    commit) shift; do_commit "${1:-}" ;;
    *)      sed -n '2,24p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
