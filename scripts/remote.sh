#!/usr/bin/env bash
#
# remote/ 目录的日常操作。
#
# 背景：remote/ 下的每份 JSON 都要配一个同名 .sig，客户端验签通过才使用。
# 手工流程容易漏一步——只改 JSON 忘了重签、或只提交 JSON 漏了 .sig——
# 两种都会让客户端判验签失败并退回内置默认值，表面上像是"配置没生效"。
# 这个脚本把四件事合成一条命令：格式检查 → 重新签名 → 验签 → 提交并双推。
#
# 用法：
#   ./scripts/remote.sh check          只检查，不修改任何文件
#   ./scripts/remote.sh sign           重新生成全部 .sig
#   ./scripts/remote.sh commit "msg"   签名 + 校验 + 提交 + 推送两个平台
#   ./scripts/remote.sh status         看哪些文件改了但没重签
#
# 私钥从仓库外读取，环境变量 CUTMANG_SIGN_SEED_FILE 可覆盖默认路径。

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REMOTE_DIR="$ROOT/remote"
SIGNER="$ROOT/tools/config-signer/sign.mjs"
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

# ① 格式检查：每个 *.json 必须能解析，且必须存在同名 .sig
check_pairs() {
    local missing=0 bad=0
    for json in "$REMOTE_DIR"/*.json; do
        [[ -e "$json" ]] || continue
        if ! node -e "JSON.parse(require('fs').readFileSync('$json','utf8'))" 2>/dev/null; then
            echo "  ✘ 格式非法: ${json#$ROOT/}"
            bad=$((bad + 1))
        fi
        if [[ ! -f "$json.sig" ]]; then
            echo "  ✘ 缺少签名: ${json#$ROOT/}.sig"
            missing=$((missing + 1))
        fi
    done
    # 反向检查：有 .sig 却没有对应 json，说明文件被改名或删了
    for sig in "$REMOTE_DIR"/*.sig; do
        [[ -e "$sig" ]] || continue
        [[ -f "${sig%.sig}" ]] || { echo "  ✘ 孤立签名: ${sig#$ROOT/}"; missing=$((missing + 1)); }
    done
    (( bad == 0 )) || die "有 $bad 个文件不是合法 JSON"
    (( missing == 0 )) || die "有 $missing 处签名缺失或孤立；执行 ./scripts/remote.sh sign 修复"
    echo "  ✔ 格式与配对检查通过"
}

# ② 重新生成签名
do_sign() {
    require_signer; require_seed
    info "重新签名（全部文件，改一个也会全量覆盖）"
    CUTMANG_SIGN_SEED="$(cat "$SEED_FILE")" node "$SIGNER" --dir "$REMOTE_DIR"
}

# ③ 用公钥验签（不写文件，纯校验）
do_verify() {
    require_signer
    [[ -f "$PUB_FILE" ]] || die "找不到公钥 $PUB_FILE"
    info "验签"
    node "$SIGNER" --dir "$REMOTE_DIR" --check --pub "$(cat "$PUB_FILE")"
}

# ④ 找出"改了 json 但 .sig 没跟着改"的文件
#
# 逻辑：某个 *.json 相对索引有差异，而它对应的 *.sig 没有差异 —— 签名必然过期。
# 只看 diff 不看 mtime，因为 git checkout/merge 之后 mtime 不可信。
# 返回过期文件数量；调用方据此决定是警告还是失败。
stale_signatures() {
    local stale=0
    while IFS= read -r json; do
        [[ -n "$json" ]] || continue
        # 新增的 json 还没有 sig 记录，交给 check_pairs 处理
        if ! git -C "$ROOT" cat-file -e ":$json" 2>/dev/null; then
            continue
        fi
        if git -C "$ROOT" diff --quiet -- "$json.sig" && [[ -f "$json.sig" ]]; then
            echo "  ⚠ ${json#$ROOT/} 已改动，但 ${json##*/}.sig 未变（签名已过期）"
            stale=$((stale + 1))
        fi
    done < <(git -C "$ROOT" diff --name-only -- "$REMOTE_DIR" | grep '\.json$' || true)
    return "$stale"
}

# ④ 查看工作区状态
do_status() {
    info "remote/ 工作区状态"
    if git -C "$ROOT" diff --quiet -- "$REMOTE_DIR" && \
       [[ -z "$(git -C "$ROOT" status --porcelain -- "$REMOTE_DIR")" ]]; then
        echo "  无不完整改动"
        return
    fi
    local stale=0
    stale_signatures || stale=$?
    if (( stale > 0 )); then
        echo "  执行 ./scripts/remote.sh sign 重新签名"
    else
        echo "  改动里没有签名过期问题（若改了 json，提交前仍会重新签名）"
    fi
}

# ⑤ 提交并推两个平台
do_commit() {
    local msg="${1:-}"
    [[ -n "$msg" ]] || die "缺少提交信息，用法: ./scripts/remote.sh commit \"chore(remote): ...\""
    check_pairs
    do_sign
    do_verify
    check_pairs
    info "提交"
    git -C "$ROOT" add -A -- "$REMOTE_DIR"
    if git -C "$ROOT" diff --cached --quiet -- "$REMOTE_DIR"; then
        echo "  remote/ 无改动，跳过提交"
        return
    fi
    git -C "$ROOT" -c user.name="${GIT_AUTHOR_NAME:-wuya}" \
                   -c user.email="${GIT_AUTHOR_EMAIL:-wuya@noreply.invalid}" \
                   commit -q -m "$msg" -- "$REMOTE_DIR"
    git -C "$ROOT" log -1 --oneline
    info "推送到 gitee 与 gitlab"
    if ! git -C "$ROOT" push publish main; then
        die "推送失败。本地提交已生成，修好凭据后执行: git push publish main
（首次配置见 .agents/skills/cutmangax/references/config-pipeline.md 末尾）"
    fi
}

case "${1:-}" in
    check)
        check_pairs
        do_verify
        # 验签通过但签名过期（改了 json 没重签）同样要报错：这种状态一旦提交，
        # 客户端会在下一次拉取时全部回退默认值。
        if ! stale_signatures > /tmp/remote-stale.$$ 2>&1; then
            cat /tmp/remote-stale.$$
            rm -f /tmp/remote-stale.$$
            die "有文件的签名已过期；执行 ./scripts/remote.sh sign"
        fi
        rm -f /tmp/remote-stale.$$
        echo "  ✔ 无过期签名"
        ;;
    sign)   do_sign; do_verify; check_pairs ;;
    status) do_status ;;
    commit) shift; do_commit "${1:-}" ;;
    *)      sed -n '2,20p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
