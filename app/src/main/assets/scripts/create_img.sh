#!/system/bin/sh
_imgsize="${VUD_IMGSIZE:-1}"
_imgfs="${VUD_IMGFS:-exfat}"

case "$_imgsize" in
  ''|*[!0-9]*)
    echo "镜像大小无效: $_imgsize" >&2
    exit 1
    ;;
esac
if [ "$_imgsize" -lt 1 ] || [ "$_imgsize" -gt 512 ]; then
  echo "镜像大小需在 1-512 GB 之间" >&2
  exit 1
fi

_imgfile="$VUD_SDCARD/TimeVUD_$(date +%s)_$RANDOM.img"
echo "-- 本次创建 img 文件为:"
echo "   $_imgfile"

"$BUSYBOX" truncate -s "${_imgsize}G" "$_imgfile" || {
  echo "创建文件失败! 请检查存储空间与 /sdcard 权限" >&2
  exit 1
}

case "$_imgfs" in
  fat32)
    "$BUSYBOX" mkfs.vfat -F 32 -n "TimeVUD" "$_imgfile" >/dev/null 2>&1 || {
      echo "格式化 FAT32 失败!" >&2
      exit 1
    }
    echo "-- 已格式化为 FAT32"
    ;;
  exfat)
    if [ ! -x "$MKFS_EXFAT" ]; then
      echo "缺少 mkfs.exfat 工具" >&2
      exit 1
    fi
    "$MKFS_EXFAT" -n "TimeVUD" "$_imgfile" >/dev/null 2>&1 || {
      echo "格式化 exFAT 失败!" >&2
      exit 1
    }
    echo "-- 已格式化为 exFAT"
    ;;
  *)
    echo "-- 不执行格式化文件系统，请连接电脑后自行初始化"
    ;;
esac

sync
echo "VUD_IMG=$_imgfile"
