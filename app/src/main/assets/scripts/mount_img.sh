#!/system/bin/sh
_flag="${VUD_MOUNTFLAG:-0}"
_imgfile="${VUD_IMGFILE:-}"
_mnt=/mnt/TimeVUD

_ns_enter() {
  if command -v nsenter >/dev/null 2>&1; then
    nsenter --mount=/proc/1/ns/mnt -- "$@"
  elif [ -x "$BUSYBOX" ]; then
    "$BUSYBOX" nsenter --mount=/proc/1/ns/mnt -- "$@"
  else
    "$@"
  fi
}

if [ "$_flag" = "0" ]; then
  _ns_enter umount -f "$_mnt" >/dev/null 2>&1 || _ns_enter umount -l "$_mnt" >/dev/null 2>&1
  set_prop sys.TimeVUD.MountFlag ""
  save_state mountimgfile ""
  echo "已卸载 $_mnt"
  exit 0
fi

[ -n "$_imgfile" ] || { echo "请选择 img 文件" >&2; exit 1; }
[ -f "$_imgfile" ] || { echo "img 文件不存在: $_imgfile" >&2; exit 1; }

# 如果之前挂载了别的镜像，先卸载
_ns_enter umount -f "$_mnt" >/dev/null 2>&1 || true

_ns_enter sh -c "mkdir -p '$_mnt' && chmod 777 '$_mnt' && chown 1023:1023 '$_mnt'" >/dev/null 2>&1

if ! _ns_enter mount -o rw "$_imgfile" "$_mnt" >/dev/null 2>&1; then
  if ! _ns_enter mount -o rw,loop "$_imgfile" "$_mnt" >/dev/null 2>&1; then
    echo "img 挂载失败! 内核可能不支持该文件系统，或镜像未格式化" >&2
    exit 1
  fi
fi

set_prop sys.TimeVUD.MountFlag "$(basename "$_imgfile")"
save_state mountimgfile "$_imgfile"
echo "已挂载 $(basename "$_imgfile") 到 $_mnt"
