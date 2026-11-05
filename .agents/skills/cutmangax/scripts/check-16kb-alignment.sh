#!/usr/bin/env bash
# 校验原生库与 APK 的 16 KB 页对齐。
#
# 用法：
#   scripts/check-16kb-alignment.sh <目录|单个 .so|.apk> [更多路径...]
#
# 需要 Android NDK（提供 llvm-readelf）与 build-tools 35.0.0+（提供 zipalign -P）。
# 只读操作，不修改输入文件。
# 退出码：0 全部合规；1 存在不合规项；2 参数或工具缺失。

set -u

fail=0
tmpdir=""

cleanup() {
  if [ -n "$tmpdir" ] && [ -d "$tmpdir" ]; then rm -rf "$tmpdir"; fi
}
trap cleanup EXIT

latest_dir() {
  ls -d "$1"/*/ 2>/dev/null | sort -V | tail -1
}

if [ -z "${ANDROID_HOME:-}" ] && [ -n "${ANDROID_SDK_ROOT:-}" ]; then
  ANDROID_HOME=$ANDROID_SDK_ROOT
fi

READELF=""
if [ -n "${ANDROID_HOME:-}" ]; then
  ndk_dir=$(latest_dir "$ANDROID_HOME/ndk")
  if [ -n "$ndk_dir" ]; then
    READELF="${ndk_dir}toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
  fi
fi
if [ ! -x "$READELF" ] 2>/dev/null; then
  READELF=$(command -v llvm-readelf || true)
fi
if [ -z "$READELF" ] || [ ! -x "$READELF" ]; then
  echo "找不到 llvm-readelf：设置 ANDROID_HOME，或把 NDK 的 bin 加入 PATH" >&2
  exit 2
fi

ZIPALIGN=""
if [ -n "${ANDROID_HOME:-}" ]; then
  bt_dir=$(latest_dir "$ANDROID_HOME/build-tools")
  if [ -n "$bt_dir" ]; then
    ZIPALIGN="${bt_dir}zipalign"
  fi
fi
if [ ! -x "$ZIPALIGN" ] 2>/dev/null; then
  ZIPALIGN=$(command -v zipalign || true)
fi

# 输出 LOAD 段与 GNU_RELRO 的地址/长度，十六进制，字段间空格分隔。
# 行格式：LOAD <vaddr> <memsz> <align>     /     RELRO <vaddr> <memsz>
describe_so() {
  "$READELF" -lW "$1" 2>/dev/null | awk '
    $1 == "LOAD"  { print "LOAD", $3, $6, $NF }
    $1 == "GNU_RELRO" { print "RELRO", $3, $6 }
  '
}

check_so() {
  local so=$1
  local desc
  desc=$(describe_so "$so")

  if [ -z "$desc" ]; then
    echo "$so SKIP 不是可解析的 ELF"
    fail=2
    return 0
  fi

  local first_align="" relro_va="" relro_size="" load_end="" seen_load=0
  local kind a b c
  while read -r kind a b c; do
    case "$kind" in
      LOAD)
        seen_load=$((seen_load + 1))
        if [ -z "$first_align" ]; then first_align=$c; fi
        if [ -n "$relro_va" ] && [ -z "$load_end" ]; then
          local va=$((a)) ms=$((b))
          if [ $((relro_va)) -ge "$va" ] && [ $((relro_va)) -lt $((va + ms)) ]; then
            load_end=$((va + ms))
          fi
        fi
        ;;
      RELRO)
        relro_va=$((a))
        relro_size=$((b))
        ;;
    esac
  done <<< "$desc"

  # RELRO 可能出现在 LOAD 之后，第二遍补齐 load_end
  if [ -n "$relro_va" ] && [ -z "$load_end" ]; then
    while read -r kind a b c; do
      if [ "$kind" = LOAD ]; then
        local va=$((a)) ms=$((b))
        if [ "$relro_va" -ge "$va" ] && [ "$relro_va" -lt $((va + ms)) ]; then
          load_end=$((va + ms))
          break
        fi
      fi
    done <<< "$desc"
  fi

  local align_bytes=$((first_align))
  local aligned=UNALIGNED
  if [ "$align_bytes" -ge 16384 ]; then aligned=ALIGNED; fi

  # GNU_RELRO 是否安全：16 KB 舍入后不能盖住仍可写的数据。
  # 两种情况安全：
  #   1. RELRO 结束地址本身就是 16 KB 对齐的；
  #   2. RELRO 结束地址已到达（或越过）其所在可写 LOAD 段的末尾。
  # 只有 RELRO 在段中间结束、且舍入到下一页时才可能把可写数据一并置只读。
  local relro_state="none"
  if [ -n "$relro_va" ] && [ -n "$relro_size" ]; then
    local end=$((relro_va + relro_size))
    if [ $((end % 16384)) -eq 0 ]; then
      relro_state="ok"
    elif [ -n "$load_end" ] && [ "$end" -ge "$load_end" ]; then
      relro_state="ok"
    else
      relro_state="overlap"
    fi
  fi

  if [ "$aligned" = ALIGNED ] && [ "$relro_state" != overlap ]; then
    echo "$so ALIGNED (LOAD align $first_align, RELRO $relro_state)"
  else
    echo "$so UNALIGNED (LOAD align $first_align, RELRO $relro_state)"
    fail=1
  fi
}

check_apk() {
  local apk=$1
  if [ -n "$ZIPALIGN" ] && [ -x "$ZIPALIGN" ] && "$ZIPALIGN" -h 2>&1 | grep -q -- '-P <pagesize_kb>'; then
    echo "=== zip 对齐：$apk"
    if "$ZIPALIGN" -c -P 16 4 "$apk" >/dev/null 2>&1; then
      echo "zip ALIGNED"
    else
      echo "zip UNALIGNED：用 zipalign -f -P 16 4 重新对齐，或升级 AGP 到 8.5.1+"
      fail=1
    fi
  else
    echo "跳过 zip 检查：找不到支持 -P 的 zipalign（需要 build-tools 35.0.0+）"
  fi

  tmpdir=$(mktemp -d)
  unzip -q "$apk" 'lib/*' -d "$tmpdir" 2>/dev/null || true
  echo "=== ELF 对齐：$apk"
  local found=0
  while IFS= read -r so; do
    found=1
    check_so "$so"
  done < <(find "$tmpdir/lib" -type f -name '*.so' 2>/dev/null | grep -E '/(arm64-v8a|x86_64)/' | sort)
  if [ "$found" -eq 0 ]; then
    echo "APK 内没有 64 位 ABI 的 .so"
  fi
}

usage() {
  echo "用法: $(basename "$0") <目录|单个 .so|.apk> [更多路径...]"
  echo "  .so / 目录 : 检查每个 ELF 的 LOAD 对齐与 GNU_RELRO 关系"
  echo "  .apk       : 检查 zip 对齐并解开检查 64 位 ABI 下的所有 .so"
  echo "  退出码     : 0 全部合规；1 存在不合规项；2 参数或工具错误"
}

if [ $# -eq 0 ]; then
  usage
  exit 2
fi

for target in "$@"; do
  case "$target" in
    *.apk) check_apk "$target" ;;
    *.so)
      if [ ! -f "$target" ]; then
        echo "$target 不存在" >&2
        fail=2
      else
        check_so "$target"
      fi
      ;;
    *)
      if [ -d "$target" ]; then
        while IFS= read -r so; do
          check_so "$so"
        done < <(find "$target" -type f -name '*.so' | sort)
      else
        echo "$target 不存在，也不是 .so / .apk" >&2
        fail=2
      fi
      ;;
  esac
done

exit "$fail"
