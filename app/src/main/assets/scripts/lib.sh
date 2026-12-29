#!/system/bin/sh
# 虚拟U盘 - 公共函数库（由 App 以 root 身份 source）
VUD_TMP=/data/local/tmp/TimeVUD
VUD_STATE="$VUD_TMP/state"
VUD_BIN_SRC="${VUD_BIN_SRC:-$VUD_HOME/bin}"

mkdir -p "$VUD_TMP/bin" "$VUD_STATE" 2>/dev/null

# 把 App 自带的二进制复制到 root 可执行目录
for _b in busybox mkfs.exfat resetprop; do
  _src="$VUD_BIN_SRC/$_b"
  _dst="$VUD_TMP/bin/$_b"
  if [ -f "$_src" ]; then
    cp -f "$_src" "$_dst" 2>/dev/null
    chmod 755 "$_dst" 2>/dev/null
  fi
done

BUSYBOX="$VUD_TMP/bin/busybox"
[ -x "$BUSYBOX" ] || BUSYBOX="busybox"
MKFS_EXFAT="$VUD_TMP/bin/mkfs.exfat"
RESETPROP="$VUD_TMP/bin/resetprop"

set_prop() {
  if [ -x "$RESETPROP" ]; then
    "$RESETPROP" "$1" "$2" 2>/dev/null && return 0
  fi
  setprop "$1" "$2" 2>/dev/null
}

find_gadget() {
  for _d in /config/usb_gadget/* /sys/kernel/config/usb_gadget/*; do
    [ -d "$_d/functions" ] || continue
    if ls "$_d/functions" 2>/dev/null | grep -q 'mass_storage'; then
      echo "$_d"
      return 0
    fi
  done
  echo ""
}

GADGET_DIR="$(find_gadget)"
[ -n "$GADGET_DIR" ] || GADGET_DIR=/config/usb_gadget/g1
CONFIG_DIR="$(ls -d "$GADGET_DIR"/configs/* 2>/dev/null | head -n 1)"
MASS_FUNC="$(ls "$GADGET_DIR"/functions 2>/dev/null | grep 'mass_storage' | head -n 1)"
MASS_PATH="$GADGET_DIR/functions/$MASS_FUNC"

vud_linked() {
  [ -n "$CONFIG_DIR" ] && ls "$CONFIG_DIR" 2>/dev/null | grep -q 'mass_storage'
}

save_state() {
  printf '%s' "$2" > "$VUD_STATE/$1" 2>/dev/null
}

read_state() {
  [ -f "$VUD_STATE/$1" ] && cat "$VUD_STATE/$1" 2>/dev/null
}

# 断开 UDC（如果已绑定）
vud_unbind() {
  [ -n "$GADGET_DIR" ] || return 0
  if [ -e "$GADGET_DIR/UDC" ]; then
    echo '' > "$GADGET_DIR/UDC" 2>/dev/null
  fi
}

# 重新绑定 UDC，恢复 USB 功能
vud_bind() {
  _ctrl="$(getprop sys.usb.controller 2>/dev/null)"
  if [ -n "$_ctrl" ] && [ -e "$GADGET_DIR/UDC" ]; then
    echo "$_ctrl" > "$GADGET_DIR/UDC" 2>/dev/null
  fi
}
